/*
 * Host-side known-answer tests for the native WPA hot loop.
 *
 * Build from android-app/:
 *   cc -O3 -Iapp/src/main/cpp -I"$JAVA_HOME/include" \
 *      -I"$JAVA_HOME/include/linux" app/src/main/cpp/tests/wpa_cracker_test.c \
 *      -o /tmp/wpa_cracker_test && /tmp/wpa_cracker_test
 */

#include <stdint.h>
#include <stdio.h>
#include <string.h>

#include "../wpa_cracker.c"

static int equal_hex(const uint8_t *actual, const char *expected, size_t length) {
    static const char digits[] = "0123456789abcdef";
    char encoded[129];
    if (length > 64) return 0;
    for (size_t i = 0; i < length; i++) {
        encoded[i * 2] = digits[actual[i] >> 4];
        encoded[i * 2 + 1] = digits[actual[i] & 0x0f];
    }
    encoded[length * 2] = '\0';
    if (strcmp(encoded, expected) != 0) {
        fprintf(stderr, "expected %s\nactual   %s\n", expected, encoded);
        return 0;
    }
    return 1;
}

int main(void) {
    uint8_t pmk[WPA_PMK_LEN];
    pbkdf2_sha1((const uint8_t *)"password", 8,
                (const uint8_t *)"IEEE", 4, pmk);
    if (!equal_hex(
            pmk,
            "f42c6fc52df0ebef9ebb4b90b38a5f902e83fe1b135a70e23aed762e9710a12e",
            sizeof(pmk))) {
        return 1;
    }

    const uint8_t bssid[6] = {0xaa, 0xbb, 0xcc, 0xdd, 0xee, 0xff};
    const uint8_t station[6] = {0x11, 0x22, 0x33, 0x44, 0x55, 0x66};
    uint8_t a_nonce[WPA_NONCE_LEN];
    uint8_t s_nonce[WPA_NONCE_LEN];
    uint8_t eapol[100];
    uint8_t pke[100];
    uint8_t ptk[WPA_PTK_LEN];
    uint8_t mic[20];
    for (size_t i = 0; i < sizeof(a_nonce); i++) a_nonce[i] = (uint8_t)(i + 1);
    for (size_t i = 0; i < sizeof(s_nonce); i++) s_nonce[i] = (uint8_t)(i + 33);
    memset(eapol, 0, sizeof(eapol));

    pbkdf2_sha1((const uint8_t *)"correct-horse", 13,
                (const uint8_t *)"TestNetwork", 11, pmk);
    if (!equal_hex(
            pmk,
            "5c0c679d92b2b50063de3bfea470b2c9504f73ab03d5c0dd800282641b06056c",
            sizeof(pmk))) {
        return 1;
    }
    build_pke(pke, bssid, station, a_nonce, s_nonce);
    derive_ptk(pmk, pke, ptk);
    if (!equal_hex(
            ptk,
            "434ee43f8f22d952a80917363f45c6045e33c91d60168e43294ec1041341cccc"
            "322edb62af8f7af99d1c19a96fd782edbcf3aa4213b098cd39336a6a0a1cc60b",
            sizeof(ptk))) {
        return 1;
    }
    hmac_sha1(ptk, 16, eapol, sizeof(eapol), mic);
    uint8_t eapol_zeroed[100];
    memcpy(eapol_zeroed, eapol, sizeof(eapol_zeroed));
    memset(eapol_zeroed + WPA_MIC_OFFSET, 0, WPA_MIC_LEN);
    if (!verify_mic_kv2(ptk, eapol_zeroed, sizeof(eapol_zeroed), mic)) {
        fprintf(stderr, "MIC verification failed\n");
        return 1;
    }
    if (!native_self_test()) {
        fprintf(stderr, "native self-test failed\n");
        return 1;
    }

    puts("native_wpa_known_answer_tests=PASS");
    return 0;
}
