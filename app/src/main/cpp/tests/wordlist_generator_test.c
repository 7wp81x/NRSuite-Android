/* Host-side tests for the native wordlist generator engine. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "../wordlist_generator.c"

static int write_variants(const char *token, string_vec *variants, int index) {
    if (!build_variants(token, 0, 0, &variants[index])) return 0;
    return 1;
}

static int generate_two_token_case(void) {
    const char *path = "/tmp/nrsuite-wordlist-generator-test.txt";
    string_vec variants[MAX_TOKENS];
    memset(variants, 0, sizeof(variants));
    if (!write_variants("ab", variants, 0) ||
        !write_variants("ab", variants, 1)) {
        return 0;
    }

    hash_set dedup = {0};
    if (!hash_set_init(&dedup, 16)) return 0;
    FILE *output = fopen(path, "wb");
    if (output == NULL) return 0;
    reset_counters();
    generate_context ctx = {
        .output = output,
        .dedup = dedup,
        .deduplicate = 1,
        .alpha_first = 0,
        .min_length = 4,
        .max_length = 8,
        .suffixes = NULL,
        .suffix_count = 0,
        .max_candidates = 100,
    };
    int permutation[MAX_TOKENS] = {0};
    int used[MAX_TOKENS] = {0};
    int completed = permute_tokens(&ctx, variants, 2, "", permutation, used, 0);
    fclose(output);
    hash_set_free(&dedup);
    for (int i = 0; i < MAX_TOKENS; i++) vec_free(&variants[i]);

    if (!completed) return 0;
    if (atomic_load(&g_generated) != 1) {
        fprintf(stderr, "expected one unique candidate, got %lld\n",
                (long long)atomic_load(&g_generated));
        return 0;
    }
    FILE *input = fopen(path, "rb");
    if (input == NULL) return 0;
    char line[128];
    int ok = fgets(line, sizeof(line), input) != NULL && strcmp(line, "abab\n") == 0;
    fclose(input);
    remove(path);
    return ok;
}

static int generate_custom_suffix_case(void) {
    const char *path = "/tmp/nrsuite-wordlist-generator-suffix-test.txt";
    const char *suffixes[] = {"123", "!"};
    string_vec variants[MAX_TOKENS];
    memset(variants, 0, sizeof(variants));
    if (!write_variants("password", variants, 0)) return 0;

    hash_set dedup = {0};
    if (!hash_set_init(&dedup, 16)) return 0;
    FILE *output = fopen(path, "wb");
    if (output == NULL) return 0;
    reset_counters();
    generate_context ctx = {
        .output = output,
        .dedup = dedup,
        .deduplicate = 1,
        .alpha_first = 0,
        .min_length = 8,
        .max_length = 20,
        .suffixes = suffixes,
        .suffix_count = 2,
        .max_candidates = 100,
    };
    int permutation[MAX_TOKENS] = {0};
    int used[MAX_TOKENS] = {0};
    int completed = permute_tokens(&ctx, variants, 1, "", permutation, used, 0);
    fclose(output);
    hash_set_free(&dedup);
    for (int i = 0; i < MAX_TOKENS; i++) vec_free(&variants[i]);

    if (!completed || atomic_load(&g_generated) != 3) {
        fprintf(stderr, "expected three suffix-aware candidates, got %lld\n",
                (long long)atomic_load(&g_generated));
        remove(path);
        return 0;
    }
    FILE *input = fopen(path, "rb");
    if (input == NULL) return 0;
    char lines[3][128];
    int count = 0;
    while (count < 3 && fgets(lines[count], sizeof(lines[count]), input) != NULL) {
        count++;
    }
    fclose(input);
    remove(path);
    return count == 3 &&
        strcmp(lines[0], "password\n") == 0 &&
        strcmp(lines[1], "password123\n") == 0 &&
        strcmp(lines[2], "password!\n") == 0;
}

int main(void) {
    if (!generate_two_token_case()) return 1;
    if (!generate_custom_suffix_case()) return 1;
    puts("wordlist_generator_known_answer_tests=PASS");
    return 0;
}
