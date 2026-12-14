/*
 * NRSuite native wordlist combination generator.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

#include <jni.h>
#include <ctype.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define MAX_TOKENS 64
#define MAX_TOKEN_LEN 128
#define MAX_BUILT_LEN 1024
#define MAX_LEET_POSITIONS 8
#define MAX_VARIANTS_PER_TOKEN 8192
#define MAX_SUFFIXES 64
#define MAX_SUFFIX_LEN 32

#define GEN_OK 0
#define GEN_CANCELLED 1
#define GEN_INVALID 2
#define GEN_IO_ERROR 3
#define GEN_BUSY 4
#define GEN_LIMIT_REACHED 5
#define GEN_MEMORY_ERROR 6

typedef struct {
    char **items;
    int count;
    int capacity;
} string_vec;

typedef struct {
    uint64_t *slots;
    size_t capacity;
    size_t used;
} hash_set;

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static atomic_int g_cancel_requested = 0;
static atomic_llong g_generated = 0;
static atomic_llong g_duplicates = 0;
static atomic_llong g_skipped = 0;
static atomic_llong g_processed = 0;
static atomic_llong g_bytes_written = 0;
static atomic_int g_limit_reached = 0;
static atomic_int g_memory_error = 0;

static int vec_add_unique(string_vec *vec, const char *value) {
    if (value == NULL) return 0;
    for (int i = 0; i < vec->count; i++) {
        if (strcmp(vec->items[i], value) == 0) return 1;
    }
    if (vec->count >= MAX_VARIANTS_PER_TOKEN) return 1;
    if (vec->count == vec->capacity) {
        int next = vec->capacity == 0 ? 16 : vec->capacity * 2;
        if (next > MAX_VARIANTS_PER_TOKEN) next = MAX_VARIANTS_PER_TOKEN;
        char **items = (char **)realloc(vec->items, (size_t)next * sizeof(char *));
        if (items == NULL) return 0;
        vec->items = items;
        vec->capacity = next;
    }
    char *copy = strdup(value);
    if (copy == NULL) return 0;
    vec->items[vec->count++] = copy;
    return 1;
}

static void vec_free(string_vec *vec) {
    if (vec == NULL) return;
    for (int i = 0; i < vec->count; i++) {
        free(vec->items[i]);
    }
    free(vec->items);
    memset(vec, 0, sizeof(*vec));
}

static uint64_t hash64(const char *value) {
    uint64_t hash = 14695981039346656037ULL;
    while (*value != '\0') {
        hash ^= (uint8_t)(*value++);
        hash *= 1099511628211ULL;
    }
    return hash == 0 ? 1 : hash;
}

static int hash_set_resize(hash_set *set, size_t new_capacity) {
    uint64_t *new_slots = (uint64_t *)calloc(new_capacity, sizeof(uint64_t));
    if (new_slots == NULL) return 0;
    for (size_t i = 0; i < set->capacity; i++) {
        uint64_t value = set->slots[i];
        if (value == 0) continue;
        size_t index = (size_t)(value & (new_capacity - 1));
        while (new_slots[index] != 0) {
            index = (index + 1) & (new_capacity - 1);
        }
        new_slots[index] = value;
    }
    free(set->slots);
    set->slots = new_slots;
    set->capacity = new_capacity;
    return 1;
}

static int hash_set_init(hash_set *set) {
    set->slots = NULL;
    set->capacity = 0;
    set->used = 0;
    return hash_set_resize(set, 1u << 16);
}

static void hash_set_free(hash_set *set) {
    if (set == NULL) return;
    free(set->slots);
    memset(set, 0, sizeof(*set));
}

/** Returns 1 when inserted, 0 when duplicate, and -1 on allocation failure. */
static int hash_set_insert(hash_set *set, uint64_t hash) {
    if (set == NULL || set->slots == NULL || set->capacity == 0) return -1;
    if ((set->used + 1) * 10 >= set->capacity * 7) {
        if (set->capacity > (SIZE_MAX / 2)) return -1;
        if (!hash_set_resize(set, set->capacity * 2)) return -1;
    }
    size_t index = (size_t)(hash & (set->capacity - 1));
    for (;;) {
        uint64_t current = set->slots[index];
        if (current == 0) {
            set->slots[index] = hash;
            set->used++;
            return 1;
        }
        if (current == hash) return 0;
        index = (index + 1) & (set->capacity - 1);
    }
}

