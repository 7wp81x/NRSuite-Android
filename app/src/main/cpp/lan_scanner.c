/*
 * NRSuite native IPv4 TCP connect scanner.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This is an ordinary connect() scanner: no raw sockets, no SYN crafting, no
 * packet injection, and no root-required APIs. The engine enforces bounded
 * concurrency, a global dispatch rate limit, per-probe timeouts, and prompt
 * cancellation. Kotlin owns public-network/subnet validation and UI state.
 */

#include <jni.h>
#include <android/log.h>
#include <arpa/inet.h>
#include <errno.h>
#include <fcntl.h>
#include <netinet/in.h>
#include <poll.h>
#include <pthread.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <time.h>
#include <unistd.h>

#define LOG_TAG "NRSuiteLan"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#define LAN_MAX_HOSTS 65536
#define LAN_MAX_PORTS 128
#define LAN_MAX_PROBES 1048576
#define LAN_MAX_CONCURRENCY 128
#define LAN_MAX_TIMEOUT_MS 5000
#define LAN_MIN_TIMEOUT_MS 100
#define LAN_MIN_RATE 10
#define LAN_MAX_RATE 1000
#define LAN_POLL_SLICE_MS 50

#define LAN_STATUS_FAILED 0
#define LAN_STATUS_OPEN 1
#define LAN_STATUS_REFUSED 2

typedef struct {
    int32_t ip;
    int32_t port;
} lan_job_t;

typedef struct {
    int32_t ip;
    int32_t port;
    int32_t latency_ms;
    int32_t status;
} lan_result_t;

typedef struct {
    pthread_mutex_t lock;
    pthread_cond_t cond;

    lan_job_t *jobs;
    size_t job_count;
    size_t next_job;

    lan_result_t *results;
    size_t result_count;
    size_t result_capacity;
    size_t result_delivered;

    int timeout_ms;
    int max_concurrent;
    int rate_limit_per_second;
    uint64_t dispatch_interval_ns;
    uint64_t next_dispatch_ns;

    int completed_count;
    int open_count;
    int refused_count;
    int failed_count;
    volatile int cancel_requested;
    int started;

    pthread_t *threads;
    int thread_count;
} lan_session_t;

static uint64_t monotonic_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t) ts.tv_sec * 1000000000ULL + (uint64_t) ts.tv_nsec;
}

static struct timespec monotonic_deadline_after_ns(uint64_t wait_ns) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    uint64_t nsec = (uint64_t) ts.tv_nsec + wait_ns;
    ts.tv_sec += (time_t) (nsec / 1000000000ULL);
    ts.tv_nsec = (long) (nsec % 1000000000ULL);
    return ts;
}

static int probe_tcp(int32_t host_ip, int32_t port, int timeout_ms,
                     lan_session_t *session) {
    int fd = socket(AF_INET, SOCK_STREAM, 0);
    if (fd < 0) return LAN_STATUS_FAILED;

    int flags = fcntl(fd, F_GETFL, 0);
    if (flags < 0 || fcntl(fd, F_SETFL, flags | O_NONBLOCK) < 0) {
        close(fd);
        return LAN_STATUS_FAILED;
    }

    struct sockaddr_in addr;
    memset(&addr, 0, sizeof(addr));
    addr.sin_family = AF_INET;
    addr.sin_port = htons((uint16_t) port);
    addr.sin_addr.s_addr = htonl((uint32_t) host_ip);

    int status = LAN_STATUS_FAILED;
    int rc = connect(fd, (struct sockaddr *) &addr, sizeof(addr));
    if (rc == 0) {
        status = LAN_STATUS_OPEN;
    } else if (errno == ECONNREFUSED) {
        status = LAN_STATUS_REFUSED;
    } else if (errno == EINPROGRESS || errno == EWOULDBLOCK) {
        struct pollfd pfd;
        pfd.fd = fd;
        pfd.events = POLLOUT;
        pfd.revents = 0;

        uint64_t deadline = monotonic_ns() + (uint64_t) timeout_ms * 1000000ULL;
        for (;;) {
            if (__atomic_load_n(&session->cancel_requested, __ATOMIC_RELAXED)) {
                status = LAN_STATUS_FAILED;
                break;
            }
            uint64_t now = monotonic_ns();
            if (now >= deadline) {
                status = LAN_STATUS_FAILED;
                break;
            }
            uint64_t remaining_ms = (deadline - now) / 1000000ULL;
            int slice = remaining_ms > LAN_POLL_SLICE_MS
                        ? LAN_POLL_SLICE_MS
                        : (int) remaining_ms;
            if (slice < 1) slice = 1;
            int poll_rc = poll(&pfd, 1, slice);
            if (poll_rc > 0) {
                int socket_error = 0;
                socklen_t len = sizeof(socket_error);
                if (getsockopt(fd, SOL_SOCKET, SO_ERROR, &socket_error, &len) == 0) {
                    if (socket_error == 0) {
                        status = LAN_STATUS_OPEN;
                    } else if (socket_error == ECONNREFUSED) {
                        status = LAN_STATUS_REFUSED;
                    } else {
                        status = LAN_STATUS_FAILED;
                    }
                }
                break;
            }
            if (poll_rc < 0 && errno != EINTR) break;
        }
    } else {
        status = LAN_STATUS_FAILED;
    }

    close(fd);
    return status;
}

