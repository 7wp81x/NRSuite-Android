package com.swp81x.nrsuite.core.led

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedModelsTest {
    @Test
    fun parsesHexColorWithAndWithoutHash() {
        assertEquals(LedColor(255, 128, 0), parseLedHexColor("#FF8000"))
        assertEquals(LedColor(0, 64, 255), parseLedHexColor("0040ff"))
        assertNull(parseLedHexColor("#FFF"))
        assertNull(parseLedHexColor("not-a-color"))
        assertNull(parseLedHexColor("#GG0000"))
    }

    @Test
    fun formatsHexColor() {
        assertEquals("#FF8000", LedColor(255, 128, 0).toHex())
        assertEquals("#000000", LedColor(0, 0, 0).toHex())
    }

    @Test
    fun parsesStatusAndOptions() {
        val json = JSONObject().apply {
            put("ok", true)
            put("led_type", "ws2812")
            put("led_pin", 4)
            put("led_count", 8)
            put("led_color_order", "GRB")
            put("led_brightness_pct", 25)
            put("led_effective_brightness_pct", 25)
            put("led_apply_on_boot", true)
            put("led_effect", "breathing")
            put("led_saved_effect", "breathing")
            put("led_active", true)
            put("led_r", 10)
            put("led_g", 20)
            put("led_b", 30)
            put("led_speed_ms", 1200)
            put("led_duration_ms", 0)
            put("led_current_cap_ma", 500)
            put("led_estimated_current_ma", 45)
            put("led_safe_gpios", JSONArray().put(1).put(2).put(4))
            put("led_builtin_rgb_gpio", 48)
            put("led_max_pixels", 32)
            put("led_max_brightness_pct", 100)
        }

        val status = parseLedStatus(json)
        assertEquals(LedType.WS2812, status.type)
        assertEquals(4, status.pin)
        assertEquals(8, status.count)
        assertEquals(LedColorOrder.GRB, status.colorOrder)
        assertEquals(LedEffect.BREATHING, status.effect)
        assertTrue(status.applyOnBoot)
        assertTrue(status.active)
        assertEquals(LedColor(10, 20, 30), status.color)
        assertEquals(listOf(1, 2, 4), status.safeGpios)
        assertEquals(48, status.builtinRgbGpio)
        assertEquals(32, status.maxPixels)
    }

    @Test
    fun buildsCommandArgs() {
        val config = buildLedSetConfigArgs(
            type = LedType.WS2812,
            pin = 4,
            count = 8,
            colorOrder = LedColorOrder.GRB,
            brightnessPct = 25,
            applyOnBoot = true,
        )
        assertEquals("ws2812", config.getString("type"))
        assertEquals(4, config.getInt("pin"))
        assertEquals(8, config.getInt("count"))
        assertEquals("GRB", config.getString("order"))
        assertEquals(25, config.getInt("brightness_pct"))
        assertTrue(config.getBoolean("apply_on_boot"))

        val effect = buildLedEffectStartArgs(
            effect = LedEffect.COLOR_CYCLE,
            color = LedColor(1, 2, 3),
            brightnessPct = 30,
            speedMs = 800,
            durationMs = 0,
        )
        assertEquals("color_cycle", effect.getString("effect"))
        assertEquals(1, effect.getInt("r"))
        assertEquals(2, effect.getInt("g"))
        assertEquals(3, effect.getInt("b"))
        assertEquals(30, effect.getInt("brightness_pct"))
        assertEquals(800, effect.getInt("speed_ms"))
        assertEquals(0, effect.getInt("duration_ms"))
    }

    @Test
    fun buildsAtomicApplyArgs() {
        val args = buildLedApplyArgs(
            LedApplyRequest(
                type = LedType.WS2812,
                pin = 48,
                count = 1,
                colorOrder = LedColorOrder.GRB,
                brightnessPct = 40,
                applyOnBoot = true,
                effect = LedEffect.BREATHING,
                color = LedColor(10, 20, 30),
                speedMs = 1200,
                durationMs = 30_000,
            ),
        )
        assertEquals("ws2812", args.getString("type"))
        assertEquals(48, args.getInt("pin"))
        assertEquals(1, args.getInt("count"))
        assertEquals("breathing", args.getString("effect"))
        assertEquals(30, args.getInt("b"))
        assertEquals(30_000, args.getInt("duration_ms"))
        assertTrue(args.getBoolean("apply_on_boot"))
    }

    @Test
    fun computesEffectiveBrightnessAndCurrentEstimate() {
        assertEquals(26, ledEffectiveBrightnessPct(100, 32))
        assertEquals(25, ledEffectiveBrightnessPct(25, 32))
        assertEquals(0, ledEffectiveBrightnessPct(25, 0))
        assertEquals(60, ledEstimatedCurrentMa(1, LedColor(255, 255, 255), 100))
        assertTrue(ledEstimatedCurrentMa(32, LedColor(255, 255, 255), 26) <= 500)
    }

    @Test
    fun mapsPowerStateToUiMode() {
        assertEquals(LedUiMode.OFF, LedUiMode.fromStatus(LedStatus()))
        assertEquals(
            LedUiMode.WS2812,
            LedUiMode.fromStatus(
                LedStatus(type = LedType.WS2812, effect = LedEffect.SOLID),
            ),
        )
        assertEquals(
            LedUiMode.OFF,
            LedUiMode.fromStatus(
                LedStatus(type = LedType.WS2812, effect = LedEffect.OFF),
            ),
        )
    }

    @Test
    fun unknownWireValuesFallBackSafely() {
        val status = parseLedStatus(JSONObject())
        assertEquals(LedType.NONE, status.type)
        assertEquals(LedEffect.OFF, status.effect)
        assertFalse(status.active)
        assertNotNull(status.color)
    }
}
