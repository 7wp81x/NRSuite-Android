/*
 * NRSuite WPA2-PSK candidate verification hot loop.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This is an original implementation of the standard WPA2-PSK primitives
 * described by IEEE 802.11i, RFC 2104, and RFC 2898. No third-party source
 * from an unverified license is incorporated here.
 */

#include <jni.h>
#include <stddef.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#if defined(__aarch64__)
#include <arm_neon.h>
#include <pthread.h>
#include <sys/auxv.h>
#ifndef HWCAP_SHA1
#define HWCAP_SHA1 (1UL << 5)
#endif
#ifndef HWCAP_ASIMD
#define HWCAP_ASIMD (1UL << 1)
#endif
#endif

#define WPA_MIC_OFFSET 81
#define WPA_MIC_LEN 16
#define WPA_NONCE_LEN 32
#define WPA_MAC_LEN 6
#define WPA_PMK_LEN 32
#define WPA_PTK_LEN 64
#define WPA_SSID_MAX 32
#define WPA_EAPOL_MIN 97
#define WPA_EAPOL_MAX 2048
#define WPA_PASSWORD_MIN 8
#define WPA_PASSWORD_MAX 63
#define WPA_BATCH_MAX 1024

typedef struct {
    uint32_t h[5];
    uint64_t total_len;
    uint8_t buffer[64];
    size_t used;
} sha1_ctx;

static uint32_t rotl32(uint32_t value, unsigned int bits) {
    return (value << bits) | (value >> (32u - bits));
}

static uint32_t load_be32(const uint8_t *p) {
    return ((uint32_t)p[0] << 24) |
           ((uint32_t)p[1] << 16) |
           ((uint32_t)p[2] << 8) |
           (uint32_t)p[3];
}

static void store_be32(uint8_t *p, uint32_t value) {
    p[0] = (uint8_t)(value >> 24);
    p[1] = (uint8_t)(value >> 16);
    p[2] = (uint8_t)(value >> 8);
    p[3] = (uint8_t)value;
}

static void store_be64(uint8_t *p, uint64_t value) {
    store_be32(p, (uint32_t)(value >> 32));
    store_be32(p + 4, (uint32_t)value);
}

static void sha1_compress_scalar(uint32_t state[5], const uint8_t block[64]) {
    uint32_t w[80];
    uint32_t a = state[0];
    uint32_t b = state[1];
    uint32_t c = state[2];
    uint32_t d = state[3];
    uint32_t e = state[4];

    for (int i = 0; i < 16; i++) {
        w[i] = load_be32(block + i * 4);
    }
    for (int i = 16; i < 80; i++) {
        w[i] = rotl32(w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16], 1);
    }

    for (int i = 0; i < 80; i++) {
        uint32_t f;
        uint32_t k;
        if (i < 20) {
            f = (b & c) | (~b & d);
            k = 0x5a827999u;
        } else if (i < 40) {
            f = b ^ c ^ d;
            k = 0x6ed9eba1u;
        } else if (i < 60) {
            f = (b & c) | (b & d) | (c & d);
            k = 0x8f1bbcdcu;
        } else {
            f = b ^ c ^ d;
            k = 0xca62c1d6u;
        }
        uint32_t next = rotl32(a, 5) + f + e + k + w[i];
        e = d;
        d = c;
        c = rotl32(b, 30);
        b = a;
        a = next;
    }

    state[0] += a;
    state[1] += b;
    state[2] += c;
    state[3] += d;
    state[4] += e;
}

#if defined(__aarch64__)

static pthread_once_t g_sha1_hw_once = PTHREAD_ONCE_INIT;
static int g_sha1_hw_available = 0;

static void detect_sha1_hw(void) {
    unsigned long caps = getauxval(AT_HWCAP);
    g_sha1_hw_available = ((caps & HWCAP_ASIMD) && (caps & HWCAP_SHA1)) ? 1 : 0;
}

static int sha1_hw_available(void) {
    pthread_once(&g_sha1_hw_once, detect_sha1_hw);
    return g_sha1_hw_available;
}