static char leet_char(char c) {
    switch (c) {
        case 'a': case 'A': return '4';
        case 'e': case 'E': return '3';
        case 'i': case 'I': return '1';
        case 'o': case 'O': return '0';
        case 's': case 'S': return '5';
        default: return 0;
    }
}

static int add_case_variants(const char *token, string_vec *out) {
    if (!vec_add_unique(out, token)) return 0;
    char lower[MAX_TOKEN_LEN + 1];
    char upper[MAX_TOKEN_LEN + 1];
    size_t length = strlen(token);
    for (size_t i = 0; i < length; i++) {
        lower[i] = (char)tolower((unsigned char)token[i]);
        upper[i] = (char)toupper((unsigned char)token[i]);
    }
    lower[length] = '\0';
    upper[length] = '\0';
    if (!vec_add_unique(out, lower) || !vec_add_unique(out, upper)) return 0;

    if (length > 0) {
        char capitalized[MAX_TOKEN_LEN + 1];
        memcpy(capitalized, lower, length + 1);
        capitalized[0] = (char)toupper((unsigned char)capitalized[0]);
        if (!vec_add_unique(out, capitalized)) return 0;

        char inverse[MAX_TOKEN_LEN + 1];
        memcpy(inverse, upper, length + 1);
        inverse[0] = (char)tolower((unsigned char)inverse[0]);
        if (!vec_add_unique(out, inverse)) return 0;
    }
    return 1;
}

static int add_leet_variants(const char *token, string_vec *out) {
    int positions[MAX_LEET_POSITIONS];
    int position_count = 0;
    size_t length = strlen(token);
    for (size_t i = 0; i < length && position_count < MAX_LEET_POSITIONS; i++) {
        if (leet_char(token[i]) != 0) positions[position_count++] = (int)i;
    }
    if (!vec_add_unique(out, token)) return 0;
    if (position_count == 0) return 1;

    int combinations = 1 << position_count;
    char buffer[MAX_TOKEN_LEN + 1];
    for (int mask = 0; mask < combinations; mask++) {
        memcpy(buffer, token, length + 1);
        for (int bit = 0; bit < position_count; bit++) {
            if (mask & (1 << bit)) {
                char replacement = leet_char(buffer[positions[bit]]);
                if (replacement != 0) buffer[positions[bit]] = replacement;
            }
        }
        if (!vec_add_unique(out, buffer)) return 0;
    }
    return 1;
}

static int build_variants(const char *token, int case_variants, int leet_variants,
                          string_vec *out) {
    string_vec base = {0};
    int ok = 1;
    if (case_variants) {
        ok = add_case_variants(token, &base);
    } else {
        ok = vec_add_unique(&base, token);
    }
    if (!ok || base.count == 0) {
        vec_free(&base);
        return 0;
    }

    for (int i = 0; i < base.count && ok; i++) {
        if (leet_variants) {
            ok = add_leet_variants(base.items[i], out);
        } else {
            ok = vec_add_unique(out, base.items[i]);
        }
    }
    vec_free(&base);
    return ok && out->count > 0;
}

typedef struct {
    FILE *output;
    hash_set *dedup;
    int alpha_first;
    int min_length;
    int max_length;
    const char **suffixes;
    int suffix_count;
    long long max_output_bytes;
    int count_only;
} generate_context;

