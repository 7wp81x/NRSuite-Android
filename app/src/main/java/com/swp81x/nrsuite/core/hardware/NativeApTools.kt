package com.swp81x.nrsuite.core.hardware

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Native AP services live in one private directory and one radio lease. No shared daemons are stopped. */
class NativeApTools(private val context:Context,private val root:(String)->String,
    private val kali:()->String?,private val event:(JSONObject)->Unit,private val wifi:NativeWifiAdapter?=null) {
    private val lease=NativeRadioLease(context,root,"portal",wifi=wifi)
    private val html=File(context.cacheDir,"native-portal-staging.html")
    private var directory:String?=null
    @Volatile private var id=""
    private var expected=0
    private var received=0
    private var complete=false
    @Volatile private var active=false
    var available=false;private set
    var unavailableReason="Native AP dependency discovery has not run";private set
    fun probe() {
        val path=kali()
        available=path!=null && runCatching { root("[ -x '$path/usr/sbin/hostapd' ] && [ -x '$path/usr/sbin/dnsmasq' ] && [ -x '$path/usr/sbin/ip' ] && [ -x '$path/usr/bin/python3' ] && echo ready || true").trim()=="ready" }.getOrDefault(false)
        unavailableReason=if(available) "" else "Native portals need hostapd, dnsmasq, iproute2 and Python 3 in the running NetHunter chroot."
    }
    @Synchronized fun start(args:JSONObject,cancelled:()->Boolean={false}):JSONObject {
        check(!cancelled()) { "Native AP start cancelled" }
        check(available) { unavailableReason };check(!lease.busy) { "Stop the current native portal first" }
        val path=kali() ?: error(unavailableReason)
        val ssid=args.optString("ssid").toByteArray(Charsets.UTF_8)
        require(ssid.size in 1..32) { "SSID must contain 1-32 UTF-8 bytes" }
        val channel=args.optInt("channel",1);require(channel in 1..196)
        val bssid=args.optString("bssid")
        require(bssid.isBlank() || Regex("[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}").matches(bssid))
        if(directory!=null) stop()
        val token=UUID.randomUUID().toString()
        val owned="/tmp/nrsuite-portal-$token"
        id=args.optString("native_job_id").ifBlank { token }
        directory="$path$owned"
        root("mkdir -m 700 '$path$owned'")
        val config=JSONObject().put("ssid_hex",ssid.joinToString("") { "%02x".format(it.toInt() and 255) })
            .put("channel",channel).put("bssid",bssid).put("show_notice",args.optBoolean("show_notice",true))
            .put("dns_hijack",args.optBoolean("dns_hijack",true))
        val data=Base64.getEncoder().encodeToString(config.toString().toByteArray())
        val program=context.assets.open("native-portal.py").bufferedReader().use { it.readText() }
        val ready=CountDownLatch(1);var failure:String?=null
        active=false;complete=false;expected=0;received=0
        val job=id
        try {
            val proc=lease.start(channel,"fixed",args.optString("band","2g"),250,radioKind="ap") { iface,_ ->
                "chroot ${NativeToolCommands.quote(path)} /usr/bin/python3 -u -c ${NativeToolCommands.quote(program)} ${NativeToolCommands.quote(data)} '$iface' '$owned' 2>&1"
            }
            Thread {
                try {
                    proc.inputStream.bufferedReader().useLines { lines -> lines.forEach { line ->
                        val row=runCatching { JSONObject(line) }.getOrNull() ?: return@forEach
                        if(id!=job) return@forEach
                        when(row.optString("type")) {
                            "native_portal_ready" -> { active=true;ready.countDown() }
                            "native_portal_error" -> { failure=row.optString("msg");ready.countDown() }
                            else -> event(row)
                        }
                    } }
                } catch(e:Exception) { failure=e.message }
                finally {
                    runCatching { lease.stop(proc) }.onFailure { failure=it.message }
                    if(id==job) {
                        active=false;ready.countDown()
                        event(JSONObject().put("type","native_portal_stopped").put("native_job_id",job)
                            .put("msg",failure ?: "Native portal stopped; Android Wi-Fi restored."))
                    }
                }
            }.apply { isDaemon=true;name="NRSuite-native-portal";start() }
            check(ready.await(5,TimeUnit.SECONDS) && active) { failure ?: "Native AP services did not become ready" }
            return status().put("url","http://192.168.77.1/")
        } catch(e:Exception) { stop();throw e }
    }
    @Synchronized fun resetHtml(args:JSONObject):JSONObject {
        require(active) { "Start the native portal first" }
        val size=args.optInt("size");require(size in 1..24576)
        expected=size;received=0;complete=false
        RandomAccessFile(html,"rw").use { it.setLength(0) }
        return status()
    }
    @Synchronized fun chunk(args:JSONObject):JSONObject {
        check(active && expected>0)
        val bytes=Base64.getDecoder().decode(args.getString("data"))
        val offset=args.optInt("offset",received)
        require(offset in 0..received && bytes.isNotEmpty() && offset+bytes.size<=expected)
        RandomAccessFile(html,"rw").use { file ->
            if(offset<received) {
                require(offset+bytes.size<=received) { "Overlapping HTML chunk" }
                file.seek(offset.toLong());val prior=ByteArray(bytes.size);file.readFully(prior)
                require(prior.contentEquals(bytes)) { "HTML retry content differs" }
            } else {
                file.seek(offset.toLong());file.write(bytes);received+=bytes.size
            }
        }
        if(args.optBoolean("last")) {
            check(received==expected) { "Incomplete native HTML upload" }
            val owned=directory ?: error("Portal directory is missing")
            root("cat '${html.absolutePath}' > '$owned/portal.html.next' && chmod 600 '$owned/portal.html.next' && mv '$owned/portal.html.next' '$owned/portal.html'")
            complete=true
        }
        return status()
    }
    fun status()=JSONObject().put("ok",true).put("running",active).put("html_size",received).put("html_expected",expected).put("html_complete",complete)
    @Synchronized fun stop():JSONObject {
        lease.stop();active=false
        directory?.let { owned ->
            require(Regex("/data/local/nhsystem/[A-Za-z0-9_./-]+/tmp/nrsuite-portal-[a-f0-9-]{36}").matches(owned) && !owned.contains(".."))
            root("rm -f '$owned/hostapd.conf' '$owned/leases' '$owned/portal.html' '$owned/portal.html.next'; rmdir '$owned' 2>/dev/null || true")
        }
        directory=null;html.delete()
        return status()
    }
}
