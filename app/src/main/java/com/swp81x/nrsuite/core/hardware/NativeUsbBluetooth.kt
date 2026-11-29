package com.swp81x.nrsuite.core.hardware

import android.content.Context
import android.os.Process
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class NativeUsbBluetoothAdapter(val backend:String,val iface:String,val token:String,val description:String) {
    init {
        require(backend in setOf("hci","nordic_sniffer","whad")) { "Unsupported USB Bluetooth firmware" }
        require(Regex(if(backend=="hci") "hci[0-9]{1,5}" else "ttyACM[0-9]{1,5}").matches(iface))
        require(Regex("[0-9a-f]{64}").matches(token)) { "Invalid USB Bluetooth identity" }
    }
}

object NativeUsbBluetoothSelection {
    fun isNordicSniffer(vendor:Int,product:Int)=vendor==0x1915 && product==0x522a
    fun isDedicatedBluetooth(vendor:Int,product:Int)=isNordicSniffer(vendor,product) || vendor==0xc0ff && product==0xeeee
    fun single(adapters:List<NativeUsbBluetoothAdapter>):NativeUsbBluetoothAdapter {
        require(adapters.isNotEmpty()) { "No supported USB Bluetooth adapter found. Connect USB HCI, Nordic Sniffer or WHAD ButteRFly firmware." }
        require(adapters.size==1) { "Multiple USB Bluetooth adapters found. Leave only the intended adapter connected." }
        return adapters.single()
    }
}

