/*
 * Host test for the native wordlist candidate counter.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#include "wordlist_counter.h"

static int write_all(int fd, const char *text) {
    size_t remaining = strlen(text);
    const char *cursor = text;
    while (remaining > 0) {
        ssize_t written = write(fd, cursor, remaining);
        if (written <= 0) return 0;
        cursor += written;
        remaining -= (size_t)written;
    }
    return 1;
}

static int write_large_file(int fd, long long bytes) {
    char block[4096];
    memset(block, 'a', sizeof(block));
    long long remaining = bytes;
    while (remaining > 0) {
        size_t chunk = remaining < (long long)sizeof(block) ? (size_t)remaining : sizeof(block);
        ssize_t written = write(fd, block, chunk);
        if (written <= 0) return 0;
        remaining -= written;
    }
    return 1;
}

static int run_case(const char *text, long long max_bytes, long long expected) {
    char path[] = "/tmp/nrsuite-wordlist-count-XXXXXX";
    int fd = mkstemp(path);
    if (fd < 0) return 0;
    int ok = write_all(fd, text) && lseek(fd, 0, SEEK_END) >= 0;
    if (ok) {
        long long actual = nr_count_wordlist_candidates_fd(fd, max_bytes);
        if (actual != expected) {
            fprintf(stderr, "expected %lld but got %lld for %s\n",
                    expected, actual, text);
            ok = 0;
        }
    }
    close(fd);
    unlink(path);
    return ok;
}

int main(void) {
    if (!run_case("alpha\nbeta\n", 1024, 2)) return 1;
    if (!run_case("alpha\n\n beta \r\n", 1024, 2)) return 1;
    if (!run_case("one\rtwo\rthree", 1024, 3)) return 1;
    if (!run_case("single-line-without-newline", 1024, 1)) return 1;
    if (!run_case("", 1024, 0)) return 1;
    if (!run_case("alpha\nbeta\n", 5, NR_WORDLIST_COUNT_TOO_LARGE)) return 1;

    char path[] = "/tmp/nrsuite-wordlist-large-XXXXXX";
    int fd = mkstemp(path);
    if (fd < 0) return 1;
    int ok = write_large_file(fd, 32) &&
        nr_count_wordlist_candidates_fd(fd, 16) == NR_WORDLIST_COUNT_TOO_LARGE;
    close(fd);
    unlink(path);
    if (!ok) return 1;

    puts("wordlist counter: PASS");
    return 0;
}
