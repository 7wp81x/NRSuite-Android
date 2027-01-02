/*
 * NRSuite native unprivileged UDP/TTL route discovery.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This is a best-effort route discovery helper built on ordinary UDP sockets,
 * IP_TTL and IP_RECVERR error-queue handling. It does not use raw sockets,
 * packet injection, or root-required APIs. Results are bounded and partial
 * paths are normal on networks that filter ICMP errors.
 */

#include <jni.h>
#include <android/log.h>
#include <arpa/inet.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/errqueue.h>
#include <netinet/in.h>
#include <netinet/ip_icmp.h>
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

#ifndef IP_RECVERR
#define IP_RECVERR 11
#endif
#ifndef IP_TTL
#define IP_TTL 2
#endif
#ifndef SO_EE_ORIGIN_ICMP
#define SO_EE_ORIGIN_ICMP 2
#endif

#define TRACE_MAX_HOPS 8
#define TRACE_MAX_PROBES_PER_HOP 5
#define TRACE_MAX_RTT_SAMPLES 3
#define TRACE_MAX_CONSECUTIVE_MISSES 3
#define TRACE_MIN_HOP_TIMEOUT_MS 100
#define TRACE_MAX_HOP_TIMEOUT_MS 5000
#define TRACE_MIN_OVERALL_TIMEOUT_MS 1000
#define TRACE_MAX_OVERALL_TIMEOUT_MS 30000
#define TRACE_POLL_SLICE_MS 20

#define TRACE_STATUS_RUNNING 0
#define TRACE_STATUS_DESTINATION 1
#define TRACE_STATUS_MAX_HOPS 2
#define TRACE_STATUS_NO_RESPONSE 3
#define TRACE_STATUS_CANCELLED 4
#define TRACE_STATUS_UNSUPPORTED 5
#define TRACE_STATUS_SOCKET_ERROR 6
#define TRACE_STATUS_PUBLIC_HOP 7
#define TRACE_STATUS_TIMEOUT 8
#define TRACE_STATUS_UNREACHABLE 9

typedef struct {
    int32_t hop;
    int32_t ip;
    int32_t rtt_ms[TRACE_MAX_RTT_SAMPLES];
    int32_t response_count;
} trace_hop_result_t;

typedef struct {
    pthread_mutex_t lock;
    pthread_cond_t cond;

    int32_t target_ip;
    int max_hops;
    int probes_per_hop;
    int hop_timeout_ms;
    int overall_timeout_ms;
    int stop_at_public_hop;

    trace_hop_result_t hops[TRACE_MAX_HOPS];
    int completed_hops;
    int delivered_hops;
    int current_hop;
    int status;
    int done;
    int started;
    volatile int cancel_requested;

    pthread_t thread;
} trace_session_t;

static uint64_t trace_monotonic_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t) ts.tv_sec * 1000000000ULL + (uint64_t) ts.tv_nsec;
}

static int is_rfc1918(uint32_t ip) {
    return (ip >= 0x0A000000U && ip <= 0x0AFFFFFFU) ||
           (ip >= 0xAC100000U && ip <= 0xAC1FFFFFU) ||
           (ip >= 0xC0A80000U && ip <= 0xC0A8FFFFU);
}

static int trace_is_cancelled(trace_session_t *session) {
    return __atomic_load_n(&session->cancel_requested, __ATOMIC_RELAXED) != 0;
}

static void trace_store_hop(trace_session_t *session, const trace_hop_result_t *hop) {
    pthread_mutex_lock(&session->lock);
    if (session->completed_hops < TRACE_MAX_HOPS) {
        session->hops[session->completed_hops++] = *hop;
    }
    if (hop->hop > session->current_hop) {
        session->current_hop = hop->hop;
    }
    pthread_cond_broadcast(&session->cond);
    pthread_mutex_unlock(&session->lock);
}

/**
 * Drains queued IP_RECVERR messages. The actual error originator (the router
 * that emitted the ICMP error) is carried in the IP_RECVERR ancillary data
 * after sock_extended_err, accessed with SO_EE_OFFENDER(). msg_name is the
 * socket peer/original destination and must not be used as the hop address.
 */
