package com.swp81x.nrsuite.core.hardware

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.swp81x.nrsuite.BuildConfig
import com.swp81x.nrsuite.core.protocol.FrameCodec
import com.swp81x.nrsuite.core.protocol.FrameDecoder
import com.swp81x.nrsuite.core.protocol.FrameType
import com.swp81x.nrsuite.core.usb.NrTransport
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/** Local protocol endpoint. No USB device or firmware is impersonated. */
class NativePhoneTransport(private val context: Context, private val usbWifi:Boolean=false, private val usbBluetooth:Boolean=false) : NrTransport {
    private val decoder = FrameDecoder()
    private val incoming = LinkedBlockingQueue<ByteArray>(512)
    private val worker = Executors.newSingleThreadExecutor()
    private val stopWorker = Executors.newSingleThreadExecutor()
    private val cancellation=NativeCommandCancellation()
    private var remainder = ByteArray(0)
    @Volatile override var isOpen = false
        private set
    private var scanner: android.bluetooth.le.BluetoothLeScanner? = null
    private var callback: ScanCallback? = null
    @Volatile private var process: Process? = null
    private val wifiAdapter=NativeWifiAdapter(::root,usbWifi)
    private var wifiCapabilities=""
    private var wifiAdapterDescription:String?=null
    @Volatile private var usbScanLease:NativeRadioLease?=null
    private val capture = NativeCapture(context, ::root, { bytes ->
        if (isOpen) incoming.offer(FrameCodec.encode(FrameType.PCAP, 0, bytes))
    }, { message -> event(JSONObject().put("type", "phone_capture_stopped").put("msg", message)) },wifiAdapter)
    private val passive=NativePassiveWifi(context,::root,::event,wifiAdapter)
    private var apAvailable=false
    private var monitorAvailable = false
    private val gatt = if(usbBluetooth) null else NativeGatt(context, ::event)
    private val nfc=NativeNfcReader(context,::event)
    private val hid=if(!usbBluetooth && android.os.Build.VERSION.SDK_INT>=28) NativeBluetoothHid(context) else null
    private var hidAvailable=false
    private val nativeTools = NativeNetHunterTools(context, ::root, ::event,wifiAdapter)
    private val externalBluetooth=NativeUsbBluetooth(context,::root,{ nativeTools.kaliRoot },::event)
    private val usbMedia=NativeUsbMedia(context,::root)
    private val usbHid=NativeUsbHid(context,::root,{ nativeTools.kaliRoot })
    private val portal=NativeApTools(context,::root,{ nativeTools.kaliRoot },::event,wifiAdapter)
    private val transmit = NativeWiFiTxTools(context, ::root, { nativeTools.kaliRoot }, capture::injectionInterface, ::event,wifiAdapter)

    override fun open() {
        if (worker.isShutdown) throw IOException("Phone session has been closed")
        isOpen = true
    }

    override fun read(buffer: ByteArray, timeoutMs: Int): Int {
        if (!isOpen) return 0
        if (remainder.isEmpty()) remainder = incoming.poll(timeoutMs.toLong(), TimeUnit.MILLISECONDS) ?: return 0
        val count = minOf(buffer.size, remainder.size)
        remainder.copyInto(buffer, endIndex = count)
        remainder = remainder.copyOfRange(count, remainder.size)
        return count
    }

    @Synchronized override fun write(data: ByteArray, timeoutMs: Int) {
        if (!isOpen) throw IOException("Phone session is closed")
        decoder.feed(data).filter { it.type == FrameType.COMMAND }.forEach { frame ->
            val request = JSONObject(frame.payloadAsString)
            val command=request.optString("cmd")
            val injectionOwner=if(command in setOf("BLE_INJECT_START","BLE_INJECT_STOP")) {
                val args=request.optJSONObject("args") ?: JSONObject().also { request.put("args",it) }
                if(command=="BLE_INJECT_START" && !args.has("native_job_id")) args.put("native_job_id",java.util.UUID.randomUUID().toString())
                args.optString("native_job_id").takeIf { it.isNotBlank() }
            } else null
            val stale=cancellation.ticket(command,injectionOwner)
            val executor=if(cancellation.onStop(command,injectionOwner)) stopWorker else worker
            executor.execute {
                val response = try {
                    if(cancellation.isStart(command) && stale()) error("Native start cancelled by a later Stop") else dispatch(request,stale)
                }
                catch (e: Exception) {
                    error(e.message ?: e.javaClass.simpleName).also {
                        if(command=="BLE_INJECT_START") it.put("cleanup_confirmed",!externalBluetooth.injectionCleanupPending)
                    }
                }
                emit(FrameType.RESPONSE, frame.id, response)
            }
        }
    }

