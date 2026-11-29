package com.swp81x.nrsuite.core.hardware

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Stop invalidates queued starts for its hardware; STOP_ALL invalidates every owned operation. */
class NativeCommandCancellation {
    private val global=AtomicLong()
    private val epochs=ConcurrentHashMap<String,AtomicLong>()
    private val starts=mapOf(
        "SCAN_WIFI" to "radio","START_SNIFF" to "radio","START_HIDDEN_AP" to "radio","START_CLIENT_DETECT" to "radio",
        "DEAUTH_DETECT_START" to "radio","WPS_ATTEMPT_DETECT_START" to "radio","WPS_LOCK_SCAN" to "radio",
        "DEAUTH" to "radio","DEAUTH_BURST" to "radio","DEAUTH_CHANNEL_CAPTURE" to "radio",
        "START_BEACON" to "radio","START_PORTAL" to "radio","WPS_PIXIE_ATTEMPT" to "radio",
        "PHONE_USB_RUN" to "usb_hid","PHONE_MSC_ATTACH" to "media","BLE_START" to "bluetooth_hid",
        "BLE_RUN_SCRIPT" to "bluetooth_hid","BLE_TYPE_TEXT" to "bluetooth_hid","RFID_SCAN_START" to "nfc",
        "BLE_SCAN_START" to "ble_scan","BLE_PROFILE_START" to "gatt","BLE_INJECT_START" to "ble_inject")
    private val stops=mapOf(
        "STOP_SNIFF" to "radio","STOP_HIDDEN_AP" to "radio","STOP_CLIENT_DETECT" to "radio",
        "DEAUTH_DETECT_STOP" to "radio","WPS_ATTEMPT_DETECT_STOP" to "radio","DEAUTH_STOP" to "radio",
        "STOP_BEACON" to "radio","STOP_PORTAL" to "radio","WPS_PIXIE_STOP" to "radio",
        "PHONE_USB_STOP" to "usb_hid","PHONE_MSC_DETACH" to "media","BLE_STOP" to "bluetooth_hid",
        "RFID_SCAN_STOP" to "nfc","BLE_SCAN_STOP" to "ble_scan","BLE_PROFILE_STOP" to "gatt","BLE_INJECT_STOP" to "ble_inject")
    fun isStart(command:String)=command in starts
    fun ticket(command:String,owner:String?=null):()->Boolean {
        val hardwareName=starts[command] ?: command
        val counter=epochs.computeIfAbsent(hardwareName) { AtomicLong() }
        val owned=if(hardwareName=="ble_inject" && !owner.isNullOrBlank()) epochs.computeIfAbsent("$hardwareName/$owner") { AtomicLong() } else null
        val ownedEpoch=owned?.get()
        val all=global.get();val hardware=counter.get()
        return { global.get()!=all || counter.get()!=hardware || owned?.get()!=ownedEpoch }
    }
    fun onStop(command:String,owner:String?=null):Boolean {
        if(command=="STOP_ALL") { global.incrementAndGet();return true }
        stops[command]?.let {
            val key=if(it=="ble_inject" && !owner.isNullOrBlank()) "$it/$owner" else it
            epochs.computeIfAbsent(key) { AtomicLong() }.incrementAndGet();return true
        }
        return command=="BLE_RELEASE_ALL"
    }
}