static void trace_drain_errors(
        int fd,
        trace_session_t *session,
        trace_hop_result_t *hop,
        int *destination_reached,
        int *unreachable_reached,
        uint64_t batch_started_ns) {
    for (;;) {
        struct sockaddr_in origin;
        memset(&origin, 0, sizeof(origin));
        unsigned char control[512];
        unsigned char payload[256];
        struct iovec iov;
        iov.iov_base = payload;
        iov.iov_len = sizeof(payload);

        struct msghdr msg;
        memset(&msg, 0, sizeof(msg));
        msg.msg_name = &origin;
        msg.msg_namelen = sizeof(origin);
        msg.msg_iov = &iov;
        msg.msg_iovlen = 1;
        msg.msg_control = control;
        msg.msg_controllen = sizeof(control);

        int rc = recvmsg(fd, &msg, MSG_ERRQUEUE | MSG_DONTWAIT);
        if (rc < 0) {
            if (errno == EAGAIN || errno == EWOULDBLOCK || errno == EINTR) break;
            break;
        }

        (void) origin;

        for (struct cmsghdr *cmsg = CMSG_FIRSTHDR(&msg);
             cmsg != NULL;
             cmsg = CMSG_NXTHDR(&msg, cmsg)) {
            if (cmsg->cmsg_level != IPPROTO_IP || cmsg->cmsg_type != IP_RECVERR) {
                continue;
            }
            if (cmsg->cmsg_len < CMSG_LEN(sizeof(struct sock_extended_err))) {
                continue;
            }
            const struct sock_extended_err *ee =
                    (const struct sock_extended_err *) CMSG_DATA(cmsg);
            if (ee->ee_origin != SO_EE_ORIGIN_ICMP) {
                continue;
            }

            int offender_ip = 0;
            if (cmsg->cmsg_len >=
                CMSG_LEN(sizeof(struct sock_extended_err) + sizeof(struct sockaddr_in))) {
                const struct sockaddr *offender = SO_EE_OFFENDER(ee);
                if (offender != NULL && offender->sa_family == AF_INET) {
                    const struct sockaddr_in *sin =
                            (const struct sockaddr_in *) offender;
                    if (sin->sin_addr.s_addr != 0) {
                        offender_ip = (int32_t) ntohl(sin->sin_addr.s_addr);
                    }
                }
            }

            if (ee->ee_type == ICMP_TIME_EXCEEDED) {
                if (offender_ip != 0) {
                    if (hop->ip == 0) {
                        hop->ip = offender_ip;
                    }
                    if (hop->response_count < TRACE_MAX_RTT_SAMPLES) {
                        uint64_t elapsed = trace_monotonic_ns() - batch_started_ns;
                        hop->rtt_ms[hop->response_count++] =
                                (int32_t) (elapsed / 1000000ULL);
                    }
                }
            } else if (ee->ee_type == ICMP_DEST_UNREACH) {
                if (ee->ee_code == ICMP_PORT_UNREACH) {
                    *destination_reached = 1;
                    if (hop->ip == 0) {
                        hop->ip = offender_ip != 0 ? offender_ip : session->target_ip;
                    }
                    if (hop->response_count < TRACE_MAX_RTT_SAMPLES) {
                        uint64_t elapsed = trace_monotonic_ns() - batch_started_ns;
                        hop->rtt_ms[hop->response_count++] =
                                (int32_t) (elapsed / 1000000ULL);
                    }
                } else {
                    // A non-port-unreachable ICMP error terminates forwarding.
                    // Record the reporting router once, then stop at this TTL:
                    // continuing would repeat the same gateway on every higher
                    // TTL and create fake duplicate hops.
                    *unreachable_reached = 1;
                    if (hop->ip == 0 && offender_ip != 0) {
                        hop->ip = offender_ip;
                        if (hop->response_count < TRACE_MAX_RTT_SAMPLES) {
                            uint64_t elapsed = trace_monotonic_ns() - batch_started_ns;
                            hop->rtt_ms[hop->response_count++] =
                                    (int32_t) (elapsed / 1000000ULL);
                        }
                    }
                }
            }
        }
    }
}

