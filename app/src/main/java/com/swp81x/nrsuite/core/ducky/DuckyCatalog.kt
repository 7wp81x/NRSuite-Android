package com.swp81x.nrsuite.core.ducky

import org.json.JSONArray
import org.json.JSONObject

data class DuckyCatalogPlatform(
    val id: String,
    val name: String,
    val order: Int,
)

data class DuckyCatalogCategory(
    val id: String,
    val platformId: String,
    val name: String,
    val description: String,
    val order: Int,
)

data class DuckyCatalogPayload(
    val id: String,
    val name: String,
    val description: String,
    val categoryId: String,
    val path: String,
    val sha256: String,
    val sizeBytes: Long,
    val tags: List<String>,
    val risk: String,
    val requiresAdmin: Boolean,
    val author: String,
    val license: String,
)

data class DuckyCatalog(
    val schemaVersion: Int,
    val catalogId: String,
    val catalogVersion: String,
    val generatedAt: String,
    val repository: String,
    val ref: String,
    val license: String,
    val attribution: String,
    val platforms: List<DuckyCatalogPlatform>,
    val categories: List<DuckyCatalogCategory>,
    val payloads: List<DuckyCatalogPayload>,
)

class DuckyCatalogValidationException(message: String) : IllegalArgumentException(message)

private val DUCKY_CATALOG_ID_PATTERN = Regex("^[a-z0-9][a-z0-9.-]*$")
private val DUCKY_CATALOG_SHA256_PATTERN = Regex("^[a-f0-9]{64}$")
private val DUCKY_CATALOG_REPOSITORY_PATTERN = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
private val DUCKY_CATALOG_PATH_PATTERN =
    Regex("^payloads/[A-Za-z0-9._/-]+\\.(txt|duck)$")

