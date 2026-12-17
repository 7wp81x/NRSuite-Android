package com.swp81x.nrsuite.core.led

import org.json.JSONArray
import org.json.JSONObject

enum class LedType(val wireName: String, val label: String) {
    NONE("none", "None"),
    GPIO("gpio", "GPIO"),
    WS2812("ws2812", "WS2812"),
    ;

    companion object {
        fun fromWire(value: String?): LedType =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: NONE
    }
}

/** User-facing power/hardware selector for the LED Control screen. */
enum class LedUiMode(val label: String, val hardwareType: LedType?) {
    OFF("Off", null),
    WS2812("WS2812", LedType.WS2812),
    GPIO("GPIO", LedType.GPIO),
    ;

    companion object {
        fun fromStatus(status: LedStatus): LedUiMode = when {
            status.type == LedType.NONE -> OFF
            status.effect == LedEffect.OFF -> OFF
            status.type == LedType.WS2812 -> WS2812
            else -> GPIO
        }
    }
}

enum class LedColorOrder(val wireName: String) {
    GRB("GRB"),
    RGB("RGB"),
    BGR("BGR"),
    BRG("BRG"),
    RBG("RBG"),
    GBR("GBR"),
    ;

    companion object {
        fun fromWire(value: String?): LedColorOrder =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: GRB
    }
}

enum class LedEffect(val wireName: String, val label: String) {
    OFF("off", "Off"),
    SOLID("solid", "Solid"),
    BREATHING("breathing", "Breathing"),
    BLINK("blink", "Blink"),
    CHASE("chase", "Chase"),
    RAINBOW("rainbow", "Rainbow"),
    COLOR_CYCLE("color_cycle", "Color cycle"),
    ;

    companion object {
        fun fromWire(value: String?): LedEffect =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: OFF
    }
}

val LED_EFFECT_CHOICES: List<LedEffect> = listOf(
    LedEffect.SOLID,
    LedEffect.BREATHING,
    LedEffect.BLINK,
    LedEffect.CHASE,
    LedEffect.RAINBOW,
    LedEffect.COLOR_CYCLE,
)

enum class LedTargetKind {
    USB,
    REMOTE,
}

data class LedTargetOption(
    val id: String,
    val kind: LedTargetKind,
    val deviceId: String,
    val label: String,
    val detail: String,
)

data class LedApplyRequest(
    val type: LedType,
    val pin: Int,
    val count: Int,
    val colorOrder: LedColorOrder,
    val brightnessPct: Int,
    val applyOnBoot: Boolean,
    val effect: LedEffect,
    val color: LedColor,
    val speedMs: Int,
    val durationMs: Int,
)

data class LedColor(val r: Int, val g: Int, val b: Int) {
    init {
        require(r in 0..255 && g in 0..255 && b in 0..255) {
            "LED RGB channels must be in 0..255"
        }
    }

    fun toHex(): String = "#%02X%02X%02X".format(r, g, b)
}

data class LedPreset(val name: String, val color: LedColor)

val LED_COLOR_PRESETS: List<LedPreset> = listOf(
    LedPreset("White", LedColor(255, 255, 255)),
    LedPreset("Warm", LedColor(255, 170, 80)),
    LedPreset("Red", LedColor(255, 0, 0)),
    LedPreset("Orange", LedColor(255, 96, 0)),
    LedPreset("Yellow", LedColor(255, 220, 0)),
    LedPreset("Green", LedColor(0, 255, 64)),
    LedPreset("Cyan", LedColor(0, 220, 255)),
    LedPreset("Blue", LedColor(0, 64, 255)),
    LedPreset("Purple", LedColor(160, 0, 255)),
    LedPreset("Pink", LedColor(255, 0, 160)),
)

data class LedStatus(
    val type: LedType = LedType.NONE,
    val pin: Int = -1,
    val count: Int = 1,
    val colorOrder: LedColorOrder = LedColorOrder.GRB,
    val brightnessPct: Int = 25,
    val effectiveBrightnessPct: Int = 25,
    val applyOnBoot: Boolean = false,
    val effect: LedEffect = LedEffect.OFF,
    val savedEffect: LedEffect = LedEffect.OFF,
    val active: Boolean = false,
    val color: LedColor = LedColor(0, 0, 0),
    val speedMs: Int = 1000,
    val durationMs: Int = 0,
    val currentCapMa: Int = 500,
    val estimatedCurrentMa: Int = 0,
    val safeGpios: List<Int> = emptyList(),
    val builtinRgbGpio: Int = -1,
    val maxPixels: Int = 32,
    val maxBrightnessPct: Int = 100,
    val minSpeedMs: Int = 100,
    val maxSpeedMs: Int = 10000,
    val maxDurationMs: Int = 3_600_000,
)

private val HEX_COLOR_REGEX = Regex("^#?[0-9a-fA-F]{6}$")

fun parseLedHexColor(raw: String): LedColor? {
    val trimmed = raw.trim()
    if (!HEX_COLOR_REGEX.matches(trimmed)) return null
    val hex = trimmed.removePrefix("#")
    val r = hex.substring(0, 2).toInt(16)
    val g = hex.substring(2, 4).toInt(16)
    val b = hex.substring(4, 6).toInt(16)
    return LedColor(r, g, b)
}