static void *trace_worker_main(void *arg) {
    trace_session_t *session = (trace_session_t *) arg;
    int fd = -1;
    int status = TRACE_STATUS_SOCKET_ERROR;
    int consecutive_misses = 0;
    int last_responder_ip = 0;
    uint64_t overall_deadline = trace_monotonic_ns() +
            (uint64_t) session->overall_timeout_ms * 1000000ULL;

    struct sockaddr_in target;
    memset(&target, 0, sizeof(target));
    target.sin_family = AF_INET;
    target.sin_port = htons((uint16_t) 33434);
    target.sin_addr.s_addr = htonl((uint32_t) session->target_ip);

    status = TRACE_STATUS_MAX_HOPS;
    for (int ttl = 1; ttl <= session->max_hops; ttl++) {
        if (trace_is_cancelled(session)) {
            status = TRACE_STATUS_CANCELLED;
            break;
        }
        uint64_t now = trace_monotonic_ns();
        if (now >= overall_deadline) {
            status = TRACE_STATUS_TIMEOUT;
            break;
        }

        // Use a fresh connected UDP socket per TTL. This isolates the
        // IP_RECVERR queue so a late ICMP error from an earlier TTL cannot be
        // mistaken for the current hop and duplicated down the route chain.
        fd = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP);
        if (fd < 0) {
            LOGE("trace socket() failed: %s", strerror(errno));
            status = TRACE_STATUS_SOCKET_ERROR;
            break;
        }
        int one = 1;
        if (setsockopt(fd, IPPROTO_IP, IP_RECVERR, &one, sizeof(one)) < 0) {
            LOGE("trace IP_RECVERR unsupported: %s", strerror(errno));
            status = TRACE_STATUS_UNSUPPORTED;
            close(fd);
            fd = -1;
            break;
        }
        if (connect(fd, (struct sockaddr *) &target, sizeof(target)) < 0) {
            LOGE("trace UDP connect failed: %s", strerror(errno));
            status = TRACE_STATUS_SOCKET_ERROR;
            close(fd);
            fd = -1;
            break;
        }
        if (setsockopt(fd, IPPROTO_IP, IP_TTL, &ttl, sizeof(ttl)) < 0) {
            LOGE("trace IP_TTL failed: %s", strerror(errno));
            status = TRACE_STATUS_UNSUPPORTED;
            close(fd);
            fd = -1;
            break;
        }

        trace_hop_result_t hop;
        memset(&hop, 0, sizeof(hop));
        hop.hop = ttl;
        for (int i = 0; i < TRACE_MAX_RTT_SAMPLES; i++) {
            hop.rtt_ms[i] = -1;
        }

        uint64_t batch_started_ns = trace_monotonic_ns();
        uint64_t hop_deadline = batch_started_ns +
                (uint64_t) session->hop_timeout_ms * 1000000ULL;
        int destination_reached = 0;
        int unreachable_reached = 0;

        unsigned char probe = (unsigned char) (ttl & 0xFF);
        for (int probe_index = 0; probe_index < session->probes_per_hop; probe_index++) {
            if (trace_is_cancelled(session)) break;
            send(fd, &probe, sizeof(probe), 0);
        }

        while (!trace_is_cancelled(session)) {
            uint64_t now_ns = trace_monotonic_ns();
            if (now_ns >= overall_deadline) break;
            if (now_ns >= hop_deadline) break;
            if (hop.response_count >= session->probes_per_hop && hop.response_count > 0) {
                break;
            }
            if (destination_reached || unreachable_reached) break;

            uint64_t remaining_ns = hop_deadline - now_ns;
            int remaining_ms = (int) (remaining_ns / 1000000ULL);
            if (remaining_ms < 1) remaining_ms = 1;
            int slice = remaining_ms > TRACE_POLL_SLICE_MS
                    ? TRACE_POLL_SLICE_MS
                    : remaining_ms;
            struct pollfd pfd;
            pfd.fd = fd;
            pfd.events = POLLERR;
            pfd.revents = 0;
            poll(&pfd, 1, slice);
            trace_drain_errors(
                    fd,
                    session,
                    &hop,
                    &destination_reached,
                    &unreachable_reached,
                    batch_started_ns);
        }

        close(fd);
        fd = -1;

        if (trace_is_cancelled(session)) {
            status = TRACE_STATUS_CANCELLED;
            break;
        }

        int has_response = hop.response_count > 0 && hop.ip != 0;
        if (has_response && !destination_reached && hop.ip == last_responder_ip) {
            // The same router answered again for a higher TTL. That is not a
            // new hop; stop instead of emitting a duplicated IP chain.
            status = TRACE_STATUS_NO_RESPONSE;
            break;
        }

        trace_store_hop(session, &hop);
        if (has_response) {
            last_responder_ip = hop.ip;
        }

        if (trace_monotonic_ns() >= overall_deadline) {
            status = TRACE_STATUS_TIMEOUT;
            break;
        }
        if (destination_reached) {
            status = TRACE_STATUS_DESTINATION;
            break;
        }
        if (unreachable_reached) {
            status = TRACE_STATUS_UNREACHABLE;
            break;
        }
        if (hop.response_count > 0) {
            consecutive_misses = 0;
            if (session->stop_at_public_hop &&
                hop.ip != 0 &&
                !is_rfc1918((uint32_t) hop.ip)) {
                status = TRACE_STATUS_PUBLIC_HOP;
                break;
            }
        } else {
            consecutive_misses++;
            if (consecutive_misses >= TRACE_MAX_CONSECUTIVE_MISSES) {
                status = TRACE_STATUS_NO_RESPONSE;
                break;
            }
        }
    }

    if (fd >= 0) close(fd);
    pthread_mutex_lock(&session->lock);
    session->status = status;
    session->done = 1;
    pthread_cond_broadcast(&session->cond);
    pthread_mutex_unlock(&session->lock);
    return NULL;
}

