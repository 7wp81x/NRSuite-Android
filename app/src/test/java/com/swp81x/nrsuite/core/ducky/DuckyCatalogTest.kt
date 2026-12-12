package com.swp81x.nrsuite.core.ducky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuckyCatalogTest {
    @Test
    fun parsesValidCatalogAndBuildsPinnedPayloadUrl() {
        val catalog = parseDuckyCatalog(validCatalogJson())
        assertEquals("nrsuite-ducky", catalog.catalogId)
        assertEquals(1, catalog.platforms.size)
        assertEquals(1, catalog.categories.size)
        assertEquals(1, catalog.payloads.size)
        assertEquals(
            "https://raw.githubusercontent.com/NRSuite/Ducky-payloads/" +
                "a1b2c3/payloads/windows/system/open-notepad.txt",
            catalog.payloadDownloadUrl(catalog.payloads.single()),
        )
    }

    @Test
    fun rejectsUnknownCategoryReference() {
        val json = validCatalogJson().replace(
            "\"categoryId\": \"windows.system\"",
            "\"categoryId\": \"windows.missing\"",
        )
        assertTrue(runCatching { parseDuckyCatalog(json) }.isFailure)
    }

    @Test
    fun rejectsUnsafePayloadPath() {
        val json = validCatalogJson().replace(
            "payloads/windows/system/open-notepad.txt",
            "../outside.txt",
        )
        assertTrue(runCatching { parseDuckyCatalog(json) }.isFailure)
    }

    @Test
    fun bundledCatalogParses() {
        val file = java.io.File("src/main/assets/ducky-catalog/metadata.json")
        assertTrue("Bundled catalog is missing", file.isFile)
        val catalog = parseDuckyCatalog(file.readText())
        assertTrue(catalog.payloads.isNotEmpty())
        assertTrue(catalog.platforms.isNotEmpty())
        assertTrue(catalog.categories.isNotEmpty())
    }

    @Test
    fun rejectsUnsupportedLicenseAndBadHash() {
        assertTrue(
            runCatching {
                parseDuckyCatalog(validCatalogJson().replace("GPL-3.0-or-later", "MIT"))
            }.isFailure,
        )
        assertTrue(
            runCatching {
                parseDuckyCatalog(
                    validCatalogJson().replace(
                        "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                        "not-a-hash",
                    ),
                )
            }.isFailure,
        )
    }

    private fun validCatalogJson(): String = """
        {
          "schemaVersion": 1,
          "catalogId": "nrsuite-ducky",
          "catalogVersion": "1.0.0",
          "generatedAt": "2026-12-12T00:00:00Z",
          "repository": "NRSuite/Ducky-payloads",
          "ref": "a1b2c3",
          "license": "GPL-3.0-or-later",
          "attribution": "NRSuite",
          "platforms": [
            {"id": "windows", "name": "Windows", "order": 10}
          ],
          "categories": [
            {
              "id": "windows.system",
              "platformId": "windows",
              "name": "System",
              "description": "System actions",
              "order": 10
            }
          ],
          "payloads": [
            {
              "id": "windows.system.open-notepad",
              "name": "Open Notepad",
              "description": "Opens Notepad",
              "categoryId": "windows.system",
              "path": "payloads/windows/system/open-notepad.txt",
              "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
              "sizeBytes": 100,
              "tags": ["demo"],
              "risk": "low",
              "requiresAdmin": false,
              "author": "NRSuite",
              "license": "GPL-3.0-or-later"
            }
          ]
        }
    """.trimIndent()
}