__attribute__((target("sha2")))
static void sha1_compress_hw(uint32_t state[5], const uint8_t block[64]) {
    uint32x4_t abcd = vld1q_u32(state);
    uint32x4_t abcd_saved = abcd;
    uint32_t e0 = state[4];
    uint32_t e0_saved = e0;
    uint32_t e1;

    uint32x4_t msg0 = vreinterpretq_u32_u8(
        vrev32q_u8(vreinterpretq_u8_u32(vld1q_u32((const uint32_t *)(block)))));
    uint32x4_t msg1 = vreinterpretq_u32_u8(
        vrev32q_u8(vreinterpretq_u8_u32(vld1q_u32((const uint32_t *)(block + 16)))));
    uint32x4_t msg2 = vreinterpretq_u32_u8(
        vrev32q_u8(vreinterpretq_u8_u32(vld1q_u32((const uint32_t *)(block + 32)))));
    uint32x4_t msg3 = vreinterpretq_u32_u8(
        vrev32q_u8(vreinterpretq_u8_u32(vld1q_u32((const uint32_t *)(block + 48)))));

    uint32x4_t tmp0 = vaddq_u32(msg0, vdupq_n_u32(0x5a827999u));
    uint32x4_t tmp1 = vaddq_u32(msg1, vdupq_n_u32(0x5a827999u));

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1cq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg2, vdupq_n_u32(0x5a827999u));
    msg0 = vsha1su0q_u32(msg0, msg1, msg2);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1cq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg3, vdupq_n_u32(0x5a827999u));
    msg0 = vsha1su1q_u32(msg0, msg3);
    msg1 = vsha1su0q_u32(msg1, msg2, msg3);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1cq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg0, vdupq_n_u32(0x5a827999u));
    msg1 = vsha1su1q_u32(msg1, msg0);
    msg2 = vsha1su0q_u32(msg2, msg3, msg0);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1cq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg1, vdupq_n_u32(0x6ed9eba1u));
    msg2 = vsha1su1q_u32(msg2, msg1);
    msg3 = vsha1su0q_u32(msg3, msg0, msg1);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1cq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg2, vdupq_n_u32(0x6ed9eba1u));
    msg3 = vsha1su1q_u32(msg3, msg2);
    msg0 = vsha1su0q_u32(msg0, msg1, msg2);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg3, vdupq_n_u32(0x6ed9eba1u));
    msg0 = vsha1su1q_u32(msg0, msg3);
    msg1 = vsha1su0q_u32(msg1, msg2, msg3);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg0, vdupq_n_u32(0x6ed9eba1u));
    msg1 = vsha1su1q_u32(msg1, msg0);
    msg2 = vsha1su0q_u32(msg2, msg3, msg0);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg1, vdupq_n_u32(0x6ed9eba1u));
    msg2 = vsha1su1q_u32(msg2, msg1);
    msg3 = vsha1su0q_u32(msg3, msg0, msg1);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg2, vdupq_n_u32(0x8f1bbcdcu));
    msg3 = vsha1su1q_u32(msg3, msg2);
    msg0 = vsha1su0q_u32(msg0, msg1, msg2);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg3, vdupq_n_u32(0x8f1bbcdcu));
    msg0 = vsha1su1q_u32(msg0, msg3);
    msg1 = vsha1su0q_u32(msg1, msg2, msg3);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1mq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg0, vdupq_n_u32(0x8f1bbcdcu));
    msg1 = vsha1su1q_u32(msg1, msg0);
    msg2 = vsha1su0q_u32(msg2, msg3, msg0);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1mq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg1, vdupq_n_u32(0x8f1bbcdcu));
    msg2 = vsha1su1q_u32(msg2, msg1);
    msg3 = vsha1su0q_u32(msg3, msg0, msg1);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1mq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg2, vdupq_n_u32(0x8f1bbcdcu));
    msg3 = vsha1su1q_u32(msg3, msg2);
    msg0 = vsha1su0q_u32(msg0, msg1, msg2);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1mq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg3, vdupq_n_u32(0xca62c1d6u));
    msg0 = vsha1su1q_u32(msg0, msg3);
    msg1 = vsha1su0q_u32(msg1, msg2, msg3);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1mq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg0, vdupq_n_u32(0xca62c1d6u));
    msg1 = vsha1su1q_u32(msg1, msg0);
    msg2 = vsha1su0q_u32(msg2, msg3, msg0);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg1, vdupq_n_u32(0xca62c1d6u));
    msg2 = vsha1su1q_u32(msg2, msg1);
    msg3 = vsha1su0q_u32(msg3, msg0, msg1);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e0, tmp0);
    tmp0 = vaddq_u32(msg2, vdupq_n_u32(0xca62c1d6u));
    msg3 = vsha1su1q_u32(msg3, msg2);
    msg0 = vsha1su0q_u32(msg0, msg1, msg2);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e1, tmp1);
    tmp1 = vaddq_u32(msg3, vdupq_n_u32(0xca62c1d6u));
    msg0 = vsha1su1q_u32(msg0, msg3);

    e1 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e0, tmp0);

    e0 = vsha1h_u32(vgetq_lane_u32(abcd, 0));
    abcd = vsha1pq_u32(abcd, e1, tmp1);

    e0 += e0_saved;
    abcd = vaddq_u32(abcd_saved, abcd);

    vst1q_u32(state, abcd);
    state[4] = e0;
}