static void *lan_worker_main(void *arg) {
    lan_session_t *session = (lan_session_t *) arg;
    for (;;) {
        lan_job_t job;
        memset(&job, 0, sizeof(job));

        pthread_mutex_lock(&session->lock);
        for (;;) {
            if (__atomic_load_n(&session->cancel_requested, __ATOMIC_RELAXED)) {
                pthread_mutex_unlock(&session->lock);
                return NULL;
            }
            if (session->next_job >= session->job_count) {
                pthread_mutex_unlock(&session->lock);
                return NULL;
            }
            uint64_t now = monotonic_ns();
            if (session->next_dispatch_ns <= now) {
                session->next_dispatch_ns = now + session->dispatch_interval_ns;
                job = session->jobs[session->next_job++];
                pthread_cond_signal(&session->cond);
                break;
            }
            uint64_t wait_ns = session->next_dispatch_ns - now;
            if (wait_ns > 200000000ULL) wait_ns = 200000000ULL;
            struct timespec deadline = monotonic_deadline_after_ns(wait_ns);
            pthread_cond_timedwait(&session->cond, &session->lock, &deadline);
        }
        pthread_mutex_unlock(&session->lock);

        uint64_t started = monotonic_ns();
        int status = probe_tcp(job.ip, job.port, session->timeout_ms, session);
        uint64_t elapsed_ns = monotonic_ns() - started;
        int latency_ms = (int) (elapsed_ns / 1000000ULL);
        if (latency_ms < 0) latency_ms = 0;

        pthread_mutex_lock(&session->lock);
        session->completed_count++;
        if (status == LAN_STATUS_OPEN) {
            session->open_count++;
        } else if (status == LAN_STATUS_REFUSED) {
            session->refused_count++;
        } else {
            session->failed_count++;
        }
        if (status != LAN_STATUS_FAILED &&
            session->result_count < session->result_capacity) {
            lan_result_t result;
            result.ip = job.ip;
            result.port = job.port;
            result.latency_ms = latency_ms;
            result.status = status;
            session->results[session->result_count++] = result;
        }
        pthread_mutex_unlock(&session->lock);
    }
}

static void destroy_session(lan_session_t *session) {
    if (session == NULL) return;
    pthread_mutex_lock(&session->lock);
    __atomic_store_n(&session->cancel_requested, 1, __ATOMIC_RELAXED);
    pthread_cond_broadcast(&session->cond);
    int thread_count = session->thread_count;
    pthread_t *threads = session->threads;
    pthread_mutex_unlock(&session->lock);

    if (threads != NULL) {
        for (int i = 0; i < thread_count; i++) {
            pthread_join(threads[i], NULL);
        }
    }

    free(threads);
    free(session->jobs);
    free(session->results);
    pthread_cond_destroy(&session->cond);
    pthread_mutex_destroy(&session->lock);
    free(session);
}

static lan_session_t *session_from_handle(jlong handle) {
    if (handle == 0) return NULL;
    return (lan_session_t *) (intptr_t) handle;
}