fun parseDuckyCatalog(jsonText: String): DuckyCatalog {
    val root = try {
        JSONObject(jsonText)
    } catch (error: Throwable) {
        throw DuckyCatalogValidationException("Catalog is not valid JSON: ${error.message}")
    }

    fun requiredString(name: String): String {
        val value = root.optString(name, "").trim()
        if (value.isBlank()) throw DuckyCatalogValidationException("Missing catalog field: $name")
        return value
    }

    val schemaVersion = root.optInt("schemaVersion", -1)
    if (schemaVersion != 1) {
        throw DuckyCatalogValidationException("Unsupported catalog schemaVersion: $schemaVersion")
    }
    val catalogId = requiredString("catalogId")
    if (!DUCKY_CATALOG_ID_PATTERN.matches(catalogId)) {
        throw DuckyCatalogValidationException("Catalog id is invalid.")
    }
    val catalogVersion = requiredString("catalogVersion")
    val generatedAt = requiredString("generatedAt")
    val repository = requiredString("repository")
    if (!DUCKY_CATALOG_REPOSITORY_PATTERN.matches(repository)) {
        throw DuckyCatalogValidationException("Catalog repository must be owner/name.")
    }
    val ref = requiredString("ref")
    val license = requiredString("license")
    if (license != "GPL-3.0-or-later") {
        throw DuckyCatalogValidationException("Unsupported catalog license: $license")
    }
    val attribution = requiredString("attribution")

    val platformsJson = root.optJSONArray("platforms")
        ?: throw DuckyCatalogValidationException("Catalog platforms are missing.")
    val platforms = parseArray(platformsJson, "platforms") { index, item ->
        DuckyCatalogPlatform(
            id = requiredId(item, "platforms[$index].id"),
            name = requiredText(item, "platforms[$index].name"),
            order = item.optInt("order", index),
        )
    }
    if (platforms.isEmpty()) throw DuckyCatalogValidationException("Catalog has no platforms.")
    val platformIds = platforms.mapTo(mutableSetOf()) { it.id }
    if (platformIds.size != platforms.size) {
        throw DuckyCatalogValidationException("Catalog has duplicate platform ids.")
    }

    val categoriesJson = root.optJSONArray("categories")
        ?: throw DuckyCatalogValidationException("Catalog categories are missing.")
    val categories = parseArray(categoriesJson, "categories") { index, item ->
        val id = requiredId(item, "categories[$index].id")
        val platformId = requiredId(item, "categories[$index].platformId")
        if (platformId !in platformIds) {
            throw DuckyCatalogValidationException(
                "Category $id references unknown platform $platformId.",
            )
        }
        if (!id.startsWith("$platformId.")) {
            throw DuckyCatalogValidationException(
                "Category $id must start with its platform id.",
            )
        }
        DuckyCatalogCategory(
            id = id,
            platformId = platformId,
            name = requiredText(item, "categories[$index].name"),
            description = requiredText(item, "categories[$index].description"),
            order = item.optInt("order", index),
        )
    }
    if (categories.isEmpty()) throw DuckyCatalogValidationException("Catalog has no categories.")
    val categoryIds = categories.mapTo(mutableSetOf()) { it.id }
    if (categoryIds.size != categories.size) {
        throw DuckyCatalogValidationException("Catalog has duplicate category ids.")
    }

    val payloadsJson = root.optJSONArray("payloads")
        ?: throw DuckyCatalogValidationException("Catalog payloads are missing.")
    val payloads = parseArray(payloadsJson, "payloads") { index, item ->
        val id = requiredId(item, "payloads[$index].id")
        val categoryId = requiredId(item, "payloads[$index].categoryId")
        if (categoryId !in categoryIds) {
            throw DuckyCatalogValidationException(
                "Payload $id references unknown category $categoryId.",
            )
        }
        val path = requiredText(item, "payloads[$index].path")
        if (!DUCKY_CATALOG_PATH_PATTERN.matches(path) || path.split('/').any { it == ".." }) {
            throw DuckyCatalogValidationException("Payload $id has an unsafe path.")
        }
        val sha256 = requiredText(item, "payloads[$index].sha256").lowercase()
        if (!DUCKY_CATALOG_SHA256_PATTERN.matches(sha256)) {
            throw DuckyCatalogValidationException("Payload $id has an invalid SHA-256.")
        }
        val sizeBytes = item.optLong("sizeBytes", -1L)
        if (sizeBytes !in 1L..DuckyScriptStore.MAX_DUCKY_SCRIPT_BYTES.toLong()) {
            throw DuckyCatalogValidationException("Payload $id has an invalid size.")
        }
        val tagsJson = item.optJSONArray("tags") ?: JSONArray()
        val tags = buildList {
            for (tagIndex in 0 until tagsJson.length()) {
                val tag = tagsJson.optString(tagIndex, "").trim()
                if (tag.isNotBlank()) add(tag)
            }
        }
        val risk = requiredText(item, "payloads[$index].risk")
        if (risk !in setOf("low", "medium", "high")) {
            throw DuckyCatalogValidationException("Payload $id has an invalid risk level.")
        }
        val payloadLicense = requiredText(item, "payloads[$index].license")
        if (payloadLicense != "GPL-3.0-or-later") {
            throw DuckyCatalogValidationException(
                "Payload $id has an unsupported license: $payloadLicense",
            )
        }
        DuckyCatalogPayload(
            id = id,
            name = requiredText(item, "payloads[$index].name"),
            description = requiredText(item, "payloads[$index].description"),
            categoryId = categoryId,
            path = path,
            sha256 = sha256,
            sizeBytes = sizeBytes,
            tags = tags.distinct(),
            risk = risk,
            requiresAdmin = item.optBoolean("requiresAdmin", false),
            author = requiredText(item, "payloads[$index].author"),
            license = payloadLicense,
        )
    }
    if (payloads.isEmpty()) throw DuckyCatalogValidationException("Catalog has no payloads.")
    val payloadIds = payloads.mapTo(mutableSetOf()) { it.id }
    if (payloadIds.size != payloads.size) {
        throw DuckyCatalogValidationException("Catalog has duplicate payload ids.")
    }
    if (payloads.map { it.path }.toSet().size != payloads.size) {
        throw DuckyCatalogValidationException("Catalog has duplicate payload paths.")
    }

    return DuckyCatalog(
        schemaVersion = schemaVersion,
        catalogId = catalogId,
        catalogVersion = catalogVersion,
        generatedAt = generatedAt,
        repository = repository,
        ref = ref,
        license = license,
        attribution = attribution,
        platforms = platforms.sortedBy { it.order },
        categories = categories.sortedBy { it.order },
        payloads = payloads,
    )
}

fun DuckyCatalog.payloadDownloadUrl(payload: DuckyCatalogPayload): String =
    "https://raw.githubusercontent.com/$repository/$ref/${payload.path}"

private fun <T> parseArray(
    array: JSONArray,
    label: String,
    transform: (Int, JSONObject) -> T,
): List<T> = buildList {
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index)
            ?: throw DuckyCatalogValidationException("$label[$index] must be an object.")
        add(transform(index, item))
    }
}

private fun requiredId(item: JSONObject, label: String): String {
    val value = requiredText(item, label)
    if (!DUCKY_CATALOG_ID_PATTERN.matches(value)) {
        throw DuckyCatalogValidationException("$label is not a valid stable id.")
    }
    return value
}

private fun requiredText(item: JSONObject, label: String): String {
    val key = label.substringAfterLast('.')
    val value = item.optString(key, "").trim()
    if (value.isBlank()) throw DuckyCatalogValidationException("Missing required field: $label")
    return value
}