#endif

static void sha1_compress(uint32_t state[5], const uint8_t block[64]) {
#if defined(__aarch64__)
    if (sha1_hw_available()) {
        sha1_compress_hw(state, block);
        return;
    }
#endif
    sha1_compress_scalar(state, block);
}

static void sha1_init(sha1_ctx *ctx) {
    ctx->h[0] = 0x67452301u;
    ctx->h[1] = 0xefcdab89u;
    ctx->h[2] = 0x98badcfeu;
    ctx->h[3] = 0x10325476u;
    ctx->h[4] = 0xc3d2e1f0u;
    ctx->total_len = 0;
    ctx->used = 0;
    memset(ctx->buffer, 0, sizeof(ctx->buffer));
}

static void sha1_update(sha1_ctx *ctx, const uint8_t *data, size_t len) {
    if (len == 0) {
        return;
    }
    ctx->total_len += (uint64_t)len;
    while (len > 0) {
        size_t room = sizeof(ctx->buffer) - ctx->used;
        size_t take = len < room ? len : room;
        memcpy(ctx->buffer + ctx->used, data, take);
        ctx->used += take;
        data += take;
        len -= take;
        if (ctx->used == sizeof(ctx->buffer)) {
            sha1_compress(ctx->h, ctx->buffer);
            ctx->used = 0;
        }
    }
}

static void sha1_final(sha1_ctx *ctx, uint8_t out[20]) {
    uint64_t bit_len = ctx->total_len * 8u;
    ctx->buffer[ctx->used++] = 0x80;
    if (ctx->used > 56) {
        memset(ctx->buffer + ctx->used, 0, sizeof(ctx->buffer) - ctx->used);
        sha1_compress(ctx->h, ctx->buffer);
        ctx->used = 0;
    }
    memset(ctx->buffer + ctx->used, 0, 56 - ctx->used);
    store_be64(ctx->buffer + 56, bit_len);
    sha1_compress(ctx->h, ctx->buffer);
    for (int i = 0; i < 5; i++) {
        store_be32(out + i * 4, ctx->h[i]);
    }
}

typedef struct {
    sha1_ctx inner;
    sha1_ctx outer;
} hmac_sha1_key;

static void hmac_sha1_init(hmac_sha1_key *key_ctx,
                           const uint8_t *key, size_t key_len) {
    uint8_t block[64];
    memset(block, 0, sizeof(block));
    if (key_len > sizeof(block)) {
        sha1_ctx hash;
        sha1_init(&hash);
        sha1_update(&hash, key, key_len);
        sha1_final(&hash, block);
    } else {
        memcpy(block, key, key_len);
    }

    for (size_t i = 0; i < sizeof(block); i++) {
        block[i] ^= 0x36u;
    }
    sha1_init(&key_ctx->inner);
    sha1_update(&key_ctx->inner, block, sizeof(block));

    for (size_t i = 0; i < sizeof(block); i++) {
        block[i] ^= 0x36u ^ 0x5cu;
    }
    sha1_init(&key_ctx->outer);
    sha1_update(&key_ctx->outer, block, sizeof(block));

    memset(block, 0, sizeof(block));
}