JNIEXPORT jint JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativeSelfTest(
        JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    return 1;
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativeCreate(
        JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    lan_session_t *session = (lan_session_t *) calloc(1, sizeof(lan_session_t));
    if (session == NULL) return 0;

    if (pthread_mutex_init(&session->lock, NULL) != 0) {
        free(session);
        return 0;
    }
    pthread_condattr_t attr;
    if (pthread_condattr_init(&attr) != 0) {
        pthread_mutex_destroy(&session->lock);
        free(session);
        return 0;
    }
    if (pthread_condattr_setclock(&attr, CLOCK_MONOTONIC) != 0 ||
        pthread_cond_init(&session->cond, &attr) != 0) {
        pthread_condattr_destroy(&attr);
        pthread_mutex_destroy(&session->lock);
        free(session);
        return 0;
    }
    pthread_condattr_destroy(&attr);
    return (jlong) (intptr_t) session;
}

JNIEXPORT jboolean JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativeStart(
        JNIEnv *env,
        jobject thiz,
        jlong handle,
        jintArray hosts_array,
        jintArray ports_array,
        jint connect_timeout_ms,
        jint max_concurrent,
        jint rate_limit_per_second) {
    (void) thiz;
    lan_session_t *session = session_from_handle(handle);
    if (session == NULL || hosts_array == NULL || ports_array == NULL) {
        return JNI_FALSE;
    }

    jsize host_len = (*env)->GetArrayLength(env, hosts_array);
    jsize port_len = (*env)->GetArrayLength(env, ports_array);
    if (host_len <= 0 || host_len > LAN_MAX_HOSTS ||
        port_len <= 0 || port_len > LAN_MAX_PORTS) {
        return JNI_FALSE;
    }
    size_t job_count = (size_t) host_len * (size_t) port_len;
    if (job_count == 0 || job_count > LAN_MAX_PROBES) {
        return JNI_FALSE;
    }

    jint *hosts = (jint *) malloc((size_t) host_len * sizeof(jint));
    jint *ports = (jint *) malloc((size_t) port_len * sizeof(jint));
    lan_job_t *jobs = (lan_job_t *) calloc(job_count, sizeof(lan_job_t));
    lan_result_t *results = (lan_result_t *) calloc(job_count, sizeof(lan_result_t));
    if (hosts == NULL || ports == NULL || jobs == NULL || results == NULL) {
        free(hosts);
        free(ports);
        free(jobs);
        free(results);
        return JNI_FALSE;
    }
    (*env)->GetIntArrayRegion(env, hosts_array, 0, host_len, hosts);
    (*env)->GetIntArrayRegion(env, ports_array, 0, port_len, ports);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        free(hosts);
        free(ports);
        free(jobs);
        free(results);
        return JNI_FALSE;
    }

    size_t cursor = 0;
    for (jsize h = 0; h < host_len; h++) {
        for (jsize p = 0; p < port_len; p++) {
            if (ports[p] < 1 || ports[p] > 65535) {
                free(hosts);
                free(ports);
                free(jobs);
                free(results);
                return JNI_FALSE;
            }
            jobs[cursor].ip = hosts[h];
            jobs[cursor].port = ports[p];
            cursor++;
        }
    }
    free(hosts);
    free(ports);

    int timeout_ms = connect_timeout_ms;
    if (timeout_ms < LAN_MIN_TIMEOUT_MS) timeout_ms = LAN_MIN_TIMEOUT_MS;
    if (timeout_ms > LAN_MAX_TIMEOUT_MS) timeout_ms = LAN_MAX_TIMEOUT_MS;
    int concurrency = max_concurrent;
    if (concurrency < 1) concurrency = 1;
    if (concurrency > LAN_MAX_CONCURRENCY) concurrency = LAN_MAX_CONCURRENCY;
    if ((size_t) concurrency > job_count) concurrency = (int) job_count;
    int rate = rate_limit_per_second;
    if (rate < LAN_MIN_RATE) rate = LAN_MIN_RATE;
    if (rate > LAN_MAX_RATE) rate = LAN_MAX_RATE;

    pthread_mutex_lock(&session->lock);
    if (session->started) {
        pthread_mutex_unlock(&session->lock);
        free(jobs);
        free(results);
        return JNI_FALSE;
    }
    session->jobs = jobs;
    session->job_count = job_count;
    session->next_job = 0;
    session->results = results;
    session->result_count = 0;
    session->result_capacity = job_count;
    session->result_delivered = 0;
    session->timeout_ms = timeout_ms;
    session->max_concurrent = concurrency;
    session->rate_limit_per_second = rate;
    session->dispatch_interval_ns = 1000000000ULL / (uint64_t) rate;
    session->next_dispatch_ns = monotonic_ns();
    session->completed_count = 0;
    session->open_count = 0;
    session->refused_count = 0;
    session->failed_count = 0;
    __atomic_store_n(&session->cancel_requested, 0, __ATOMIC_RELAXED);
    session->threads = (pthread_t *) calloc((size_t) concurrency, sizeof(pthread_t));
    if (session->threads == NULL) {
        session->jobs = NULL;
        session->results = NULL;
        session->job_count = 0;
        session->result_capacity = 0;
        pthread_mutex_unlock(&session->lock);
        free(jobs);
        free(results);
        return JNI_FALSE;
    }
    session->thread_count = 0;
    session->started = 1;

    int created = 0;
    for (int i = 0; i < concurrency; i++) {
        if (pthread_create(&session->threads[i], NULL, lan_worker_main, session) != 0) {
            break;
        }
        created++;
        session->thread_count = created;
    }
    if (created != concurrency) {
        __atomic_store_n(&session->cancel_requested, 1, __ATOMIC_RELAXED);
        pthread_cond_broadcast(&session->cond);
        session->started = 0;
        session->thread_count = created;
        pthread_mutex_unlock(&session->lock);

        for (int i = 0; i < created; i++) {
            pthread_join(session->threads[i], NULL);
        }
        free(session->threads);
        session->threads = NULL;
        session->thread_count = 0;
        free(session->jobs);
        free(session->results);
        session->jobs = NULL;
        session->results = NULL;
        session->job_count = 0;
        session->result_capacity = 0;
        return JNI_FALSE;
    }
    pthread_mutex_unlock(&session->lock);
    return JNI_TRUE;
}