static int emit_candidate(generate_context *ctx, const char *candidate) {
    if (atomic_load_explicit(&g_cancel_requested, memory_order_relaxed)) return 0;
    int length = (int)strlen(candidate);
    if (length < ctx->min_length || length > ctx->max_length) return 1;
    if (ctx->alpha_first &&
        !(candidate[0] != '\0' && isalpha((unsigned char)candidate[0]))) {
        atomic_fetch_add_explicit(&g_skipped, 1, memory_order_relaxed);
        return 1;
    }
    // Progress denominator: candidates that passed the same length/alpha
    // filters as the Kotlin pre-generation estimate, before deduplication.
    atomic_fetch_add_explicit(&g_processed, 1, memory_order_relaxed);
    uint64_t hash = hash64(candidate);
    int inserted = hash_set_insert(ctx->dedup, hash);
    if (inserted < 0) {
        atomic_store_explicit(&g_memory_error, 1, memory_order_relaxed);
        return 0;
    }
    if (inserted == 0) {
        atomic_fetch_add_explicit(&g_duplicates, 1, memory_order_relaxed);
        return 1;
    }
    long long next_bytes = atomic_load_explicit(&g_bytes_written, memory_order_relaxed) +
        (long long)length + 1LL;
    if (next_bytes > ctx->max_output_bytes) {
        atomic_store_explicit(&g_limit_reached, 1, memory_order_relaxed);
        return 0;
    }
    if (!ctx->count_only) {
        if (ctx->output == NULL) return 0;
        if (fputs(candidate, ctx->output) == EOF || fputc('\n', ctx->output) == EOF) {
            return 0;
        }
    }
    atomic_fetch_add_explicit(&g_generated, 1, memory_order_relaxed);
    atomic_fetch_add_explicit(&g_bytes_written, (long long)length + 1, memory_order_relaxed);
    return 1;
}

static int build_sequence(generate_context *ctx, const string_vec *variants,
                          int *used, int depth, int token_count,
                          char *built, int built_length) {
    if (atomic_load_explicit(&g_cancel_requested, memory_order_relaxed)) return 0;

    // Each recursion level is an already-emitted ordered subset. Emit suffix
    // variants only once all tokens are present, preserving the old output
    // semantics without re-walking every prefix for every continuation.
    if (depth == token_count) {
        for (int i = 0; i < ctx->suffix_count; i++) {
            char suffixed[MAX_BUILT_LEN];
            int written = snprintf(suffixed, sizeof(suffixed), "%s%s", built, ctx->suffixes[i]);
            if (written < 0 || written >= (int)sizeof(suffixed)) continue;
            if (!emit_candidate(ctx, suffixed)) return 0;
        }
        return 1;
    }

    for (int token_index = 0; token_index < token_count; token_index++) {
        if (used[token_index]) continue;
        used[token_index] = 1;
        const string_vec *token_variants = &variants[token_index];
        for (int i = 0; i < token_variants->count; i++) {
            char next[MAX_BUILT_LEN];
            int written;
            if (built_length == 0) {
                written = snprintf(next, sizeof(next), "%s", token_variants->items[i]);
            } else {
                written = snprintf(next, sizeof(next), "%s%s",
                                   built, token_variants->items[i]);
            }
            if (written < 0 || written >= (int)sizeof(next)) continue;
            if (written > ctx->max_length) continue;
            if (written >= ctx->min_length && !emit_candidate(ctx, next)) {
                used[token_index] = 0;
                return 0;
            }
            // Any longer candidate keeps this first character, so an
            // alpha-first rejection here also prunes the entire subtree.
            if (ctx->alpha_first && next[0] != '\0' &&
                !isalpha((unsigned char)next[0])) {
                continue;
            }
            if (!build_sequence(ctx, variants, used, depth + 1, token_count,
                                next, written)) {
                used[token_index] = 0;
                return 0;
            }
        }
        used[token_index] = 0;
    }
    return 1;
}