fun parseLedStatus(json: JSONObject): LedStatus {
    val safeGpios = buildList {
        json.optJSONArray("led_safe_gpios")?.let { array ->
            for (index in 0 until array.length()) {
                val gpio = array.optInt(index, -1)
                if (gpio >= 0) add(gpio)
            }
        }
    }
    return LedStatus(
        type = LedType.fromWire(json.optString("led_type", "none")),
        pin = json.optInt("led_pin", -1),
        count = json.optInt("led_count", 1).coerceAtLeast(1),
        colorOrder = LedColorOrder.fromWire(json.optString("led_color_order", "GRB")),
        brightnessPct = json.optInt("led_brightness_pct", 25).coerceIn(0, 100),
        effectiveBrightnessPct = json.optInt("led_effective_brightness_pct", 25).coerceIn(0, 100),
        applyOnBoot = json.optBoolean("led_apply_on_boot", false),
        effect = LedEffect.fromWire(json.optString("led_effect", "off")),
        savedEffect = LedEffect.fromWire(json.optString("led_saved_effect", "off")),
        active = json.optBoolean("led_active", false),
        color = LedColor(
            json.optInt("led_r", 0).coerceIn(0, 255),
            json.optInt("led_g", 0).coerceIn(0, 255),
            json.optInt("led_b", 0).coerceIn(0, 255),
        ),
        speedMs = json.optInt("led_speed_ms", 1000),
        durationMs = json.optInt("led_duration_ms", 0),
        currentCapMa = json.optInt("led_current_cap_ma", 500),
        estimatedCurrentMa = json.optInt("led_estimated_current_ma", 0),
        safeGpios = safeGpios,
        builtinRgbGpio = json.optInt("led_builtin_rgb_gpio", -1),
        maxPixels = json.optInt("led_max_pixels", 32).coerceAtLeast(1),
        maxBrightnessPct = json.optInt("led_max_brightness_pct", 100).coerceIn(1, 100),
        minSpeedMs = json.optInt("led_min_speed_ms", 100).coerceAtLeast(1),
        maxSpeedMs = json.optInt("led_max_speed_ms", 10000).coerceAtLeast(100),
        maxDurationMs = json.optInt("led_max_duration_ms", 3_600_000).coerceAtLeast(100),
    )
}

fun buildLedSetConfigArgs(
    type: LedType,
    pin: Int,
    count: Int,
    colorOrder: LedColorOrder,
    brightnessPct: Int,
    applyOnBoot: Boolean,
): JSONObject = JSONObject().apply {
    put("type", type.wireName)
    put("pin", pin)
    put("count", count)
    put("order", colorOrder.wireName)
    put("brightness_pct", brightnessPct)
    put("apply_on_boot", applyOnBoot)
}

fun buildLedSetArgs(color: LedColor, brightnessPct: Int): JSONObject = JSONObject().apply {
    put("r", color.r)
    put("g", color.g)
    put("b", color.b)
    put("brightness_pct", brightnessPct)
}

fun buildLedEffectStartArgs(
    effect: LedEffect,
    color: LedColor,
    brightnessPct: Int,
    speedMs: Int,
    durationMs: Int,
): JSONObject = JSONObject().apply {
    put("effect", effect.wireName)
    put("r", color.r)
    put("g", color.g)
    put("b", color.b)
    put("brightness_pct", brightnessPct)
    put("speed_ms", speedMs)
    put("duration_ms", durationMs)
}

fun buildLedEffectStopArgs(persist: Boolean = true): JSONObject = JSONObject().apply {
    put("persist", persist)
}

fun buildLedApplyArgs(request: LedApplyRequest): JSONObject = JSONObject().apply {
    put("type", request.type.wireName)
    put("pin", request.pin)
    put("count", request.count)
    put("order", request.colorOrder.wireName)
    put("brightness_pct", request.brightnessPct)
    put("apply_on_boot", request.applyOnBoot)
    put("effect", request.effect.wireName)
    put("r", request.color.r)
    put("g", request.color.g)
    put("b", request.color.b)
    put("speed_ms", request.speedMs)
    put("duration_ms", request.durationMs)
}

fun ledEffectiveBrightnessPct(
    requestedPct: Int,
    pixelCount: Int,
    maxBrightnessPct: Int = 100,
    currentCapMa: Int = 500,
): Int {
    if (requestedPct <= 0 || pixelCount <= 0) return 0
    val cap = (currentCapMa * 100) / (pixelCount * 60)
    val capped = minOf(maxBrightnessPct, maxOf(1, cap))
    return minOf(requestedPct, capped)
}

fun ledEstimatedCurrentMa(
    pixelCount: Int,
    color: LedColor,
    effectiveBrightnessPct: Int,
): Int {
    if (pixelCount <= 0 || effectiveBrightnessPct <= 0) return 0
    val channels = color.r + color.g + color.b
    return (pixelCount * channels * 20 * effectiveBrightnessPct) / (255 * 100)
}

fun ledStatusFromResponse(response: JSONObject): LedStatus = parseLedStatus(response)
