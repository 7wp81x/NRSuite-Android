package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.led.LedApplyRequest
import com.swp81x.nrsuite.core.led.LedColor
import com.swp81x.nrsuite.core.led.LedColorOrder
import com.swp81x.nrsuite.core.led.LedEffect
import com.swp81x.nrsuite.core.led.LedStatus
import com.swp81x.nrsuite.core.led.LedTargetKind
import com.swp81x.nrsuite.core.led.LedTargetOption
import com.swp81x.nrsuite.core.led.LedType
import com.swp81x.nrsuite.core.led.buildLedApplyArgs
import com.swp81x.nrsuite.core.led.parseLedStatus
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.session.ConnectionState
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

private fun MainViewModel.currentLedTarget(): LedTargetOption? =
    _ledTargets.value.firstOrNull { it.id == _ledSelectedTargetId.value }

private fun MainViewModel.buildLedTargetsImpl(): List<LedTargetOption> {
    val targets = mutableListOf<LedTargetOption>()
    val usb = _connectionState.value as? ConnectionState.Connected
    val usbDeviceId = usb?.deviceId.orEmpty()
    if (usb != null && (usb.features.isEmpty() || "led" in usb.features)) {
        val chip = usb.chip?.takeIf { it.isNotBlank() }
        targets += LedTargetOption(
            id = "usb:${usbDeviceId.ifBlank { "connected" }}",
            kind = LedTargetKind.USB,
            deviceId = usbDeviceId,
            label = if (chip != null) "USB · $chip" else "USB",
            detail = usbDeviceId.ifBlank { "Connected ESP32" },
        )
    }

    val check = _networkApiCheck.value
    val remoteConnection = remotePortalConnection()
    val remoteDeviceId = check.deviceId.ifBlank { _networkModeProfile.value.expectedDeviceId }
    if (check.kind == NetworkApiCheckKind.READY &&
        "remote_led" in check.features &&
        remoteConnection != null
    ) {
        // If the same physical device is attached over USB and reachable over
        // Remote Mode, prefer USB and do not duplicate the target.
        val samePhysicalDevice = usbDeviceId.isNotBlank() &&
            remoteDeviceId.isNotBlank() &&
            usbDeviceId == remoteDeviceId
        if (!samePhysicalDevice) {
            targets += LedTargetOption(
                id = "remote:${remoteDeviceId.ifBlank { "paired" }}",
                kind = LedTargetKind.REMOTE,
                deviceId = remoteDeviceId,
                label = "Remote API",
                detail = remoteDeviceId.ifBlank { "Paired ESP32" },
            )
        }
    }
    return targets
}

internal fun MainViewModel.syncLedTargetsImpl() {
    val targets = buildLedTargetsImpl()
    _ledTargets.value = targets
    val current = _ledSelectedTargetId.value
    val selected = when {
        current != null && targets.any { it.id == current } -> current
        else -> targets.firstOrNull { it.kind == LedTargetKind.USB }?.id
            ?: targets.firstOrNull()?.id
    }
    val changed = selected != current
    _ledSelectedTargetId.value = selected
    if (changed && selected != null) {
        _ledStatus.value = ledStatusCache[selected] ?: LedStatus()
        _ledMessage.value = null
        _ledMessageError.value = false
        _ledBusy.value = false
    }
    if (selected == null) {
        // Keep the last rendered status cached so a reconnect while this screen
        // is open does not make the controls/effects disappear.
        _ledBusy.value = false
        return
    }
    refreshLedStatusImpl()
}

internal fun MainViewModel.selectLedTargetImpl(targetId: String) {
    if (targetId == _ledSelectedTargetId.value) return
    if (_ledTargets.value.none { it.id == targetId }) return
    _ledSelectedTargetId.value = targetId
    _ledStatus.value = ledStatusCache[targetId] ?: LedStatus()
    _ledMessage.value = null
    _ledMessageError.value = false
    _ledBusy.value = false
    refreshLedStatusImpl()
}

private fun ledResponseError(json: JSONObject, fallback: String): String =
    json.optString("msg").takeIf { it.isNotBlank() }
        ?: json.optString("error").takeIf { it.isNotBlank() }
        ?: fallback