static trace_session_t *trace_session_from_handle(jlong handle) {
    if (handle == 0) return NULL;
    return (trace_session_t *) (intptr_t) handle;
}

JNIEXPORT jint JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceSelfTest(
        JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    return 1;
}

JNIEXPORT jlong JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceCreate(
        JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    trace_session_t *session = (trace_session_t *) calloc(1, sizeof(trace_session_t));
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
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceStart(
        JNIEnv *env,
        jobject thiz,
        jlong handle,
        jint target_ip,
        jint max_hops,
        jint probes_per_hop,
        jint hop_timeout_ms,
        jint overall_timeout_ms,
        jboolean stop_at_public_hop) {
    (void) env;
    (void) thiz;
    trace_session_t *session = trace_session_from_handle(handle);
    if (session == NULL || target_ip == 0) return JNI_FALSE;

    int clamped_hops = max_hops;
    if (clamped_hops < 1) clamped_hops = 1;
    if (clamped_hops > TRACE_MAX_HOPS) clamped_hops = TRACE_MAX_HOPS;
    int clamped_probes = probes_per_hop;
    if (clamped_probes < 1) clamped_probes = 1;
    if (clamped_probes > TRACE_MAX_PROBES_PER_HOP) {
        clamped_probes = TRACE_MAX_PROBES_PER_HOP;
    }
    int clamped_hop_timeout = hop_timeout_ms;
    if (clamped_hop_timeout < TRACE_MIN_HOP_TIMEOUT_MS) {
        clamped_hop_timeout = TRACE_MIN_HOP_TIMEOUT_MS;
    }
    if (clamped_hop_timeout > TRACE_MAX_HOP_TIMEOUT_MS) {
        clamped_hop_timeout = TRACE_MAX_HOP_TIMEOUT_MS;
    }
    int clamped_overall = overall_timeout_ms;
    if (clamped_overall < TRACE_MIN_OVERALL_TIMEOUT_MS) {
        clamped_overall = TRACE_MIN_OVERALL_TIMEOUT_MS;
    }
    if (clamped_overall > TRACE_MAX_OVERALL_TIMEOUT_MS) {
        clamped_overall = TRACE_MAX_OVERALL_TIMEOUT_MS;
    }

    pthread_mutex_lock(&session->lock);
    if (session->started) {
        pthread_mutex_unlock(&session->lock);
        return JNI_FALSE;
    }
    session->target_ip = target_ip;
    session->max_hops = clamped_hops;
    session->probes_per_hop = clamped_probes;
    session->hop_timeout_ms = clamped_hop_timeout;
    session->overall_timeout_ms = clamped_overall;
    session->stop_at_public_hop = stop_at_public_hop ? 1 : 0;
    session->completed_hops = 0;
    session->delivered_hops = 0;
    session->current_hop = 0;
    session->status = TRACE_STATUS_RUNNING;
    session->done = 0;
    __atomic_store_n(&session->cancel_requested, 0, __ATOMIC_RELAXED);
    session->started = 1;
    if (pthread_create(&session->thread, NULL, trace_worker_main, session) != 0) {
        session->started = 0;
        session->done = 1;
        session->status = TRACE_STATUS_SOCKET_ERROR;
        pthread_mutex_unlock(&session->lock);
        return JNI_FALSE;
    }
    pthread_mutex_unlock(&session->lock);
    return JNI_TRUE;
}

JNIEXPORT jintArray JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTracePoll(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) thiz;
    trace_session_t *session = trace_session_from_handle(handle);
    if (session == NULL) return (*env)->NewIntArray(env, 0);

    pthread_mutex_lock(&session->lock);
    int available = session->completed_hops - session->delivered_hops;
    int count = available > 0 ? available : 0;
    if (count > TRACE_MAX_HOPS) count = TRACE_MAX_HOPS;
    jint *packed = NULL;
    if (count > 0) {
        packed = (jint *) malloc((size_t) count * 6 * sizeof(jint));
        if (packed == NULL) count = 0;
    }
    if (count > 0) {
        for (int i = 0; i < count; i++) {
            const trace_hop_result_t *hop =
                    &session->hops[session->delivered_hops + i];
            int base = i * 6;
            packed[base] = hop->hop;
            packed[base + 1] = hop->ip;
            packed[base + 2] = hop->rtt_ms[0];
            packed[base + 3] = hop->rtt_ms[1];
            packed[base + 4] = hop->rtt_ms[2];
            packed[base + 5] = hop->response_count;
        }
        session->delivered_hops += count;
    }
    pthread_mutex_unlock(&session->lock);

    jintArray output = (*env)->NewIntArray(env, count * 6);
    if (output != NULL && count > 0) {
        (*env)->SetIntArrayRegion(env, output, 0, count * 6, packed);
    }
    free(packed);
    return output;
}