    private fun emit(type: FrameType, id: Int, value: JSONObject) {
        if (!isOpen) return
        val bytes = FrameCodec.encode(type, id, value.toString().toByteArray())
        // Bounded queue: drop an event before allowing discovery to grow memory indefinitely.
        if (!incoming.offer(bytes) && type == FrameType.RESPONSE) {
            incoming.poll()
            incoming.offer(bytes)
        }
    }
    private fun event(value: JSONObject) = emit(FrameType.EVENT, 0, value)
    private fun ok() = JSONObject().put("ok", true)
    private fun error(message: String) = JSONObject().put("ok", false).put("msg", message)

    /** Root execution is internal; command builders validate or quote arguments at their call sites. */
    @Synchronized private fun root(command: String): String {
        val child = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        process = child
        val output = StringBuilder()
        val reader = Thread {
            child.inputStream.reader().use { input ->
                val block = CharArray(1024)
                while (true) {
                    val count = input.read(block)
                    if (count < 0) break
                    synchronized(output) {
                        if (output.length < 131072) output.append(block, 0, minOf(count, 131072 - output.length))
                    }
                }
            }
        }.apply { isDaemon = true; start() }
        try {
            if (!NativeProcesses.waitFor(child,25, TimeUnit.SECONDS)) throw IOException("Root request timed out. Allow NRSuite in Magisk and retry.")
            reader.join(1000)
            val text = synchronized(output) { output.toString() }
            if (child.exitValue() != 0) throw IOException(text.trim().take(240).ifBlank { "Root command failed" })
            return text
        } finally {
            if(android.os.Build.VERSION.SDK_INT>=26) child.destroyForcibly() else child.destroy()
            runCatching { child.inputStream.close() }
            if (process === child) process = null
        }
    }

