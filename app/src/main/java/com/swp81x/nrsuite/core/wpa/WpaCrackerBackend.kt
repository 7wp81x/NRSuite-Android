package com.swp81x.nrsuite.core.wpa

enum class WpaCrackerBackend {
    AUTO,
    KOTLIN,
    NATIVE,
    ;

    companion object {
        fun fromStored(value: String?): WpaCrackerBackend =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: KOTLIN
    }
}
