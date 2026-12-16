package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.led.LedColor
import com.swp81x.nrsuite.core.led.LedColorOrder
import com.swp81x.nrsuite.core.led.LedEffect
import com.swp81x.nrsuite.core.led.LedStatus
import com.swp81x.nrsuite.core.led.LedType
import com.swp81x.nrsuite.core.led.buildLedEffectStartArgs
import com.swp81x.nrsuite.core.led.buildLedEffectStopArgs
import com.swp81x.nrsuite.core.led.buildLedSetArgs
import com.swp81x.nrsuite.core.led.buildLedSetConfigArgs
import com.swp81x.nrsuite.core.led.parseLedStatus
import com.swp81x.nrsuite.core.log.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

internal fun MainViewModel.refreshLedStatusImpl() {
    if (_ledBusy.value) return
    val activeSession = session ?: return
    scope.launch(Dispatchers.IO) {
        _ledBusy.value = true
        try {
            val response = activeSession.sendCommand("LED_STATUS", timeoutMs = 4_000)
            if (response == null) {
                _ledMessage.value = "LED status timed out."
                _ledMessageError.value = true
                return@launch
            }
            if (!response.optBoolean("ok", false)) {
                _ledMessage.value = response.optString("msg")
                    .takeIf { it.isNotBlank() }
                    ?: response.optString("error").takeIf { it.isNotBlank() }
                    ?: "Could not read LED status."
                _ledMessageError.value = true
                return@launch
            }
            _ledStatus.value = parseLedStatus(response)
            _ledMessageError.value = false
        } finally {
            _ledBusy.value = false
        }
    }
}

internal fun MainViewModel.setLedConfigImpl(
    type: LedType,
    pin: Int,
    count: Int,
    colorOrder: LedColorOrder,
    brightnessPct: Int,
    applyOnBoot: Boolean,
) {
    if (_ledBusy.value) return
    val activeSession = session ?: run {
        _ledMessage.value = "No ESP32 is connected."
        _ledMessageError.value = true
        return
    }
    scope.launch(Dispatchers.IO) {
        _ledBusy.value = true
        try {
            val args = buildLedSetConfigArgs(
                type = type,
                pin = pin,
                count = count,
                colorOrder = colorOrder,
                brightnessPct = brightnessPct,
                applyOnBoot = applyOnBoot,
            )
            val response = activeSession.sendCommand("LED_SET_CONFIG", args, timeoutMs = 5_000)
            applyLedResponseImpl(response, "LED configuration saved.")
        } catch (error: Throwable) {
            _ledMessage.value = error.message ?: "LED configuration failed."
            _ledMessageError.value = true
        } finally {
            _ledBusy.value = false
        }
    }
}

internal fun MainViewModel.setLedSolidImpl(color: LedColor, brightnessPct: Int) {
    if (_ledBusy.value) return
    val activeSession = session ?: run {
        _ledMessage.value = "No ESP32 is connected."
        _ledMessageError.value = true
        return
    }
    scope.launch(Dispatchers.IO) {
        _ledBusy.value = true
        try {
            val response = activeSession.sendCommand(
                "LED_SET",
                buildLedSetArgs(color, brightnessPct),
                timeoutMs = 5_000,
            )
            applyLedResponseImpl(response, "LED color applied.")
        } catch (error: Throwable) {
            _ledMessage.value = error.message ?: "LED color update failed."
            _ledMessageError.value = true
        } finally {
            _ledBusy.value = false
        }
    }
}

internal fun MainViewModel.startLedEffectImpl(
    effect: LedEffect,
    color: LedColor,
    brightnessPct: Int,
    speedMs: Int,
    durationMs: Int,
) {
    if (_ledBusy.value) return
    if (effect == LedEffect.OFF) {
        stopLedEffectImpl()
        return
    }
    val activeSession = session ?: run {
        _ledMessage.value = "No ESP32 is connected."
        _ledMessageError.value = true
        return
    }
    scope.launch(Dispatchers.IO) {
        _ledBusy.value = true
        try {
            val response = activeSession.sendCommand(
                "LED_EFFECT_START",
                buildLedEffectStartArgs(effect, color, brightnessPct, speedMs, durationMs),
                timeoutMs = 5_000,
            )
            applyLedResponseImpl(response, "${effect.label} started.")
        } catch (error: Throwable) {
            _ledMessage.value = error.message ?: "LED effect start failed."
            _ledMessageError.value = true
        } finally {
            _ledBusy.value = false
        }
    }
}

