/*
 * NRSuite native wordlist candidate counter.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Counting is intentionally done in C so large wordlists can be measured
 * without allocating the file in Kotlin. The caller caps counting at 10 MB;
 * files above that threshold are deliberately left uncounted so they cannot
 * delay cracker startup.
 */

#include <jni.h>
#include <errno.h>
#include <sys/stat.h>
#include <unistd.h>

#include "wordlist_counter.h"

#define COUNT_BUFFER_BYTES (64 * 1024)

long long nr_count_wordlist_candidates_fd(int fd, long long max_bytes) {
    if (fd < 0 || max_bytes <= 0) return NR_WORDLIST_COUNT_IO_ERROR;

    struct stat info;
    if (fstat(fd, &info) == 0) {
        if (S_ISREG(info.st_mode) && info.st_size > max_bytes) {
            return NR_WORDLIST_COUNT_TOO_LARGE;
        }
        if (S_ISREG(info.st_mode) && lseek(fd, 0, SEEK_SET) < 0) {
            return NR_WORDLIST_COUNT_IO_ERROR;
        }
    }

    char buffer[COUNT_BUFFER_BYTES];
    long long total_read = 0;
    long long candidates = 0;
    int has_data = 0;

    for (;;) {
        ssize_t read_count = read(fd, buffer, sizeof(buffer));
        if (read_count < 0) {
            if (errno == EINTR) continue;
            return NR_WORDLIST_COUNT_IO_ERROR;
        }
        if (read_count == 0) break;

        total_read += read_count;
        if (total_read > max_bytes) {
            return NR_WORDLIST_COUNT_TOO_LARGE;
        }

        for (ssize_t i = 0; i < read_count; i++) {
            char value = buffer[i];
            if (value == '\n' || value == '\r') {
                if (has_data) {
                    candidates++;
                    has_data = 0;
                }
            } else {
                has_data = 1;
            }
        }
    }

    if (has_data) candidates++;
    return candidates;
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_wordlist_NativeWordlistCounter_countCandidatesNative(
        JNIEnv *env,
        jclass clazz,
        jint fd,
        jlong max_bytes) {
    (void)env;
    (void)clazz;
    return (jlong)nr_count_wordlist_candidates_fd((int)fd, (long long)max_bytes);
}