/** Selects a USB radio once. Stop/owner loss never resolves another adapter or Android Bluetooth. */
class NativeUsbBluetooth(private val context:Context,private val root:(String)->String,
    private val kali:()->String?,private val event:(JSONObject)->Unit) {
    private val lock=Any()
    private var selected:NativeUsbBluetoothAdapter?=null
    private var selectedJson:JSONObject?=null
    private var capabilities=JSONObject()
    private data class Run(val process:java.lang.Process,val injection:Boolean=false,val jobId:String?=null,val ready:CountDownLatch=CountDownLatch(1),
        val finished:CountDownLatch=CountDownLatch(1),@Volatile var started:Boolean=false,
        @Volatile var error:String?=null,@Volatile var cleanupConfirmed:Boolean?=null,@Volatile var reader:Thread?=null)
    @Volatile private var run:Run?=null
    val description:String? get()=selected?.description
    val backend:String? get()=selected?.backend
    val active:Boolean get()=run?.let { it.started && NativeProcesses.isAlive(it.process) }==true
    val scanning:Boolean get()=active && run?.injection==false
    val injecting:Boolean get()=active && run?.injection==true
    val injectionCleanupPending:Boolean get()=run?.let { it.injection && it.cleanupConfirmed!=true }==true
    val canScan:Boolean get()=backend!="whad" || capabilities.optBoolean("can_scan")
    val canInject:Boolean get()=backend=="whad" && capabilities.optBoolean("can_inject")
    val canInjectConnection:Boolean get()=canInject && capabilities.optBoolean("can_inject_connection")
    val injectionUnavailable:String get()=when(backend) {
        "nordic_sniffer" -> "Nordic Sniffer firmware is passive only. Injection requires a board-compatible WHAD/ButteRFly image. No firmware is changed by this app."
        "whad" -> "The selected WHAD firmware does not advertise the required BLE injection commands."
        else -> "BLE packet injection requires a USB adapter running compatible WHAD/ButteRFly firmware."
    }

    private fun command(operation:String,configuration:JSONObject?=null):String {
        val directory=kali() ?: error("USB Bluetooth needs Python 3 in the installed NetHunter Kali chroot.")
        require(directory.startsWith("/data/local/nhsystem/") && Regex("[A-Za-z0-9_./-]+").matches(directory) && !directory.contains(".."))
        val program=context.assets.open("native-usb-bluetooth.py").bufferedReader().use { it.readText() }
        val args=configuration?.let { " "+NativeToolCommands.quote(Base64.encodeToString(it.toString().toByteArray(),Base64.NO_WRAP)) } ?: ""
        return "exec chroot ${NativeToolCommands.quote(directory)} /usr/bin/python3 -u -c ${NativeToolCommands.quote(program)} $operation$args"
    }

    fun probe() {
        val result=JSONObject(root(command("inventory")))
        check(result.optBoolean("ok")) { result.optString("msg","USB Bluetooth discovery failed") }
        val array=result.getJSONArray("controllers")
        val rows=(0 until array.length()).map { index ->
            val row=array.getJSONObject(index)
            NativeUsbBluetoothAdapter(row.getString("backend"),row.getString("interface"),row.getString("token"),
                row.getString("description").filterNot { it.isISOControl() }.take(190))
        }
        val adapter=NativeUsbBluetoothSelection.single(rows)
        selected=adapter
        selectedJson=array.getJSONObject(rows.indexOf(adapter))
        if(adapter.backend=="whad") {
            capabilities=JSONObject(root(command("capabilities",JSONObject().put("controller",selectedJson))))
            check(capabilities.optBoolean("ok")) { capabilities.optString("msg","WHAD discovery failed") }
        }
    }

    fun start(cancelled:()->Boolean):JSONObject {
        check(canScan) { "The selected WHAD firmware does not advertise passive BLE scanning" }
        return startOwned(false,null,cancelled)
    }

    fun inject(args:JSONObject,cancelled:()->Boolean):JSONObject {
        check(canInject) { injectionUnavailable }
        val request=NativeBleInjectionRequest(mode=args.optString("mode","advertising"),pdu=args.getString("pdu"),
            count=if(args.has("count")) args.getInt("count") else 1, intervalMs=if(args.has("interval_ms")) args.getInt("interval_ms") else 1000,
            channel=if(args.has("channel")) args.getInt("channel") else 37,accessAddress=args.optString("access_address"),
            crcInit=args.optString("crc_init"),channelMap=args.optString("channel_map"),
            hopInterval=if(args.has("hop_interval")) args.getInt("hop_interval") else if(args.optString("mode","advertising")=="advertising") 24 else 0,
            hopIncrement=if(args.has("hop_increment")) args.getInt("hop_increment") else if(args.optString("mode","advertising")=="advertising") 5 else 0).validated()
        check(request.mode=="advertising" || canInjectConnection) { "This WHAD firmware does not advertise connection injection" }
        val owner=args.optString("native_job_id",java.util.UUID.randomUUID().toString())
        require(Regex("[0-9a-fA-F-]{36}").matches(owner)) { "Invalid BLE injection owner" }
        return startOwned(true,JSONObject().put("mode",request.mode).put("pdu",request.pdu).put("count",request.count)
            .put("native_job_id",owner)
            .put("interval_ms",request.intervalMs).put("channel",request.channel).put("access_address",request.accessAddress)
            .put("crc_init",request.crcInit).put("channel_map",request.channelMap).put("hop_interval",request.hopInterval)
            .put("hop_increment",request.hopIncrement),cancelled)
    }

    private fun startOwned(injection:Boolean,request:JSONObject?,cancelled:()->Boolean):JSONObject {
        check(!cancelled()) { "USB Bluetooth start cancelled" }
        val adapter=selected ?: error("Select and reconnect the USB Bluetooth adapter first.")
        val pid=Process.myPid()
        val start=File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ')[19]
        val configuration=JSONObject().put("controller",selectedJson).put("pid",pid).put("start",start)
            .put("duration_seconds",if(injection) 30 else 300).put("request",request)
            .put("native_job_id",request?.optString("native_job_id"))
        val owned=synchronized(lock) {
            check(run==null) { "The previous USB Bluetooth scan is still running or cleaning up" }
            check(!cancelled()) { "USB Bluetooth start cancelled" }
            Run(ProcessBuilder("su","-c",command(if(injection) "inject" else "scan",configuration)).redirectErrorStream(true).start(),injection,request?.optString("native_job_id")).also { run=it }
        }
        owned.reader=Thread {
            try {
                owned.process.inputStream.bufferedReader().useLines { lines -> lines.forEach { line ->
                    if(line.length>8192) return@forEach
                    val row=runCatching { JSONObject(line) }.getOrNull() ?: return@forEach
                    synchronized(lock) {
                        if(run!==owned) return@synchronized
                        when(row.optString("type")) {
                            "usb_bluetooth_ready" -> { owned.started=true;owned.ready.countDown() }
                            "usb_bluetooth_error" -> { owned.error=row.optString("msg","USB Bluetooth helper failed").take(240);owned.ready.countDown() }
                            "ble_device" -> if(owned.started) event(row)
                            "ble_inject_progress" -> event(row)
                            "ble_inject_stopped" -> { owned.cleanupConfirmed=row.optBoolean("cleanup_confirmed");event(row) }
                        }
                    }
                } }
                if(!NativeProcesses.waitFor(owned.process,2,TimeUnit.SECONDS)) owned.error="USB Bluetooth helper did not finish"
            } catch(error:Exception) { owned.error=error.message?.take(240) ?: "USB Bluetooth stream closed" }
            finally {
                if(NativeProcesses.isAlive(owned.process)) {
                    runCatching { owned.process.outputStream.close() }
                    runCatching { NativeProcesses.waitFor(owned.process,2,TimeUnit.SECONDS) }
                }
                val closed = !NativeProcesses.isAlive(owned.process)
                owned.ready.countDown()
                synchronized(lock) {
                    if(run===owned) {
                        val safe=closed && (!injection || owned.cleanupConfirmed==true)
                        event(JSONObject().put("type",if(injection) "ble_inject_stopped" else "ble_scan_stopped")
                            .put("native_job_id",owned.jobId)
                            .put("status",if(owned.error!=null || !safe) "error" else "finished").put("cleanup_confirmed",safe).put("msg",
                            if(safe) owned.error ?: "USB Bluetooth operation stopped; adapter released." else "USB Bluetooth cleanup is not confirmed; keep the adapter connected and retry Stop."))
                        if(safe) run=null
                    }
                }
                owned.finished.countDown()
            }
        }.apply { isDaemon=true;name="NRSuite-USB-Bluetooth";start() }
        try {
            if(injection) synchronized(lock) {
                check(run===owned && !cancelled()) { "USB Bluetooth start cancelled" }
                owned.process.outputStream.write("arm\n".toByteArray())
                owned.process.outputStream.flush()
            }
            val deadline=android.os.SystemClock.elapsedRealtime()+if(injection) 12500 else 6500
            while(!owned.ready.await(100,TimeUnit.MILLISECONDS)) {
                check(!cancelled()) { "USB Bluetooth start cancelled" }
                check(android.os.SystemClock.elapsedRealtime()<deadline) { "USB Bluetooth startup timed out" }
            }
            check(!cancelled()) { "USB Bluetooth start cancelled" }
            check(owned.started && owned.error==null && NativeProcesses.isAlive(owned.process)) { owned.error ?: "USB Bluetooth scan did not start" }
            return JSONObject().put("ok",true).put("source","usb").put("adapter",adapter.description).put("passive",!injection)
        } catch(error:Exception) { stop(owned);throw error }
    }

    private fun stop(owned:Run):Unit=synchronized(owned) {
        runCatching { owned.process.outputStream.write("stop\n".toByteArray());owned.process.outputStream.flush() }
        runCatching { owned.process.outputStream.close() }
        check(NativeProcesses.waitFor(owned.process,5,TimeUnit.SECONDS) && owned.finished.await(1,TimeUnit.SECONDS)) {
            "USB Bluetooth helper has not confirmed cleanup. Keep the selected adapter connected."
        }
        if(owned.injection && owned.cleanupConfirmed!=true) recoverInjection()
        synchronized(lock) { if(run===owned) run=null }
    }
    fun stop() { synchronized(lock) { run }?.let { stop(it) } }
    private fun recoverInjection() {
        check(backend=="whad") { injectionUnavailable }
        val result=JSONObject(root(command("stop",JSONObject().put("controller",selectedJson))))
        check(result.optBoolean("ok") && result.optBoolean("cleanup_confirmed")) { "WHAD Stop was not confirmed. Keep the selected adapter attached." }
    }
    fun stopInjection(owner:String?=null) {
        check(backend=="whad") { injectionUnavailable }
        val owned=synchronized(lock) { run }
        if(owner!=null && owned==null) return
        check(owner==null || owned?.jobId==owner) { "BLE injection Stop belongs to an older job" }
        check(owned==null || owned.injection) { "The USB adapter belongs to the active BLE scan. Stop that scan first." }
        if(owned==null) recoverInjection() else stop(owned)
    }
}