internal fun MainViewModel.stopLedEffectImpl() {
    if (_ledBusy.value) return
    val activeSession = session ?: run {
        _ledMessage.value = "No ESP32 is connected."
        _ledMessageError.value = true
        return
    }
    scope.launch(Dispatchers.IO) {
        _ledBusy.value = true
        try {
            val response = activeSession.sendCommand(
                "LED_EFFECT_STOP",
                buildLedEffectStopArgs(persist = true),
                timeoutMs = 5_000,
            )
            applyLedResponseImpl(response, "LED output stopped.")
        } catch (error: Throwable) {
            _ledMessage.value = error.message ?: "LED stop failed."
            _ledMessageError.value = true
        } finally {
            _ledBusy.value = false
        }
    }
}

internal fun MainViewModel.handleLedStateEventImpl(event: JSONObject) {
    val parsed = parseLedStatus(event)
    val current = _ledStatus.value
    val hasOptions = event.has("led_safe_gpios")
    _ledStatus.value = parsed.copy(
        safeGpios = if (hasOptions) parsed.safeGpios else current.safeGpios,
        maxPixels = if (hasOptions) parsed.maxPixels else current.maxPixels,
        maxBrightnessPct = if (hasOptions) parsed.maxBrightnessPct else current.maxBrightnessPct,
        minSpeedMs = if (hasOptions) parsed.minSpeedMs else current.minSpeedMs,
        maxSpeedMs = if (hasOptions) parsed.maxSpeedMs else current.maxSpeedMs,
        maxDurationMs = if (hasOptions) parsed.maxDurationMs else current.maxDurationMs,
    )
}

internal fun MainViewModel.handleLedErrorEventImpl(event: JSONObject) {
    val error = event.optString("error")
        .takeIf { it.isNotBlank() }
        ?: event.optString("msg").takeIf { it.isNotBlank() }
        ?: "LED error."
    _ledMessage.value = error
    _ledMessageError.value = true
    appendLog("LED error: $error", level = LogLevel.ERROR, tag = "led")
}

internal fun MainViewModel.clearLedMessageImpl() {
    _ledMessage.value = null
    _ledMessageError.value = false
}

internal fun MainViewModel.handleLedDisconnectedImpl() {
    _ledStatus.value = LedStatus()
    _ledBusy.value = false
    _ledMessage.value = null
    _ledMessageError.value = false
}

private fun MainViewModel.applyLedResponseImpl(response: JSONObject?, successMessage: String) {
    if (response == null) {
        _ledMessage.value = "LED command timed out."
        _ledMessageError.value = true
        return
    }
    if (!response.optBoolean("ok", false)) {
        _ledMessage.value = response.optString("msg")
            .takeIf { it.isNotBlank() }
            ?: response.optString("error").takeIf { it.isNotBlank() }
            ?: "LED command failed."
        _ledMessageError.value = true
        return
    }
    val current = _ledStatus.value
    val parsed = parseLedStatus(response)
    val hasOptions = response.has("led_safe_gpios")
    _ledStatus.value = parsed.copy(
        safeGpios = if (hasOptions) parsed.safeGpios else current.safeGpios,
        maxPixels = if (hasOptions) parsed.maxPixels else current.maxPixels,
        maxBrightnessPct = if (hasOptions) parsed.maxBrightnessPct else current.maxBrightnessPct,
        minSpeedMs = if (hasOptions) parsed.minSpeedMs else current.minSpeedMs,
        maxSpeedMs = if (hasOptions) parsed.maxSpeedMs else current.maxSpeedMs,
        maxDurationMs = if (hasOptions) parsed.maxDurationMs else current.maxDurationMs,
    )
    _ledMessage.value = successMessage
    _ledMessageError.value = false
    appendLog(successMessage, tag = "led")
}
