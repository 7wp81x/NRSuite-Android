package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.hardware.NativeBleInjectionRequest
import com.swp81x.nrsuite.core.session.ConnectionState
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

data class BleInjectionState(
    val starting: Boolean = false,
    val running: Boolean = false,
    val stopping: Boolean = false,
    val accepted: Int = 0,
    val confirmed: Int = 0,
    val requested: Int = 0,
    val cleanupConfirmed: Boolean = true,
    val message: String = "Idle. No packet has been submitted.",
) {
    val busy: Boolean get() = starting || running || stopping || !cleanupConfirmed
}

internal fun MainViewModel.startBleInjectionImpl(input: NativeBleInjectionRequest) {
    val local = phoneSession
    val connected = local?.state?.value as? ConnectionState.Connected
    if (!_phoneMode.value || local == null || connected == null || connected.nativeBluetoothSource != "usb" || "ble_inject" !in connected.features) {
        _bleInjection.update { it.copy(message = connected?.nativeUnavailable?.get("ble_inject") ?: "Select USB Bluetooth with injection-capable WHAD/ButteRFly firmware.") }
        return
    }
    val request = runCatching { input.validated() }.getOrElse { error ->
        _bleInjection.update { it.copy(message = error.message ?: "Invalid BLE PDU") }
        return
    }
    if (request.mode != "advertising" && "ble_inject_connection" !in connected.features) {
        _bleInjection.update { it.copy(message = "This firmware does not advertise connection injection.") }
        return
    }
    if (!ensureRadioIdle("BLE packet injection")) return
    val owner = UUID.randomUUID().toString()
    bleInjectionJobId = owner
    _bleInjection.value = BleInjectionState(starting = true, requested = request.count, message = "Opening the selected USB adapter...")
    updateForegroundService()
    val args = JSONObject().put("native_job_id", owner).put("mode", request.mode).put("pdu", request.pdu)
        .put("count", request.count).put("interval_ms", request.intervalMs).put("channel", request.channel)
        .put("access_address", request.accessAddress).put("crc_init", request.crcInit).put("channel_map", request.channelMap)
        .put("hop_interval", request.hopInterval).put("hop_increment", request.hopIncrement)
    scope.launch {
        val response = runCatching { local.sendCommand("BLE_INJECT_START", args, timeoutMs = 16_000) }.getOrNull()
        if (phoneSession !== local || bleInjectionJobId != owner) return@launch
        // A short job can finish before its start response reaches this coroutine.
        _bleInjection.update { state ->
            if (!state.starting) state
            else if (response?.optBoolean("ok") == true) state.copy(starting = false, running = true, message = "Injection started. Waiting for firmware reports.")
            else state.copy(starting = false, message = response?.optString("msg") ?: "Injection start timed out. Retry Stop before starting again.", cleanupConfirmed = response?.optBoolean("cleanup_confirmed") == true)
        }
        updateForegroundService()
    }
}

internal fun MainViewModel.stopBleInjectionImpl() {
    val local = phoneSession ?: return
    val owner = bleInjectionJobId ?: return
    if (!_bleInjection.value.busy || _bleInjection.value.stopping) return
    _bleInjection.update { it.copy(stopping = true, message = "Stopping the owned USB operation...") }
    scope.launch {
        val response = runCatching { local.sendCommand("BLE_INJECT_STOP", JSONObject().put("native_job_id", owner), timeoutMs = 10_000) }.getOrNull()
        if (phoneSession !== local || bleInjectionJobId != owner) return@launch
        val stopped = response?.optBoolean("ok") == true
        _bleInjection.update { it.copy(starting = false, running = false, stopping = false, cleanupConfirmed = stopped,
            message = if (stopped) "Stopped. WHAD cleanup confirmed." else response?.optString("msg") ?: "Stop was not confirmed. Keep the adapter attached and retry Stop.") }
        updateForegroundService()
    }
}

internal fun MainViewModel.recordBleInjectionEvent(event: JSONObject) {
    if (event.optString("native_job_id") != bleInjectionJobId) return
    if (event.optString("type") == "ble_inject_progress") {
        val synchronizing = event.optString("status") == "synchronizing"
        _bleInjection.update { it.copy(starting = synchronizing, running = !synchronizing,
            accepted = event.optInt("accepted", it.accepted), confirmed = event.optInt("confirmed", it.confirmed),
            message = if (synchronizing) "Synchronizing with the selected test connection..." else "Firmware accepted the submitted PDU. Receiver delivery is not verified.") }
    } else {
        _bleInjection.update { it.copy(starting = false, running = false, stopping = false,
            cleanupConfirmed = event.optBoolean("cleanup_confirmed"), message = event.optString("msg", "USB operation ended.")) }
    }
    updateForegroundService()
}