private suspend fun MainViewModel.fetchLedStatus(target: LedTargetOption): JSONObject {
    return when (target.kind) {
        LedTargetKind.USB -> {
            val activeSession = session ?: throw IOException("No ESP32 is connected.")
            val response = activeSession.sendCommand("LED_STATUS", timeoutMs = 4_000)
                ?: throw IOException("LED status timed out.")
            if (!response.optBoolean("ok", false)) {
                throw IOException(ledResponseError(response, "Could not read LED status."))
            }
            response
        }
        LedTargetKind.REMOTE -> {
            val connection = remotePortalConnection()
                ?: throw IOException("Remote API is not paired.")
            val response = remotePortalHttpRequest(
                connection = connection,
                method = "GET",
                path = "/api/v1/led/status",
                timeoutMs = 4_000,
            ) ?: throw IOException("Remote LED status timed out.")
            val json = runCatching { JSONObject(response.body) }.getOrElse {
                throw IOException("Invalid remote LED status response.")
            }
            if (response.code !in 200..299 || !json.optBoolean("ok", true)) {
                throw IOException(
                    ledResponseError(json, "Remote LED status failed (${response.code})."),
                )
            }
            json
        }
    }
}

private suspend fun MainViewModel.postLedApply(
    target: LedTargetOption,
    request: LedApplyRequest,
): JSONObject {
    return when (target.kind) {
        LedTargetKind.USB -> {
            val activeSession = session ?: throw IOException("No ESP32 is connected.")
            val response = activeSession.sendCommand(
                "LED_APPLY",
                buildLedApplyArgs(request),
                timeoutMs = 5_000,
            ) ?: throw IOException("LED update timed out.")
            if (!response.optBoolean("ok", false)) {
                throw IOException(ledResponseError(response, "LED update failed."))
            }
            response
        }
        LedTargetKind.REMOTE -> {
            val connection = remotePortalConnection()
                ?: throw IOException("Remote API is not paired.")
            val response = remoteApiPostJson(
                connection = connection,
                path = "/api/v1/led/apply",
                body = buildLedApplyArgs(request),
                timeoutMs = 6_000,
            ) ?: throw IOException("Remote LED update timed out.")
            val json = runCatching { JSONObject(response.body) }.getOrElse {
                throw IOException("Invalid remote LED response.")
            }
            if (response.code !in 200..299 || !json.optBoolean("ok", false)) {
                throw IOException(
                    ledResponseError(json, "Remote LED update failed (${response.code})."),
                )
            }
            json
        }
    }
}

