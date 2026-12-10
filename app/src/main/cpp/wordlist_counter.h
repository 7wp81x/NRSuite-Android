/*
 * NRSuite native wordlist candidate counter.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

#ifndef NRSUITE_WORDLIST_COUNTER_H
#define NRSUITE_WORDLIST_COUNTER_H

#define NR_WORDLIST_COUNT_IO_ERROR (-1LL)
#define NR_WORDLIST_COUNT_TOO_LARGE (-2LL)

/*
 * Counts non-empty lines from the beginning of an already-open file
 * descriptor. Empty lines are skipped to match the cracker's tested-candidate
 * accounting. The function never reads past max_bytes. Returns a non-negative
 * count on success, NR_WORDLIST_COUNT_IO_ERROR on an I/O error, or
 * NR_WORDLIST_COUNT_TOO_LARGE when the file exceeds max_bytes.
 */
long long nr_count_wordlist_candidates_fd(int fd, long long max_bytes);

#endif