static void hmac_sha1_digest(const hmac_sha1_key *key_ctx,
                             const uint8_t *data, size_t len,
                             uint8_t out[20]) {
    sha1_ctx inner = key_ctx->inner;
    sha1_ctx outer = key_ctx->outer;
    uint8_t inner_digest[20];
    sha1_update(&inner, data, len);
    sha1_final(&inner, inner_digest);
    sha1_update(&outer, inner_digest, sizeof(inner_digest));
    sha1_final(&outer, out);
    memset(inner_digest, 0, sizeof(inner_digest));
}

static void hmac_sha1(const uint8_t *key, size_t key_len,
                      const uint8_t *data, size_t data_len,
                      uint8_t out[20]) {
    hmac_sha1_key key_ctx;
    hmac_sha1_init(&key_ctx, key, key_len);
    hmac_sha1_digest(&key_ctx, data, data_len, out);
    memset(&key_ctx, 0, sizeof(key_ctx));
}

static void pbkdf2_sha1(const uint8_t *password, size_t password_len,
                        const uint8_t *ssid, size_t ssid_len,
                        uint8_t pmk[WPA_PMK_LEN]) {
    hmac_sha1_key key_ctx;
    uint8_t block_input[WPA_SSID_MAX + 4];
    uint8_t u[20];
    uint8_t t[20];

    hmac_sha1_init(&key_ctx, password, password_len);
    memcpy(block_input, ssid, ssid_len);
    for (uint32_t block = 1; block <= 2; block++) {
        block_input[ssid_len] = (uint8_t)(block >> 24);
        block_input[ssid_len + 1] = (uint8_t)(block >> 16);
        block_input[ssid_len + 2] = (uint8_t)(block >> 8);
        block_input[ssid_len + 3] = (uint8_t)block;
        hmac_sha1_digest(&key_ctx, block_input, ssid_len + 4, u);
        memcpy(t, u, sizeof(t));
        for (int iteration = 1; iteration < 4096; iteration++) {
            hmac_sha1_digest(&key_ctx, u, sizeof(u), u);
            for (size_t i = 0; i < sizeof(t); i++) {
                t[i] ^= u[i];
            }
        }
        size_t offset = (size_t)(block - 1) * 20;
        size_t take = offset + 20 <= WPA_PMK_LEN ? 20 : WPA_PMK_LEN - offset;
        memcpy(pmk + offset, t, take);
    }

    memset(block_input, 0, sizeof(block_input));
    memset(u, 0, sizeof(u));
    memset(t, 0, sizeof(t));
    memset(&key_ctx, 0, sizeof(key_ctx));
}

static void build_pke(uint8_t pke[100],
                      const uint8_t bssid[6], const uint8_t station[6],
                      const uint8_t a_nonce[32], const uint8_t s_nonce[32]) {
    static const uint8_t label[] = "Pairwise key expansion";
    const uint8_t *mac_low = memcmp(bssid, station, 6) <= 0 ? bssid : station;
    const uint8_t *mac_high = mac_low == bssid ? station : bssid;
    const uint8_t *nonce_low = memcmp(a_nonce, s_nonce, 32) <= 0 ? a_nonce : s_nonce;
    const uint8_t *nonce_high = nonce_low == a_nonce ? s_nonce : a_nonce;

    memcpy(pke, label, 22);
    pke[22] = 0;
    memcpy(pke + 23, mac_low, 6);
    memcpy(pke + 29, mac_high, 6);
    memcpy(pke + 35, nonce_low, 32);
    memcpy(pke + 67, nonce_high, 32);
}

static void derive_ptk(const uint8_t pmk[WPA_PMK_LEN],
                       const uint8_t pke[100],
                       uint8_t ptk[WPA_PTK_LEN]) {
    hmac_sha1_key key_ctx;
    uint8_t message[100];
    uint8_t block[20];

    memcpy(message, pke, 99);
    hmac_sha1_init(&key_ctx, pmk, WPA_PMK_LEN);
    for (uint8_t i = 0; i < 4; i++) {
        message[99] = i;
        hmac_sha1_digest(&key_ctx, message, sizeof(message), block);
        size_t offset = (size_t)i * 20;
        size_t take = offset + 20 <= WPA_PTK_LEN ? 20 : WPA_PTK_LEN - offset;
        memcpy(ptk + offset, block, take);
    }
    memset(message, 0, sizeof(message));
    memset(block, 0, sizeof(block));
    memset(&key_ctx, 0, sizeof(key_ctx));
}

