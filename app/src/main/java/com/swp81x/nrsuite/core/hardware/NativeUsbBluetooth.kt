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
        require(backend in setOf("hci","nordic_sniffer")) { "Unsupported USB Bluetooth firmware" }
        require(Regex(if(backend=="hci") "hci[0-9]{1,5}" else "ttyACM[0-9]{1,5}").matches(iface))
        require(Regex("[0-9a-f]{64}").matches(token)) { "Invalid USB Bluetooth identity" }
    }
}

object NativeUsbBluetoothSelection {
    fun isNordicSniffer(vendor:Int,product:Int)=vendor==0x1915 && product==0x522a
    fun single(adapters:List<NativeUsbBluetoothAdapter>):NativeUsbBluetoothAdapter {
        require(adapters.isNotEmpty()) { "No supported USB Bluetooth adapter found. Connect a kernel HCI adapter or Nordic nRF Sniffer 1915:522a." }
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
    private data class Run(val process:java.lang.Process,val ready:CountDownLatch=CountDownLatch(1),
        val finished:CountDownLatch=CountDownLatch(1),@Volatile var started:Boolean=false,
        @Volatile var error:String?=null,@Volatile var reader:Thread?=null)
    @Volatile private var run:Run?=null
    val description:String? get()=selected?.description
    val backend:String? get()=selected?.backend
    val active:Boolean get()=run?.let { it.started && NativeProcesses.isAlive(it.process) }==true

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
    }

    fun start(cancelled:()->Boolean):JSONObject {
        check(!cancelled()) { "USB Bluetooth start cancelled" }
        val adapter=selected ?: error("Select and reconnect the USB Bluetooth adapter first.")
        val pid=Process.myPid()
        val start=File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ')[19]
        val configuration=JSONObject().put("controller",selectedJson).put("pid",pid).put("start",start).put("duration_seconds",300)
        val owned=synchronized(lock) {
            check(run==null) { "The previous USB Bluetooth scan is still running or cleaning up" }
            check(!cancelled()) { "USB Bluetooth start cancelled" }
            Run(ProcessBuilder("su","-c",command("scan",configuration)).redirectErrorStream(true).start()).also { run=it }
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
                        event(JSONObject().put("type","ble_scan_stopped").put("msg",
                            if(closed) owned.error ?: "USB Bluetooth scan stopped; adapter released." else "USB Bluetooth cleanup is not confirmed; keep the adapter connected and retry Stop."))
                        if(closed) run=null
                    }
                }
                owned.finished.countDown()
            }
        }.apply { isDaemon=true;name="NRSuite-USB-Bluetooth";start() }
        try {
            val deadline=android.os.SystemClock.elapsedRealtime()+6500
            while(!owned.ready.await(100,TimeUnit.MILLISECONDS)) {
                check(!cancelled()) { "USB Bluetooth start cancelled" }
                check(android.os.SystemClock.elapsedRealtime()<deadline) { "USB Bluetooth startup timed out" }
            }
            check(!cancelled()) { "USB Bluetooth start cancelled" }
            check(owned.started && owned.error==null && NativeProcesses.isAlive(owned.process)) { owned.error ?: "USB Bluetooth scan did not start" }
            return JSONObject().put("ok",true).put("source","usb").put("adapter",adapter.description).put("passive",true)
        } catch(error:Exception) { stop(owned);throw error }
    }

    private fun stop(owned:Run) {
        runCatching { owned.process.outputStream.write("stop\n".toByteArray());owned.process.outputStream.flush() }
        runCatching { owned.process.outputStream.close() }
        check(NativeProcesses.waitFor(owned.process,5,TimeUnit.SECONDS) && owned.finished.await(1,TimeUnit.SECONDS)) {
            "USB Bluetooth helper has not confirmed cleanup. Keep the selected adapter connected."
        }
        synchronized(lock) { if(run===owned) run=null }
    }
    fun stop() { run?.let { stop(it) } }
}
