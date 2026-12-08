/* Host-side tests for the native wordlist generator engine. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "../wordlist_generator.c"

static int write_variants(const char *token, string_vec *variants, int index) {
    if (!build_variants(token, 0, 0, &variants[index])) return 0;
    return 1;
}

int main(void) {
    const char *path = "/tmp/nrsuite-wordlist-generator-test.txt";
    string_vec variants[MAX_TOKENS];
    memset(variants, 0, sizeof(variants));
    if (!write_variants("ab", variants, 0) ||
        !write_variants("ab", variants, 1)) {
        return 1;
    }

    hash_set dedup = {0};
    if (!hash_set_init(&dedup, 16)) return 1;
    FILE *output = fopen(path, "wb");
    if (output == NULL) return 1;
    reset_counters();
    generate_context ctx = {
        .output = output,
        .dedup = dedup,
        .deduplicate = 1,
        .alpha_first = 0,
        .min_length = 4,
        .max_length = 8,
        .include_suffixes = 0,
        .max_candidates = 100,
    };
    int permutation[MAX_TOKENS] = {0};
    int used[MAX_TOKENS] = {0};
    int completed = permute_tokens(&ctx, variants, 2, "", permutation, used, 0);
    fclose(output);
    hash_set_free(&dedup);
    for (int i = 0; i < MAX_TOKENS; i++) vec_free(&variants[i]);

    if (!completed) return 1;
    if (atomic_load(&g_generated) != 1) {
        fprintf(stderr, "expected one unique candidate, got %lld\n",
                (long long)atomic_load(&g_generated));
        return 1;
    }
    FILE *input = fopen(path, "rb");
    if (input == NULL) return 1;
    char line[128];
    if (fgets(line, sizeof(line), input) == NULL || strcmp(line, "abab\n") != 0) {
        fclose(input);
        return 1;
    }
    fclose(input);
    remove(path);
    puts("wordlist_generator_known_answer_tests=PASS");
    return 0;
}