    @Volatile private var rootGranted = false
    private fun dispatch(request: JSONObject,cancelled:()->Boolean): JSONObject = when (val command = request.optString("cmd")) {
        "PING" -> {
            if (!rootGranted) {
                val granted = root("id -u").trim() == "0"
                if (!granted) throw IOException("Superuser access was not granted")
                wifiAdapter.probe()
                wifiAdapterDescription=if(usbWifi) wifiAdapter.description() else null
                wifiCapabilities=runCatching { wifiAdapter.capabilities() }.getOrDefault("")
                nativeTools.probe()
                if(usbBluetooth) externalBluetooth.probe()
                transmit.probe()
                portal.probe()
                usbHid.probe()
                usbMedia.probe()
                apAvailable=wifiCapabilities.contains("* AP")
                hidAvailable=android.os.Build.VERSION.SDK_INT>=28 && hid?.probe()==true
                monitorAvailable = runCatching { root("command -v tcpdump").isNotBlank() && wifiCapabilities.contains("* monitor") }.getOrDefault(false)
                rootGranted=true
            }
            ok().put("pong", true)
        }
        "STATUS" -> {
            val features = mutableListOf("phone_native","phone_files","wps_lock_detect")
            if (usbWifi || context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI)) {
                features += listOf("wifi", "wifi_2ghz")
                if (if(usbWifi) NativeWifiChannels.available(wifiCapabilities,"5g").isNotEmpty() else context.getSystemService(android.net.wifi.WifiManager::class.java)?.is5GHzBandSupported == true) features += "wifi_5ghz"
            }
            if(usbBluetooth) {
                if(externalBluetooth.canScan) features += "ble_scan"
                if(externalBluetooth.canInject) features += "ble_inject"
                if(externalBluetooth.canInjectConnection) features += "ble_inject_connection"
            }
            else if(context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) features += listOf("ble_scan", "ble_profile")
            if (monitorAvailable) features += listOf("sniff","client_detect","hidden_ap","deauth_detector","wps_attempt_detect")
            if (monitorAvailable && transmit.available) features += listOf("deauth","beacon","nrugochi")
            if(apAvailable && portal.available) features+=listOf("portal","portal_html_offset")
            if(usbMedia.available) features += "phone_msc"
            if(usbHid.available) features += "usb_hid"
            if(nfc.available) features += "nfc_reader"
            if(hidAvailable) features += "android_hid"
            if (monitorAvailable && nativeTools.wpsAvailable) features += "wps_pixie"
            ok().put("chip", "Android phone").put("fw", BuildConfig.VERSION_NAME)
                .put("device_id", "phone-local").put("transport", "phone_root")
                .put("wifi_interface",wifiAdapter.name).put("wifi_source",if(usbWifi) "usb" else "internal")
                .put("wifi_adapter",wifiAdapterDescription)
                .put("bluetooth_source",if(usbBluetooth) "usb" else "android")
                .put("bluetooth_adapter",if(usbBluetooth) externalBluetooth.description else null)
                .put("proto", 1).put("proto_minor", 2).put("uptime", SystemClock.elapsedRealtime())
                .put("features", JSONArray(features)).put("ble_scanning", if(usbBluetooth) externalBluetooth.scanning else callback != null)
                .put("ble_injecting",usbBluetooth && externalBluetooth.injecting).put("sniffing", capture.active)
                .put("native_unavailable", JSONObject().apply {
                    if(!apAvailable || !portal.available) put("portal",if(!apAvailable) "A native AP-capable Wi-Fi driver is required." else portal.unavailableReason)
                    put("evil_twin","The phone portal is available separately. Combined AP, monitor capture and injection needs a separately configured monitor adapter.")
                    if(!usbHid.available) { put("badusb",usbHid.unavailableReason);put("pin_bruteforce",usbHid.unavailableReason) }
                    if(usbBluetooth) put("ble_profile","USB Bluetooth supports passive discovery. GATT profiling uses Phone Bluetooth.")
                    if(!usbBluetooth || !externalBluetooth.canInject) put("ble_inject",externalBluetooth.injectionUnavailable)
                    if(!hidAvailable) put("ble",if(usbBluetooth) "USB Bluetooth supports passive discovery. HID uses Phone Bluetooth." else "Android Bluetooth HID profile is unavailable. Enable Bluetooth, grant Nearby devices, then reconnect Phone mode.")
                    if(!transmit.available || !monitorAvailable) {
                        val reason=if(!monitorAvailable) "Native transmission needs a monitor-capable Wi-Fi driver." else transmit.unavailableReason
                        put("deauth",reason);put("beacon",reason)
                    }
                    if (!nativeTools.wpsAvailable) put("wps_pixie_live", nativeTools.wpsUnavailableReason)
                    else if (!monitorAvailable) put("wps_pixie_live", "A monitor-capable Wi-Fi driver is required for native Pixie Dust.")
                })
        }
        "PHONE_MSC_STATUS" -> usbMedia.status()
        "PHONE_MSC_ATTACH" -> usbMedia.attach(request.optJSONObject("args")?.optString("uri").orEmpty()) { cancelled() }
        "PHONE_MSC_DETACH" -> usbMedia.detach()
        "PHONE_USB_RUN" -> usbHid.run(request.optJSONObject("args")?.optString("script").orEmpty()) { cancelled() }
        "PHONE_USB_STOP" -> usbHid.stop()
        "START_PORTAL" -> portal.start(request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "STOP_PORTAL" -> portal.stop()
        "PORTAL_STATUS" -> portal.status()
        "RESET_HTML" -> portal.resetHtml(request.optJSONObject("args") ?: JSONObject())
        "SET_HTML_CHUNK" -> portal.chunk(request.optJSONObject("args") ?: JSONObject())
        "BLE_START" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.start(request.optJSONObject("args")?.optString("name","NRSuite Phone") ?: "NRSuite Phone") { cancelled() } ?: error("Android HID unavailable") else error("Android HID requires Android 9 or newer")
        "BLE_STATUS" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.status() ?: error("Android HID unavailable") else error("Android HID unavailable")
        "BLE_STOP" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.stop() ?: ok() else ok()
        "BLE_RELEASE_ALL" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.release() ?: ok() else ok()
        "BLE_KEY_DOWN","BLE_KEY_UP" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.key(request.optJSONObject("args")?.optString("key").orEmpty(),command=="BLE_KEY_DOWN") ?: error("Android HID unavailable") else error("Android HID unavailable")
        "BLE_KEY_TAP" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.tap(request.optJSONObject("args")?.optString("key").orEmpty()) ?: error("Android HID unavailable") else error("Android HID unavailable")
        "BLE_TYPE_TEXT" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.text(request.optJSONObject("args")?.optString("text").orEmpty()) ?: error("Android HID unavailable") else error("Android HID unavailable")
        "BLE_RUN_SCRIPT" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.script(request.optJSONObject("args")?.optString("script").orEmpty()) ?: error("Android HID unavailable") else error("Android HID unavailable")
        "BLE_MOUSE_MOVE","BLE_MOUSE_SCROLL","BLE_MOUSE_BUTTON","BLE_MOUSE_RELEASE" -> if(android.os.Build.VERSION.SDK_INT>=28) hid?.mouse(command,request.optJSONObject("args") ?: JSONObject()) ?: error("Android HID unavailable") else error("Android HID unavailable")
        "RFID_STATUS" -> nfc.status()
        "RFID_SCAN_START" -> nfc.start { cancelled() }
        "RFID_SCAN_STOP" -> nfc.stop()
        "SCAN_WIFI" -> scanWifi(cancelled=cancelled)
        "WPS_ATTEMPT_DETECT_START" -> passive.start("wps",request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "WPS_ATTEMPT_DETECT_STOP" -> passive.stop()
        "START_CLIENT_DETECT" -> passive.start("client",request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "STOP_CLIENT_DETECT" -> passive.stop()
        "START_HIDDEN_AP" -> passive.start("hidden",request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "STOP_HIDDEN_AP" -> passive.stop()
        "DEAUTH_DETECT_START" -> passive.start("detector",request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "DEAUTH_DETECT_STOP" -> passive.stop()
        "WPS_LOCK_SCAN" -> if(monitorAvailable) passive.scanLocks(request.optJSONObject("args") ?: JSONObject()) { cancelled() }
            else scanWifi(wps=true,includeNonWps=request.optJSONObject("args")?.optBoolean("include_non_wps",false)==true,cancelled=cancelled)
        "WPS_PIXIE_ATTEMPT" -> nativeTools.startWps(request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "WPS_PIXIE_STOP" -> nativeTools.stopWps(request.optJSONObject("args")?.optString("run_id").orEmpty())
        "DEAUTH" -> {
            val args=request.optJSONObject("args") ?: JSONObject()
            if(args.has("mode")) transmit.startDeauth(args) { cancelled() } else transmit.burst(args) { cancelled() }
        }
        "DEAUTH_CHANNEL_CAPTURE" -> channelCapture(request.optJSONObject("args") ?: JSONObject(),cancelled)
        "DEAUTH_BURST" -> transmit.burst(request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "DEAUTH_STOP" -> transmit.stopDeauth()
        "START_BEACON" -> transmit.startBeacon(request.optJSONObject("args") ?: JSONObject()) { cancelled() }
        "STOP_BEACON" -> transmit.stopBeacon()
        "BEACON_STATUS" -> transmit.beaconStatus()
        "BLE_SCAN_START" -> startBle(cancelled)
        "BLE_SCAN_STOP" -> { stopBle(); ok() }
        "BLE_INJECT_START" -> {
            check(usbBluetooth) { "Select USB Bluetooth with WHAD/ButteRFly firmware for packet injection" }
            externalBluetooth.inject(request.optJSONObject("args") ?: JSONObject(),cancelled)
        }
        "BLE_INJECT_STOP" -> {
            check(usbBluetooth) { "USB Bluetooth packet injection is not selected" }
            externalBluetooth.stopInjection(request.optJSONObject("args")?.optString("native_job_id")?.takeIf { it.isNotBlank() })
            ok()
        }
        "STOP_ALL" -> { stopTools(); ok() }
        "BLE_PROFILE_START" -> if(usbBluetooth) error("USB Bluetooth supports passive discovery. Choose Phone Bluetooth for GATT profiling.") else { gatt!!.start(request.optJSONObject("args")?.optString("address") ?: "",cancelled); ok() }
        "BLE_PROFILE_STOP" -> { gatt?.stop(); ok() }
        "START_SNIFF" -> {
            if (!monitorAvailable) error("Phone monitor driver and tcpdump are required")
            else {
                val args = request.optJSONObject("args") ?: JSONObject()
                capture.start(args.optInt("channel", 1), args.optString("mode", "fixed"),
                    args.optString("band", "2g"), args.optInt("interval_ms", 250),
                    args.optString("bssid").takeIf { it.isNotBlank() }, args.optBoolean("eapol_only"),cancelled={ cancelled() })
                ok()
            }
        }
        "STOP_SNIFF" -> { transmit.stopBorrowed(); capture.stop(); ok() }
        else -> error("$command has no phone backend. Select an ESP32 for this tool.")
    }

    private fun channelCapture(args:JSONObject,cancelled:()->Boolean):JSONObject {
        val channel=args.optInt("channel");require(channel in 1..196)
        val targets=args.optJSONArray("targets") ?: throw IOException("Choose at least one channel target")
        require(targets.length() in 1..16)
        val count=args.optInt("count",10);val interval=args.optInt("deauth_interval_ms",100)
        require(count in 1..2000 && interval in 0..10000)
        require(count.toLong()*maxOf(1,interval)*targets.length()<=10000) { "Reduce native channel frames/interval so the requested bursts finish within 10 seconds" }
        val macs=(0 until targets.length()).map { targets.getJSONObject(it).getString("bssid").also { mac ->
            require(Regex("[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}").matches(mac))
        } }
        var sent=0;var failed=0
        capture.start(channel,"fixed",args.optString("band","2g"),250,null,true,cancelled={ cancelled() })
        try {
            for(mac in macs) {
                check(!cancelled()) { "Native channel capture stopped" }
                val response=transmit.burst(JSONObject().put("bssid",mac).put("client","FF:FF:FF:FF:FF:FF")
                    .put("channel",channel).put("band",args.optString("band","2g")).put("count",count)
                    .put("deauth_interval_ms",interval).put("reason",args.optInt("reason",7))) { cancelled() }
                check(response.optBoolean("ok")) { response.optString("msg") }
                sent+=response.optInt("sent_frames");failed+=response.optInt("failed_frames")
            }
            check(!cancelled()) { "Native channel capture stopped" }
            return ok().put("requested_frames",count*macs.size).put("sent_frames",sent).put("failed_frames",failed).put("targets",macs.size)
        } catch(e:Exception) { runCatching { transmit.stopBorrowed() };runCatching { capture.stop() };throw e }
    }

    private fun scanWifi(wps:Boolean=false,includeNonWps:Boolean=false,cancelled:()->Boolean={false}): JSONObject {
        if(usbWifi) {
            val adapter=wifiAdapter.device()
            val lease=NativeRadioLease(context,::root,"usbscan",wifi=wifiAdapter)
            usbScanLease=lease
            check(!cancelled()) { "USB Wi-Fi scan cancelled" }
            val child=lease.start(1,"fixed","2g",250,maximumSeconds=15,radioKind="scan") { iface,_ -> "iw dev '$iface' scan" }
            val output=StringBuilder()
            val reader=Thread { child.inputStream.bufferedReader().useLines { lines -> lines.forEach { line -> synchronized(output) { if(output.length<131072) output.append(line).append('\n') } } } }.apply { isDaemon=true;start() }
            try {
                if(cancelled()) lease.requestStop()
                NativeProcesses.waitFor(child,20,TimeUnit.SECONDS);reader.join(1000)
            } finally { lease.stop();if(usbScanLease===lease) usbScanLease=null }
            check(lease.completionReason=="exited" && lease.exitCode==0) { "USB Wi-Fi scan failed or timed out" }
            val rows=NativeIwScan.parse(synchronized(output) { output.toString() })
            val selected=if(wps && !includeNonWps) rows.filter { it.security.contains("[WPS]") } else rows
            selected.forEach { row -> event(JSONObject().put("type",if(wps) "wps_lock_ap" else "scan_ap").put("ssid",row.ssid).put("bssid",row.bssid)
                .put("rssi",row.rssi).put("channel",row.channel).put("security",row.security).put("cached",false)
                .put("age_seconds",0).put("wps",row.security.contains("[WPS]")).put("wps_parsed",false).put("lock_reported",false)) }
            return ok().put("count",selected.size).put("cached",false).put("interface",adapter.name)
        }
        val start = root("cmd wifi start-scan")
        if (start.contains("failed", ignoreCase = true) || start.contains("disabled", ignoreCase = true)) return error(start.trim())
        val deadline = SystemClock.elapsedRealtime() + 12000
        var rows: List<NativeWifiRow>
        var polls=0
        do {
            check(!cancelled()) { "Phone Wi-Fi scan cancelled" }
            Thread.sleep(750)
            val table = root("cmd wifi list-scan-results")
            if (!table.contains("BSSID") && !table.contains("No scan results",ignoreCase=true)) return error("Android Wi-Fi service did not return a scan table: " + table.trim().take(160))
            rows = NativeWifiRows.parse(table)
            if(rows.isEmpty() && ++polls%3==0) root("cmd wifi start-scan")
        } while (SystemClock.elapsedRealtime() < deadline && (rows.isEmpty() || rows.all { it.ageSeconds > 6 }))
        val selected=if(wps && !includeNonWps) rows.filter { it.security.contains("[WPS]") } else rows
        selected.forEach { row ->
            event(JSONObject().put("type", if(wps) "wps_lock_ap" else "scan_ap").put("ssid", row.ssid).put("bssid", row.bssid)
                .put("rssi", row.rssi).put("channel", row.channel).put("security", row.security)
                .put("wps", row.security.contains("[WPS]")).put("wps_parsed",false).put("lock_reported",false).put("age_seconds", row.ageSeconds)
                .put("cached", row.ageSeconds > 6))
        }
        return ok().put("count", selected.size).put("cached", selected.any { it.ageSeconds > 6 })
    }

    private fun startBle(cancelled:()->Boolean):JSONObject =
        if(usbBluetooth) externalBluetooth.start(cancelled) else startAndroidBle(cancelled)

    @Suppress("MissingPermission") @Synchronized private fun startAndroidBle(cancelled:()->Boolean): JSONObject {
        check(!cancelled()) { "Native BLE scan start cancelled" }
        stopBle()
        val permission = if (android.os.Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION
        if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) return error("Allow Nearby devices and Location in app permissions, then retry.")
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter?.isEnabled != true) return error("Turn on Bluetooth in Android settings.")
        val selected = adapter.bluetoothLeScanner ?: return error("Phone BLE scanner unavailable")
        val listener = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (callback !== this) return
                try {
                val record = result.scanRecord
                val manufacturer = record?.manufacturerSpecificData?.let { data ->
                    if (data.size() == 0) "" else {
                        val key = data.keyAt(0)
                        byteArrayOf(key.toByte(), (key ushr 8).toByte()) + data.valueAt(0)
                    }
                }
                event(JSONObject().put("type", "ble_device").put("address", result.device.address)
                    .put("name", result.scanRecord?.deviceName?.take(128) ?: "").put("rssi", result.rssi)
                    .put("connectable", if(android.os.Build.VERSION.SDK_INT>=26) result.isConnectable else JSONObject.NULL)
                    .put("manufacturer_data", (manufacturer as? ByteArray)?.take(512)?.joinToString("") { "%02x".format(it.toInt() and 255) } ?: "")
                    .put("raw_payload", record?.bytes?.take(512)?.joinToString("") { "%02x".format(it.toInt() and 255) } ?: "")
                    .put("services", JSONArray(record?.serviceUuids?.take(16)?.map { it.toString() }.orEmpty())))
                } catch (_: SecurityException) {
                    stopBle()
                    event(JSONObject().put("type", "ble_scan_stopped").put("msg", "Bluetooth permission changed. Grant permission and retry."))
                }
            }
            override fun onScanFailed(errorCode: Int) {
                if (callback !== this) return
                stopBle()
                event(JSONObject().put("type", "ble_scan_stopped").put("msg", "Android BLE scan failed: $errorCode"))
            }
        }
        scanner = selected
        callback = listener
        try { selected.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), listener) }
        catch (e: RuntimeException) { stopBle(); throw e }
        return ok()
    }

    private fun stopBle() { if(usbBluetooth) externalBluetooth.stop() else stopAndroidBle() }

    @Suppress("MissingPermission") @Synchronized private fun stopAndroidBle() {
        val listener = callback
        callback = null
        if (listener != null) runCatching { scanner?.stopScan(listener) }
        scanner = null
    }

    private fun stopTools(close:Boolean=false) {
        val stops=listOf<()->Unit>({ stopBle() },{ gatt?.stop();Unit },{ nfc.stop() },{ if(android.os.Build.VERSION.SDK_INT>=28) { if(close) hid?.close() else hid?.stop() };Unit },
            { usbScanLease?.stop() },{ usbMedia.detach() },{ usbHid.stop() },{ nativeTools.close() },{ portal.stop() },{ transmit.close() },{ passive.stop() },{ capture.stop() })
        var failure:Throwable?=null
        for(stop in stops) runCatching { stop() }.onFailure { if(failure==null) failure=it }
        failure?.let { throw IOException("A native tool did not confirm cleanup: ${it.message}",it) }
    }
    override fun close() {
        cancellation.onStop("STOP_ALL")
        isOpen=false
        try { stopTools(close=true) }
        finally {
            gatt?.stop()
            isOpen = false
            stopBle()
            process?.let { if(android.os.Build.VERSION.SDK_INT>=26) it.destroyForcibly() else it.destroy() }
            worker.shutdownNow()
            stopWorker.shutdownNow()
            incoming.clear()
            remainder = ByteArray(0)
        }
    }
}