JNIEXPORT jintArray JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceProgress(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) thiz;
    trace_session_t *session = trace_session_from_handle(handle);
    jint values[3] = {0, 0, TRACE_STATUS_SOCKET_ERROR};
    if (session != NULL) {
        pthread_mutex_lock(&session->lock);
        values[0] = session->current_hop;
        values[1] = session->completed_hops;
        values[2] = session->status;
        pthread_mutex_unlock(&session->lock);
    }
    jintArray output = (*env)->NewIntArray(env, 3);
    if (output != NULL) {
        (*env)->SetIntArrayRegion(env, output, 0, 3, values);
    }
    return output;
}

JNIEXPORT jint JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceStatus(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) env;
    (void) thiz;
    trace_session_t *session = trace_session_from_handle(handle);
    if (session == NULL) return TRACE_STATUS_SOCKET_ERROR;
    pthread_mutex_lock(&session->lock);
    int status = session->status;
    pthread_mutex_unlock(&session->lock);
    return status;
}

JNIEXPORT jboolean JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceIsDone(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) env;
    (void) thiz;
    trace_session_t *session = trace_session_from_handle(handle);
    if (session == NULL) return JNI_TRUE;
    pthread_mutex_lock(&session->lock);
    int done = session->done;
    pthread_mutex_unlock(&session->lock);
    return done ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceCancel(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) env;
    (void) thiz;
    trace_session_t *session = trace_session_from_handle(handle);
    if (session == NULL) return;
    pthread_mutex_lock(&session->lock);
    __atomic_store_n(&session->cancel_requested, 1, __ATOMIC_RELAXED);
    pthread_cond_broadcast(&session->cond);
    pthread_mutex_unlock(&session->lock);
}

JNIEXPORT void JNICALL
Java_com_swp81x_nrsuite_core_lanscan_NativeLanRouteScanner_nativeTraceDestroy(
        JNIEnv *env, jobject thiz, jlong handle) {
    (void) env;
    (void) thiz;
    trace_session_t *session = trace_session_from_handle(handle);
    if (session == NULL) return;
    pthread_mutex_lock(&session->lock);
    __atomic_store_n(&session->cancel_requested, 1, __ATOMIC_RELAXED);
    pthread_cond_broadcast(&session->cond);
    int started = session->started;
    pthread_mutex_unlock(&session->lock);
    if (started) {
        pthread_join(session->thread, NULL);
    }
    pthread_cond_destroy(&session->cond);
    pthread_mutex_destroy(&session->lock);
    free(session);
}