internal fun MainViewModel.refreshLedStatusImpl() {
    val target = currentLedTarget() ?: return
    if (_ledBusy.value) return
    scope.launch(Dispatchers.IO) {
        _ledBusy.value = true
        try {
            val response = ledCommandMutex.withLock { fetchLedStatus(target) }
            val parsed = parseLedStatus(response)
            ledStatusCache[target.id] = parsed
            if (_ledSelectedTargetId.value == target.id) {
                _ledStatus.value = parsed
                _ledMessageError.value = false
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (_ledSelectedTargetId.value == target.id) {
                _ledMessage.value = error.message ?: "Could not read LED status."
                _ledMessageError.value = true
            }
        } finally {
            _ledBusy.value = false
        }
    }
}

internal fun MainViewModel.applyLedStateImpl(request: LedApplyRequest) {
    ledApplyJob?.cancel()
    val serial = ++ledRequestSerial
    val target = currentLedTarget()
    if (target == null) {
        _ledMessage.value = "No LED target is available."
        _ledMessageError.value = true
        return
    }
    val debounceMs = if (request.effect == LedEffect.OFF || request.type == LedType.NONE) {
        0L
    } else {
        140L
    }
    ledApplyJob = scope.launch(Dispatchers.IO) {
        if (debounceMs > 0) delay(debounceMs)
        _ledBusy.value = true
        try {
            val response = ledCommandMutex.withLock { postLedApply(target, request) }
            if (serial != ledRequestSerial) return@launch
            val parsed = parseLedStatus(response)
            ledStatusCache[target.id] = parsed
            if (_ledSelectedTargetId.value == target.id) {
                _ledStatus.value = parsed
                _ledMessage.value = null
                _ledMessageError.value = false
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (serial == ledRequestSerial && _ledSelectedTargetId.value == target.id) {
                _ledMessage.value = error.message ?: "LED update failed."
                _ledMessageError.value = true
            }
        } finally {
            _ledBusy.value = false
        }
    }
}

internal fun MainViewModel.handleLedStateEventImpl(event: JSONObject) {
    val target = currentLedTarget()
    if (target?.kind != LedTargetKind.USB) return
    val parsed = parseLedStatus(event)
    val current = _ledStatus.value
    val hasOptions = event.has("led_safe_gpios")
    val merged = parsed.copy(
        safeGpios = if (hasOptions) parsed.safeGpios else current.safeGpios,
        builtinRgbGpio = if (hasOptions) parsed.builtinRgbGpio else current.builtinRgbGpio,
        maxPixels = if (hasOptions) parsed.maxPixels else current.maxPixels,
        maxBrightnessPct = if (hasOptions) parsed.maxBrightnessPct else current.maxBrightnessPct,
        minSpeedMs = if (hasOptions) parsed.minSpeedMs else current.minSpeedMs,
        maxSpeedMs = if (hasOptions) parsed.maxSpeedMs else current.maxSpeedMs,
        maxDurationMs = if (hasOptions) parsed.maxDurationMs else current.maxDurationMs,
    )
    _ledStatus.value = merged
    ledStatusCache[target.id] = merged
}

internal fun MainViewModel.handleLedErrorEventImpl(event: JSONObject) {
    if (currentLedTarget()?.kind != LedTargetKind.USB) return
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
    _ledBusy.value = false
    // Recompute targets. If Remote Mode is still available it becomes the
    // fallback target; otherwise the last status stays cached for reconnect.
    syncLedTargetsImpl()
}

// Compatibility wrappers for callers that still use the per-action API.
internal fun MainViewModel.setLedConfigImpl(
    type: LedType,
    pin: Int,
    count: Int,
    colorOrder: LedColorOrder,
    brightnessPct: Int,
    applyOnBoot: Boolean,
) {
    val current = _ledStatus.value
    val effect = when {
        type == LedType.NONE -> LedEffect.OFF
        current.effect != LedEffect.OFF -> current.effect
        else -> LedEffect.SOLID
    }
    applyLedStateImpl(
        LedApplyRequest(
            type = type,
            pin = if (type == LedType.NONE) -1 else pin,
            count = if (type == LedType.GPIO) 1 else count,
            colorOrder = colorOrder,
            brightnessPct = brightnessPct,
            applyOnBoot = applyOnBoot,
            effect = effect,
            color = current.color,
            speedMs = current.speedMs,
            durationMs = current.durationMs,
        ),
    )
}

internal fun MainViewModel.setLedSolidImpl(color: LedColor, brightnessPct: Int) {
    val current = _ledStatus.value
    applyLedStateImpl(
        LedApplyRequest(
            type = current.type,
            pin = current.pin,
            count = current.count,
            colorOrder = current.colorOrder,
            brightnessPct = brightnessPct,
            applyOnBoot = current.applyOnBoot,
            effect = LedEffect.SOLID,
            color = color,
            speedMs = current.speedMs,
            durationMs = current.durationMs,
        ),
    )
}

internal fun MainViewModel.startLedEffectImpl(
    effect: LedEffect,
    color: LedColor,
    brightnessPct: Int,
    speedMs: Int,
    durationMs: Int,
) {
    val current = _ledStatus.value
    applyLedStateImpl(
        LedApplyRequest(
            type = current.type,
            pin = current.pin,
            count = current.count,
            colorOrder = current.colorOrder,
            brightnessPct = brightnessPct,
            applyOnBoot = current.applyOnBoot,
            effect = effect,
            color = color,
            speedMs = speedMs,
            durationMs = durationMs,
        ),
    )
}

internal fun MainViewModel.stopLedEffectImpl() {
    val current = _ledStatus.value
    applyLedStateImpl(
        LedApplyRequest(
            type = current.type,
            pin = current.pin,
            count = current.count,
            colorOrder = current.colorOrder,
            brightnessPct = current.brightnessPct,
            applyOnBoot = current.applyOnBoot,
            effect = LedEffect.OFF,
            color = current.color,
            speedMs = current.speedMs,
            durationMs = current.durationMs,
        ),
    )
}