JNIEXPORT jintArray JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativePoll(
        JNIEnv *env, jobject thiz, jlong handle, jint max_events) {
    (void) thiz;
    lan_session_t *session = session_from_handle(handle);
    if (session == NULL) return (*env)->NewIntArray(env, 0);

    int limit = max_events;
    if (limit < 1) limit = 1;
    if (limit > 2048) limit = 2048;

    pthread_mutex_lock(&session->lock);
    size_t available = session->result_count - session->result_delivered;
    size_t count = available < (size_t) limit ? available : (size_t) limit;
    jint *packed = NULL;
    if (count > 0) {
        packed = (jint *) malloc(count * 4 * sizeof(jint));
        if (packed == NULL) count = 0;
    }
    if (count > 0) {
        for (size_t i = 0; i < count; i++) {
            lan_result_t result = session->results[session->result_delivered + i];
            packed[i * 4] = result.ip;
            packed[i * 4 + 1] = result.port;
            packed[i * 4 + 2] = result.latency_ms;
            packed[i * 4 + 3] = result.status;
        }
        session->result_delivered += count;
    }
    pthread_mutex_unlock(&session->lock);

    jintArray output = (*env)->NewIntArray(env, (jsize) (count * 4));
    if (output != NULL && count > 0) {
        (*env)->SetIntArrayRegion(env, output, 0, (jsize) (count * 4), packed);
    }
    free(packed);
    return output;
}

JNIEXPORT jlongArray JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativeProgress(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) thiz;
    lan_session_t *session = session_from_handle(handle);
    jlong values[5] = {0, 0, 0, 0, 0};
    if (session != NULL) {
        pthread_mutex_lock(&session->lock);
        values[0] = session->completed_count;
        values[1] = (jlong) session->job_count;
        values[2] = session->open_count;
        values[3] = session->refused_count;
        values[4] = session->failed_count;
        pthread_mutex_unlock(&session->lock);
    }
    jlongArray output = (*env)->NewLongArray(env, 5);
    if (output != NULL) {
        (*env)->SetLongArrayRegion(env, output, 0, 5, values);
    }
    return output;
}

JNIEXPORT jboolean JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativeIsDone(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) env;
    (void) thiz;
    lan_session_t *session = session_from_handle(handle);
    if (session == NULL) return JNI_TRUE;
    pthread_mutex_lock(&session->lock);
    int cancelled = __atomic_load_n(&session->cancel_requested, __ATOMIC_RELAXED);
    int done = cancelled ||
               session->job_count == 0 ||
               (size_t) session->completed_count >= session->job_count;
    pthread_mutex_unlock(&session->lock);
    return done ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativeCancel(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) env;
    (void) thiz;
    lan_session_t *session = session_from_handle(handle);
    if (session == NULL) return;
    pthread_mutex_lock(&session->lock);
    __atomic_store_n(&session->cancel_requested, 1, __ATOMIC_RELAXED);
    pthread_cond_broadcast(&session->cond);
    pthread_mutex_unlock(&session->lock);
}

JNIEXPORT void JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanScanner_nativeDestroy(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) env;
    (void) thiz;
    destroy_session(session_from_handle(handle));
}
