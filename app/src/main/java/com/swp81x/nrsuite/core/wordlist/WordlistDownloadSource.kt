package com.swp81x.nrsuite.core.wordlist

enum class WordlistSourceCategory(val label: String) {
    WPA_TARGETED("WPA-targeted"),
    GENERAL("General password"),
}

data class WordlistDownloadSource(
    val id: String,
    val displayName: String,
    val category: WordlistSourceCategory,
    val description: String,
    val sourceName: String,
    val sourceHomepage: String,
    val sourceVersion: String,
    val licenseName: String,
    val licenseUrl: String,
    val downloadUrl: String,
    val fileName: String,
    val expectedSizeBytes: Long,
    val expectedSha256: String,
)

/**
 * Curated, pinned wordlist downloads. Never use mutable branch URLs here:
 * expected sizes and checksums must remain stable for validation.
 */
object CuratedWordlistSources {
    const val SECLISTS_VERSION = "71e15663e90f800cfe7b48dd321387537316fb6a"
    const val MAX_SOURCE_BYTES = 10L * 1024L * 1024L
    private const val SECLISTS_HOME = "https://github.com/danielmiessler/SecLists"
    private const val SECLISTS_LICENSE =
        "https://github.com/danielmiessler/SecLists/blob/$SECLISTS_VERSION/LICENSE"
    private const val SECLISTS_PASSWORDS =
        "https://raw.githubusercontent.com/danielmiessler/SecLists/$SECLISTS_VERSION/Passwords"

    val all: List<WordlistDownloadSource> = listOf(
        WordlistDownloadSource(
            id = "seclists-wpa-top62",
            displayName = "WPA Top 62",
            category = WordlistSourceCategory.WPA_TARGETED,
            description = "Fast WPA-targeted first pass.",
            sourceName = "SecLists by Daniel Miessler and contributors",
            sourceHomepage = SECLISTS_HOME,
            sourceVersion = SECLISTS_VERSION,
            licenseName = "MIT",
            licenseUrl = SECLISTS_LICENSE,
            downloadUrl = "$SECLISTS_PASSWORDS/WiFi-WPA/probable-v2-wpa-top62.txt",
            fileName = "probable-v2-wpa-top62.txt",
            expectedSizeBytes = 573L,
            expectedSha256 = "c5088caa6798a77ca6d37f407a89da7fa843bdc8a54f6c585ce853b3deba6baf",
        ),
        WordlistDownloadSource(
            id = "seclists-wpa-top447",
            displayName = "WPA Top 447",
            category = WordlistSourceCategory.WPA_TARGETED,
            description = "Small WPA-focused candidate list.",
            sourceName = "SecLists by Daniel Miessler and contributors",
            sourceHomepage = SECLISTS_HOME,
            sourceVersion = SECLISTS_VERSION,
            licenseName = "MIT",
            licenseUrl = SECLISTS_LICENSE,
            downloadUrl = "$SECLISTS_PASSWORDS/WiFi-WPA/probable-v2-wpa-top447.txt",
            fileName = "probable-v2-wpa-top447.txt",
            expectedSizeBytes = 4_148L,
            expectedSha256 = "1be4e215c15d200c04e080c3dd2a7a8c893c5bfe5d400049d669619eac765f2d",
        ),
        WordlistDownloadSource(
            id = "seclists-wpa-top4800",
            displayName = "WPA Top 4,800",
            category = WordlistSourceCategory.WPA_TARGETED,
            description = "Larger WPA-focused candidate list.",
            sourceName = "SecLists by Daniel Miessler and contributors",
            sourceHomepage = SECLISTS_HOME,
            sourceVersion = SECLISTS_VERSION,
            licenseName = "MIT",
            licenseUrl = SECLISTS_LICENSE,
            downloadUrl = "$SECLISTS_PASSWORDS/WiFi-WPA/probable-v2-wpa-top4800.txt",
            fileName = "probable-v2-wpa-top4800.txt",
            expectedSizeBytes = 45_276L,
            expectedSha256 = "5dc33214cad9a11eb926de00f5ded20b1a5fc12ba3332319e054713265a35c51",
        ),
        WordlistDownloadSource(
            id = "seclists-10k",
            displayName = "10k Most Common",
            category = WordlistSourceCategory.GENERAL,
            description = "Fast general-password first pass.",
            sourceName = "SecLists by Daniel Miessler and contributors",
            sourceHomepage = SECLISTS_HOME,
            sourceVersion = SECLISTS_VERSION,
            licenseName = "MIT",
            licenseUrl = SECLISTS_LICENSE,
            downloadUrl = "$SECLISTS_PASSWORDS/Common-Credentials/10k-most-common.txt",
            fileName = "10k-most-common.txt",
            expectedSizeBytes = 73_026L,
            expectedSha256 = "68782d6a4a19a4768d5f15dd66bd534e7a33055cc755411e33f16d18c50fdcce",
        ),
        WordlistDownloadSource(
            id = "seclists-ncsc-100k",
            displayName = "NCSC 100k",
            category = WordlistSourceCategory.GENERAL,
            description = "Common-password list from NCSC data.",
            sourceName = "SecLists by Daniel Miessler and contributors",
            sourceHomepage = SECLISTS_HOME,
            sourceVersion = SECLISTS_VERSION,
            licenseName = "MIT",
            licenseUrl = SECLISTS_LICENSE,
            downloadUrl = "$SECLISTS_PASSWORDS/Common-Credentials/100k-most-used-passwords-NCSC.txt",
            fileName = "100k-most-used-passwords-NCSC.txt",
            expectedSizeBytes = 835_538L,
            expectedSha256 = "c2e5696882c603b76bb67a47ee970897e5a76fc4c3f5547abe3d0ca340c576e0",
        ),
        WordlistDownloadSource(
            id = "seclists-pwdb-1m",
            displayName = "Pwdb Top 1M",
            category = WordlistSourceCategory.GENERAL,
            description = "One-million-entry general password list.",
            sourceName = "SecLists by Daniel Miessler and contributors",
            sourceHomepage = SECLISTS_HOME,
            sourceVersion = SECLISTS_VERSION,
            licenseName = "MIT",
            licenseUrl = SECLISTS_LICENSE,
            downloadUrl = "$SECLISTS_PASSWORDS/Common-Credentials/Pwdb_top-1000000.txt",
            fileName = "Pwdb_top-1000000.txt",
            expectedSizeBytes = 8_755_171L,
            expectedSha256 = "e9a88f67aafe65496682dc374559ee714e978bee50314767494c3e37a18c9fc8",
        ),
        WordlistDownloadSource(
            id = "seclists-xato-1m",
            displayName = "Xato Top 1M",
            category = WordlistSourceCategory.GENERAL,
            description = "Alternate one-million-entry general password list.",
            sourceName = "SecLists by Daniel Miessler and contributors",
            sourceHomepage = SECLISTS_HOME,
            sourceVersion = SECLISTS_VERSION,
            licenseName = "MIT",
            licenseUrl = SECLISTS_LICENSE,
            downloadUrl = "$SECLISTS_PASSWORDS/Common-Credentials/xato-net-10-million-passwords-1000000.txt",
            fileName = "xato-net-10-million-passwords-1000000.txt",
            expectedSizeBytes = 8_557_632L,
            expectedSha256 = "424a3e03a17df0a2bc2b3ca749d81b04e79d59cb7aeec8876a5a3f308d0caf51",
        ),
    )

    fun byId(id: String): WordlistDownloadSource? = all.firstOrNull { it.id == id }
}