static void reset_counters(void) {
    atomic_store(&g_cancel_requested, 0);
    atomic_store(&g_generated, 0);
    atomic_store(&g_duplicates, 0);
    atomic_store(&g_skipped, 0);
    atomic_store(&g_processed, 0);
    atomic_store(&g_bytes_written, 0);
    atomic_store(&g_limit_reached, 0);
    atomic_store(&g_memory_error, 0);
}

JNIEXPORT jint JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_generateNative(
        JNIEnv *env, jobject thiz,
        jobjectArray j_tokens,
        jint j_min_length,
        jint j_max_length,
        jboolean j_case_variants,
        jboolean j_leet_variants,
        jobjectArray j_suffixes,
        jboolean j_alpha_first,
        jlong j_max_output_bytes,
        jstring j_output_path,
        jboolean j_count_only) {
    (void)thiz;
    if (pthread_mutex_trylock(&g_lock) != 0) return GEN_BUSY;
    reset_counters();

    if (j_tokens == NULL || j_output_path == NULL ||
        j_min_length < 1 || j_max_length < j_min_length ||
        j_max_length > 1024 || j_max_output_bytes < 1) {
        pthread_mutex_unlock(&g_lock);
        return GEN_INVALID;
    }

    jsize token_count = (*env)->GetArrayLength(env, j_tokens);
    if (token_count < 1 || token_count > MAX_TOKENS) {
        pthread_mutex_unlock(&g_lock);
        return GEN_INVALID;
    }

    const char *output_path_chars = (*env)->GetStringUTFChars(env, j_output_path, NULL);
    if (output_path_chars == NULL) {
        pthread_mutex_unlock(&g_lock);
        return GEN_MEMORY_ERROR;
    }
    char output_path[4096];
    if (strlen(output_path_chars) >= sizeof(output_path)) {
        (*env)->ReleaseStringUTFChars(env, j_output_path, output_path_chars);
        pthread_mutex_unlock(&g_lock);
        return GEN_INVALID;
    }
    strcpy(output_path, output_path_chars);
    (*env)->ReleaseStringUTFChars(env, j_output_path, output_path_chars);

    int result = GEN_OK;
    jsize suffix_count = 0;
    char **suffix_values = NULL;
    if (j_suffixes != NULL) {
        suffix_count = (*env)->GetArrayLength(env, j_suffixes);
        if (suffix_count > MAX_SUFFIXES) {
            pthread_mutex_unlock(&g_lock);
            return GEN_INVALID;
        }
    }
    if (suffix_count > 0) {
        suffix_values = (char **)calloc((size_t)suffix_count, sizeof(char *));
        if (suffix_values == NULL) {
            pthread_mutex_unlock(&g_lock);
            return GEN_MEMORY_ERROR;
        }
        for (jsize i = 0; i < suffix_count; i++) {
            jstring suffix = (jstring)(*env)->GetObjectArrayElement(env, j_suffixes, i);
            if (suffix == NULL) {
                result = GEN_INVALID;
                break;
            }
            const char *chars = (*env)->GetStringUTFChars(env, suffix, NULL);
            if (chars == NULL) {
                (*env)->DeleteLocalRef(env, suffix);
                result = GEN_MEMORY_ERROR;
                break;
            }
            size_t length = strlen(chars);
            if (length < 1 || length > MAX_SUFFIX_LEN ||
                strchr(chars, '\n') != NULL || strchr(chars, '\r') != NULL) {
                (*env)->ReleaseStringUTFChars(env, suffix, chars);
                (*env)->DeleteLocalRef(env, suffix);
                result = GEN_INVALID;
                break;
            }
            suffix_values[i] = strdup(chars);
            (*env)->ReleaseStringUTFChars(env, suffix, chars);
            (*env)->DeleteLocalRef(env, suffix);
            if (suffix_values[i] == NULL) {
                result = GEN_MEMORY_ERROR;
                break;
            }
        }
    }

    string_vec variants[MAX_TOKENS];
    memset(variants, 0, sizeof(variants));
    for (jsize i = 0; i < token_count; i++) {
        jstring token = (jstring)(*env)->GetObjectArrayElement(env, j_tokens, i);
        if (token == NULL) {
            result = GEN_INVALID;
            break;
        }
        const char *chars = (*env)->GetStringUTFChars(env, token, NULL);
        if (chars == NULL) {
            (*env)->DeleteLocalRef(env, token);
            result = GEN_MEMORY_ERROR;
            break;
        }
        size_t length = strlen(chars);
        if (length < 1 || length > MAX_TOKEN_LEN || strchr(chars, '\n') != NULL ||
            strchr(chars, '\r') != NULL) {
            (*env)->ReleaseStringUTFChars(env, token, chars);
            (*env)->DeleteLocalRef(env, token);
            result = GEN_INVALID;
            break;
        }
        if (!build_variants(chars, j_case_variants != JNI_FALSE,
                            j_leet_variants != JNI_FALSE, &variants[i])) {
            (*env)->ReleaseStringUTFChars(env, token, chars);
            (*env)->DeleteLocalRef(env, token);
            result = GEN_MEMORY_ERROR;
            break;
        }
        (*env)->ReleaseStringUTFChars(env, token, chars);
        (*env)->DeleteLocalRef(env, token);
    }

    FILE *output = NULL;
    hash_set dedup = {0};
    int count_only = j_count_only != JNI_FALSE;
    if (result == GEN_OK) {
        if (!hash_set_init(&dedup)) {
            result = GEN_MEMORY_ERROR;
        } else if (!count_only) {
            output = fopen(output_path, "wb");
            if (output == NULL) result = GEN_IO_ERROR;
        }
    }

    if (result == GEN_OK) {
        static char output_buffer[1 << 20];
        if (output != NULL) setvbuf(output, output_buffer, _IOFBF, sizeof(output_buffer));
        generate_context ctx = {
            .output = output,
            .dedup = &dedup,
            .alpha_first = j_alpha_first != JNI_FALSE,
            .min_length = j_min_length,
            .max_length = j_max_length,
            .suffixes = (const char **)suffix_values,
            .suffix_count = (int)suffix_count,
            .max_output_bytes = (long long)j_max_output_bytes,
            .count_only = count_only,
        };
        int used[MAX_TOKENS] = {0};
        char built[MAX_BUILT_LEN];
        if (!build_sequence(&ctx, variants, used, 0, token_count, built, 0)) {
            if (atomic_load(&g_cancel_requested)) {
                result = GEN_CANCELLED;
            } else if (atomic_load(&g_limit_reached)) {
                result = GEN_LIMIT_REACHED;
            } else if (atomic_load(&g_memory_error)) {
                result = GEN_MEMORY_ERROR;
            } else {
                result = GEN_IO_ERROR;
            }
        }
        if (output != NULL) {
            if (fflush(output) != 0 && result == GEN_OK) result = GEN_IO_ERROR;
            fclose(output);
        }
        hash_set_free(&dedup);
    } else {
        hash_set_free(&dedup);
    }

    for (int i = 0; i < MAX_TOKENS; i++) vec_free(&variants[i]);
    if (suffix_values != NULL) {
        for (jsize i = 0; i < suffix_count; i++) free(suffix_values[i]);
        free(suffix_values);
    }
    pthread_mutex_unlock(&g_lock);
    return result;
}

JNIEXPORT void JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_cancelNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    atomic_store(&g_cancel_requested, 1);
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_generatedCountNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jlong)atomic_load(&g_generated);
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_processedCountNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jlong)atomic_load(&g_processed);
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_duplicateCountNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jlong)atomic_load(&g_duplicates);
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_skippedCountNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jlong)atomic_load(&g_skipped);
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_bytesWrittenNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jlong)atomic_load(&g_bytes_written);
}

JNIEXPORT jboolean JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistGenerator_limitReachedNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return atomic_load(&g_limit_reached) ? JNI_TRUE : JNI_FALSE;
}
