package com.swp81x.nrsuite.core.hardware

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Read-only media for an existing USB mass-storage function. Never changes gadget bindings or USB role. */
class NativeUsbMedia(private val context:Context,private val root:(String)->String) {
    private val lock=Any()
    @Volatile private var epoch=0
    @Volatile private var preparing=false
    @Volatile private var active=false
    @Volatile private var message=""
    @Volatile private var input:InputStream?=null
    private var lun:String?=null
    private var child:Process?=null
    private var stopFile:File?=null
    private var doneFile:File?=null
    private var files=emptyList<File>()
    val available get()=lun!=null
    val setupReason="Configure a USB mass-storage function in NetHunter USB Arsenal first. NRSuite can attach its own read-only image to an empty configured LUN; it does not reconfigure USB."
    fun probe() {
        val path=runCatching { root("for g in /config/usb_gadget/*; do [ -n \"\$(cat \"\$g/UDC\" 2>/dev/null)\" ] || continue; for f in \"\$g\"/configs/*/mass_storage*; do [ -e \"\$f/lun.0/file\" ] && { readlink -f \"\$f/lun.0\"; exit 0; }; done; done; true").trim() }.getOrDefault("")
        lun=path.takeIf { Regex("/config/usb_gadget/[A-Za-z0-9_.-]+/functions/mass_storage[A-Za-z0-9_.-]*/lun[.][0-9]+").matches(it) }
    }
    fun status()=JSONObject().put("ok",true).put("available",available).put("preparing",preparing).put("active",active)
        .put("read_only",true).put("msg",if(!available) setupReason else message)
    fun attach(uri:String,cancelled:()->Boolean):JSONObject {
        val target=Uri.parse(uri);require(target.scheme=="content") { "Choose a disk image with Android's file picker" }
        val generation=synchronized(lock) {
            check(available) { setupReason };check(!preparing && child==null) { "Eject the current native image first" };check(!cancelled())
            preparing=true;message="Preparing a private read-only copy";++epoch
        }
        Thread {
            val image=File(context.cacheDir,"native-media-${UUID.randomUUID()}.img")
            var started=false
            try {
                val source=context.contentResolver.openInputStream(target) ?: error("Could not open disk image")
                synchronized(lock) {
                    if(generation!=epoch) { source.close();error("Media preparation stopped") }
                    input=source
                }
                var total=0L
                source.use { incoming -> image.outputStream().use { output ->
                    val buffer=ByteArray(65536)
                    while(true) {
                        check(generation==epoch && !cancelled()) { "Media preparation stopped" }
                        val size=incoming.read(buffer);if(size<0) break
                        total+=size;require(total<=256L*1024*1024) { "Native USB images are limited to 256 MiB" }
                        output.write(buffer,0,size)
                    }
                } }
                require(total>=512 && total%512==0L) { "Choose a sector-aligned raw .img or .iso disk image" }
                synchronized(lock) {
                    check(generation==epoch && !cancelled()) { "Media preparation stopped" }
                    begin(image,generation);started=true
                }
            } catch(e:Exception) { if(generation==epoch) message=e.message ?: "Native media preparation failed" }
            finally {
                if(generation==epoch) { preparing=false;input=null }
                if(!started && !synchronized(lock) { child!=null && image in files }) image.delete()
            }
        }.apply { isDaemon=true;name="NRSuite-native-media";start() }
        return status()
    }
    private fun begin(image:File,generation:Int) {
        val target=lun ?: error(setupReason)
        check(root("cat '$target/file'").trim().isEmpty()) { "The configured LUN already contains another image; it was left unchanged" }
        val oldRo=root("cat '$target/ro'").trim();require(oldRo in setOf("0","1"))
        val id=UUID.randomUUID().toString()
        val script=File(context.filesDir,"native-media-$id.sh")
        val stop=File(context.filesDir,"native-media-$id.stop")
        val done=File(context.filesDir,"native-media-$id.done").apply { writeText("pending") }
        val ready=File(context.filesDir,"native-media-$id.ready").apply { writeText("pending") }
        files=listOf(script,stop,done,ready,image);stopFile=stop;doneFile=done
        val pid=android.os.Process.myPid()
        val start=File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ')[19]
        script.writeText(context.assets.open("native-usb-media.sh").bufferedReader().use { it.readText().replace("\r\n","\n") })
        val args=listOf(script.absolutePath,target,image.absolutePath,stop.absolutePath,done.absolutePath,ready.absolutePath,"/proc/$pid/stat",start,oldRo)
        val process=NativeProcesses.startWithErrorFile(
            ProcessBuilder("su","-c","sh "+args.joinToString(" ",transform=NativeToolCommands::quote)),
            File(context.cacheDir,"native-media-last-error.txt"))
        child=process;process.outputStream.close()
        val end=System.currentTimeMillis()+4000
        while(NativeProcesses.isAlive(process) && ready.readText().trim()!="ready" && System.currentTimeMillis()<end) Thread.sleep(30)
        if(ready.readText().trim()!="ready") {
            stop.writeText("stop")
            if(NativeProcesses.waitFor(process,5,TimeUnit.SECONDS) && done.readText().trim() in setOf("detached","external_change")) {
                child=null;files.forEach { it.delete() };files=emptyList();stopFile=null;doneFile=null
            }
            error("The configured USB LUN did not accept the image; check USB Arsenal and Eject before retrying")
        }
        active=true;message="Read-only disk image attached"
        Thread {
            process.waitFor()
            if(generation==epoch) { active=false;message=if(done.readText().trim()=="detach_failed") "USB LUN did not detach; inspect USB Arsenal" else "Native image detached" }
        }.apply { isDaemon=true;start() }
    }
    fun detach():JSONObject {
        epoch++;preparing=false;runCatching { input?.close() };input=null
        synchronized(lock) {
            stopFile?.writeText("stop")
            child?.let { process ->
                check(NativeProcesses.waitFor(process,5,TimeUnit.SECONDS)) { "Native media has not confirmed detach" }
                check(doneFile?.readText()?.trim() in setOf("detached","external_change")) { "USB LUN did not confirm detach; inspect NetHunter USB Arsenal" }
            }
            active=false;child=null;stopFile=null;doneFile=null
            files.forEach { it.delete() };files=emptyList();message="Native image ejected"
        }
        return status()
    }
}
