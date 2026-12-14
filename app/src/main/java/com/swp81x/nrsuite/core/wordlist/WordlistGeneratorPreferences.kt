package com.swp81x.nrsuite.core.wordlist

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

data class SavedWordlistGeneratorConfig(
    val tokens: List<String> = WordlistGeneratorOptions.DEFAULT_STARTER_TOKENS,
    val minLength: Int = 8,
    val maxLength: Int = 20,
    val caseVariants: Boolean = true,
    val leetVariants: Boolean = false,
    val includeSuffixes: Boolean = true,
    val suffixes: List<String> = WordlistGeneratorOptions.DEFAULT_SUFFIXES,
    val alphaFirst: Boolean = true,
    val outputFormat: WordlistOutputFormat = WordlistOutputFormat.PLAIN_TEXT,
    val outputName: String = "nrsuite-wordlist.txt",
)

/** Persistent defaults for the Wordlist Generator. */
class WordlistGeneratorPreferences(context: Context) {
    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): SavedWordlistGeneratorConfig {
        val storedTokens = readStringList(KEY_TOKENS).distinct()
        val starterDefaultsSeeded = preferences.getBoolean(KEY_STARTER_DEFAULTS_SEEDED, false)
        val tokens = if (!starterDefaultsSeeded && storedTokens.isEmpty()) {
            WordlistGeneratorOptions.DEFAULT_STARTER_TOKENS
        } else {
            storedTokens
        }
        return SavedWordlistGeneratorConfig(
            tokens = tokens,
            minLength = preferences.getInt(KEY_MIN_LENGTH, 8).coerceIn(1, 1024),
            maxLength = preferences.getInt(KEY_MAX_LENGTH, 20).coerceIn(1, 1024),
            caseVariants = preferences.getBoolean(KEY_CASE_VARIANTS, true),
            leetVariants = preferences.getBoolean(KEY_LEET_VARIANTS, false),
            includeSuffixes = preferences.getBoolean(KEY_INCLUDE_SUFFIXES, true),
            suffixes = readStringList(KEY_SUFFIXES).distinct()
                .ifEmpty { WordlistGeneratorOptions.DEFAULT_SUFFIXES },
            alphaFirst = preferences.getBoolean(KEY_ALPHA_FIRST, true),
            outputFormat = runCatching {
                WordlistOutputFormat.valueOf(
                    preferences.getString(KEY_OUTPUT_FORMAT, WordlistOutputFormat.PLAIN_TEXT.name)
                        ?: WordlistOutputFormat.PLAIN_TEXT.name,
                )
            }.getOrDefault(WordlistOutputFormat.PLAIN_TEXT),
            outputName = preferences.getString(KEY_OUTPUT_NAME, "nrsuite-wordlist.txt")
                ?.takeIf { it.isNotBlank() }
                ?: "nrsuite-wordlist.txt",
        )
    }

    fun save(config: SavedWordlistGeneratorConfig) {
        preferences.edit()
            .putString(KEY_TOKENS, JSONArray(config.tokens).toString())
            .putInt(KEY_MIN_LENGTH, config.minLength.coerceIn(1, 1024))
            .putInt(KEY_MAX_LENGTH, config.maxLength.coerceIn(1, 1024))
            .putBoolean(KEY_CASE_VARIANTS, config.caseVariants)
            .putBoolean(KEY_LEET_VARIANTS, config.leetVariants)
            .putBoolean(KEY_INCLUDE_SUFFIXES, config.includeSuffixes)
            .putString(KEY_SUFFIXES, JSONArray(config.suffixes).toString())
            .putBoolean(KEY_ALPHA_FIRST, config.alphaFirst)
            .putString(KEY_OUTPUT_FORMAT, config.outputFormat.name)
            .putString(KEY_OUTPUT_NAME, config.outputName)
            .putBoolean(KEY_STARTER_DEFAULTS_SEEDED, true)
            .apply()
    }

    private fun readStringList(key: String): List<String> = runCatching {
        val raw = preferences.getString(key, null) ?: return emptyList()
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                array.optString(index).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val PREFS_NAME = "nrsuite_wordlist_generator"
        const val KEY_TOKENS = "tokens"
        const val KEY_STARTER_DEFAULTS_SEEDED = "starter_defaults_seeded"
        const val KEY_MIN_LENGTH = "min_length"
        const val KEY_MAX_LENGTH = "max_length"
        const val KEY_CASE_VARIANTS = "case_variants"
        const val KEY_LEET_VARIANTS = "leet_variants"
        const val KEY_INCLUDE_SUFFIXES = "include_suffixes"
        const val KEY_SUFFIXES = "suffixes"
        const val KEY_ALPHA_FIRST = "alpha_first"
        const val KEY_OUTPUT_FORMAT = "output_format"
        const val KEY_OUTPUT_NAME = "output_name"
    }
}