static int constant_time_equal_16(const uint8_t *a, const uint8_t *b) {
    uint8_t diff = 0;
    for (size_t i = 0; i < 16; i++) {
        diff |= (uint8_t)(a[i] ^ b[i]);
    }
    return diff == 0;
}

static int verify_mic_kv2(const uint8_t ptk[WPA_PTK_LEN],
                          const uint8_t *eapol_zeroed, size_t eapol_len,
                          const uint8_t captured_mic[WPA_MIC_LEN]) {
    uint8_t computed[20];
    hmac_sha1(ptk, 16, eapol_zeroed, eapol_len, computed);
    int result = constant_time_equal_16(computed, captured_mic);
    memset(computed, 0, sizeof(computed));
    return result;
}

static int copy_byte_array(JNIEnv *env, jbyteArray array,
                           uint8_t *out, size_t expected_len) {
    if (array == NULL || expected_len > (size_t)INT32_MAX) {
        return 0;
    }
    if ((size_t)(*env)->GetArrayLength(env, array) != expected_len) {
        return 0;
    }
    (*env)->GetByteArrayRegion(env, array, 0, (jsize)expected_len, (jbyte *)out);
    return !(*env)->ExceptionCheck(env);
}

static int native_self_test(void) {
    static const uint8_t expected_pmk[WPA_PMK_LEN] = {
        0xf4, 0x2c, 0x6f, 0xc5, 0x2d, 0xf0, 0xeb, 0xef,
        0x9e, 0xbb, 0x4b, 0x90, 0xb3, 0x8a, 0x5f, 0x90,
        0x2e, 0x83, 0xfe, 0x1b, 0x13, 0x5a, 0x70, 0xe2,
        0x3a, 0xed, 0x76, 0x2e, 0x97, 0x10, 0xa1, 0x2e,
    };
    uint8_t pmk[WPA_PMK_LEN];
    pbkdf2_sha1((const uint8_t *)"password", 8,
                (const uint8_t *)"IEEE", 4, pmk);
    int ok = constant_time_equal_16(pmk, expected_pmk) &&
             constant_time_equal_16(pmk + 16, expected_pmk + 16);
    memset(pmk, 0, sizeof(pmk));

#if defined(__aarch64__)
    if (ok && sha1_hw_available()) {
        uint8_t block[64];
        uint32_t scalar_state[5] = {
            0x67452301u, 0xefcdab89u, 0x98badcfeu, 0x10325476u, 0xc3d2e1f0u,
        };
        uint32_t hw_state[5];
        memcpy(hw_state, scalar_state, sizeof(scalar_state));
        for (size_t i = 0; i < sizeof(block); i++) {
            block[i] = (uint8_t)(i * 7u + 3u);
        }
        sha1_compress_scalar(scalar_state, block);
        sha1_compress_hw(hw_state, block);
        ok = memcmp(scalar_state, hw_state, sizeof(scalar_state)) == 0;
        memset(block, 0, sizeof(block));
    }
#endif
    return ok;
}

