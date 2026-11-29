package com.swp81x.nrsuite.core.hardware

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Uses an existing /dev/hidg0. Never reconfigures USB or steals an ESP connection. */
class NativeUsbHid(private val context:Context,private val root:(String)->String,private val kali:()->String?) {
    @Volatile private var process:Process?=null
    var available=false;private set
    val unavailableReason="Configure a keyboard HID endpoint with NetHunter USB Arsenal, then reconnect Phone mode. This app does not change the active USB configuration."
    fun probe() {
        val path=kali()
        available=path!=null && runCatching {
            root("[ -c '$path/dev/hidg0' ] && [ -x '$path/usr/bin/python3' ] && for f in /config/usb_gadget/*/functions/hid.*; do [ -r \"\$f/protocol\" ] && [ \"\$(cat \"\$f/protocol\")\" = 1 ] && [ \"\$(cat \"\$f/report_length\")\" = 8 ] && { echo ready; break; }; done; true").trim()=="ready"
        }.getOrDefault(false)
    }
    fun run(script:String,cancelled:()->Boolean):JSONObject {
        check(available) { unavailableReason }
        val steps=NativeHidScript.parse(script)
        val path=kali() ?: error(unavailableReason)
        val pid=android.os.Process.myPid()
        val start=File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ')[19]
        val data=JSONObject().put("pid",pid).put("start",start).put("steps",JSONArray().apply {
            for(step in steps) {
                val codes=step.keys.filter { it.usage!=0 }.map { it.usage }.distinct();require(codes.size<=6)
                val report=MutableList(8) { 0 };report[0]=step.keys.fold(0) { mask,key -> mask or key.modifier }
                codes.forEachIndexed { index,key -> report[index+2]=key }
                put(JSONObject().put("report",JSONArray(report)).put("delay",step.delayMs))
            }
        }).toString()+"\n"
        require(data.toByteArray().size<=262144)
        val program=context.assets.open("native-usb-hid.py").bufferedReader().use { it.readText() }
        val proc=synchronized(this) {
            check(process==null) { "A native USB HID job is already running" };check(!cancelled()) { "Native HID start cancelled" }
            ProcessBuilder("su","-c","chroot ${NativeToolCommands.quote(path)} /usr/bin/python3 -u -c ${NativeToolCommands.quote(program)}").redirectErrorStream(true).start().also { process=it }
        }
        val result=StringBuilder()
        val reader=Thread { runCatching { proc.inputStream.bufferedReader().useLines { lines -> lines.forEach { line -> synchronized(result) { if(result.length<16384) result.append(line).append('\n') } } } } }.apply { isDaemon=true;start() }
        try {
            if(cancelled()) proc.outputStream.close() else {
                // A separate writer keeps Stop responsive even if a failed root/chroot process never consumes stdin.
                Thread { runCatching { proc.outputStream.write(data.toByteArray());proc.outputStream.flush() } }.apply { isDaemon=true;start() }
            }
            if(!NativeProcesses.waitFor(proc,12,TimeUnit.SECONDS)) { stop();error("Native USB HID job exceeded its deadline") }
            reader.join(500)
            val output=synchronized(result) { result.toString() }
            val parsed=output.lineSequence().mapNotNull { runCatching { JSONObject(it) }.getOrNull() }.lastOrNull()
            return parsed ?: JSONObject().put("ok",false).put("msg",output.trim().take(240).ifBlank { "No native HID result" })
        } finally {
            runCatching { proc.outputStream.close() }
            if(NativeProcesses.isAlive(proc)) { runCatching { NativeProcesses.waitFor(proc,3,TimeUnit.SECONDS) } }
            synchronized(this) { if(process===proc) process=null }
        }
    }
    fun stop():JSONObject {
        val proc=process ?: return JSONObject().put("ok",true)
        runCatching { proc.outputStream.write("stop\n".toByteArray());proc.outputStream.flush() }
        // Closing the app's pipe also tells the helper to release all keys.
        runCatching { proc.outputStream.close() }
        check(NativeProcesses.waitFor(proc,4,TimeUnit.SECONDS)) { "Native HID helper has not confirmed release yet" }
        return JSONObject().put("ok",true)
    }
}