JNIEXPORT jboolean JNICALL
Java_com_swp81x_nrsuite_core_wpa_NativeWpaCracker_selfTestNative(
        JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return native_self_test() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_swp81x_nrsuite_core_wpa_NativeWpaCracker_verifyBatchNative(
        JNIEnv *env, jobject thiz,
        jbyteArray j_ssid,
        jbyteArray j_bssid,
        jbyteArray j_station,
        jbyteArray j_a_nonce,
        jbyteArray j_s_nonce,
        jbyteArray j_eapol,
        jbyteArray j_mic,
        jint j_key_version,
        jbyteArray j_candidates,
        jintArray j_offsets) {
    (void)thiz;
    if (j_key_version != 2 || j_ssid == NULL || j_bssid == NULL ||
        j_station == NULL || j_a_nonce == NULL || j_s_nonce == NULL ||
        j_eapol == NULL || j_mic == NULL || j_candidates == NULL ||
        j_offsets == NULL) {
        return -2;
    }

    jsize ssid_len = (*env)->GetArrayLength(env, j_ssid);
    if (ssid_len < 1 || ssid_len > WPA_SSID_MAX) {
        return -2;
    }
    jsize eapol_len = (*env)->GetArrayLength(env, j_eapol);
    if (eapol_len < WPA_EAPOL_MIN || eapol_len > WPA_EAPOL_MAX) {
        return -2;
    }
    jsize offset_count = (*env)->GetArrayLength(env, j_offsets);
    jsize candidate_data_len = (*env)->GetArrayLength(env, j_candidates);
    if (offset_count < 2 || offset_count > WPA_BATCH_MAX + 1 ||
        candidate_data_len < WPA_PASSWORD_MIN) {
        return -2;
    }

    uint8_t ssid[WPA_SSID_MAX];
    uint8_t bssid[WPA_MAC_LEN];
    uint8_t station[WPA_MAC_LEN];
    uint8_t a_nonce[WPA_NONCE_LEN];
    uint8_t s_nonce[WPA_NONCE_LEN];
    uint8_t mic[WPA_MIC_LEN];
    uint8_t eapol[WPA_EAPOL_MAX];
    if (!copy_byte_array(env, j_ssid, ssid, (size_t)ssid_len) ||
        !copy_byte_array(env, j_bssid, bssid, WPA_MAC_LEN) ||
        !copy_byte_array(env, j_station, station, WPA_MAC_LEN) ||
        !copy_byte_array(env, j_a_nonce, a_nonce, WPA_NONCE_LEN) ||
        !copy_byte_array(env, j_s_nonce, s_nonce, WPA_NONCE_LEN) ||
        !copy_byte_array(env, j_eapol, eapol, (size_t)eapol_len) ||
        !copy_byte_array(env, j_mic, mic, WPA_MIC_LEN)) {
        return -2;
    }

    jint *offsets = (jint *)malloc((size_t)offset_count * sizeof(jint));
    uint8_t *candidate_data = (uint8_t *)malloc((size_t)candidate_data_len);
    if (offsets == NULL || candidate_data == NULL) {
        free(offsets);
        free(candidate_data);
        return -2;
    }
    (*env)->GetIntArrayRegion(env, j_offsets, 0, offset_count, offsets);
    (*env)->GetByteArrayRegion(env, j_candidates, 0, candidate_data_len,
                               (jbyte *)candidate_data);
    if ((*env)->ExceptionCheck(env)) {
        free(offsets);
        free(candidate_data);
        return -2;
    }

    if (offsets[0] != 0 || offsets[offset_count - 1] != candidate_data_len) {
        free(offsets);
        free(candidate_data);
        return -2;
    }
    for (jsize i = 0; i < offset_count - 1; i++) {
        jint len = offsets[i + 1] - offsets[i];
        if (len < WPA_PASSWORD_MIN || len > WPA_PASSWORD_MAX) {
            free(offsets);
            free(candidate_data);
            return -2;
        }
    }

    uint8_t pke[100];
    build_pke(pke, bssid, station, a_nonce, s_nonce);
    for (jsize i = WPA_MIC_OFFSET; i < WPA_MIC_OFFSET + WPA_MIC_LEN; i++) {
        eapol[i] = 0;
    }

    int result = -1;
    uint8_t pmk[WPA_PMK_LEN];
    uint8_t ptk[WPA_PTK_LEN];
    for (jsize i = 0; i < offset_count - 1; i++) {
        size_t begin = (size_t)offsets[i];
        size_t end = (size_t)offsets[i + 1];
        pbkdf2_sha1(candidate_data + begin, end - begin,
                    ssid, (size_t)ssid_len, pmk);
        derive_ptk(pmk, pke, ptk);
        if (verify_mic_kv2(ptk, eapol, (size_t)eapol_len, mic)) {
            result = i;
            break;
        }
    }

    memset(pmk, 0, sizeof(pmk));
    memset(ptk, 0, sizeof(ptk));
    memset(eapol, 0, sizeof(eapol));
    memset(candidate_data, 0, (size_t)candidate_data_len);
    free(candidate_data);
    free(offsets);
    return result;
}
