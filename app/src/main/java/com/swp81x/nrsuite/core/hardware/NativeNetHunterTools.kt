package com.swp81x.nrsuite.core.hardware

import android.content.Context
import org.json.JSONObject

/** Native NetHunter execution, independent of the ESP32 command implementation. */
class NativeNetHunterTools(context:Context,private val root:(String)->String,private val event:(JSONObject)->Unit,private val wifi:NativeWifiAdapter?=null) {
    private val lease=NativeRadioLease(context,root,"wps",wifi=wifi)
    private var kali:String?=null
    val kaliRoot:String? get()=kali
    private var runId:String?=null
    @Volatile private var stopping=false
    var wpsAvailable=false;private set
    var wpsUnavailableReason="NetHunter tool discovery has not run";private set

    fun probe() {
        val path=runCatching { root("readlink -f /data/local/nhsystem/kalifs 2>/dev/null || readlink -f /data/local/nhsystem/kali-arm64 2>/dev/null || true").trim() }.getOrDefault("")
        if(!path.startsWith("/data/local/nhsystem/")||!Regex("[A-Za-z0-9_./-]+").matches(path)||path.contains("..")) {
            wpsUnavailableReason="Start the installed NetHunter Kali chroot to use native Pixie Dust.";return
        }
        kali=path
        wpsAvailable=runCatching { root("[ -x '$path/usr/bin/reaver' ] && [ -x '$path/usr/bin/pixiewps' ] && echo ready || true").trim()=="ready" }.getOrDefault(false)
        wpsUnavailableReason=if(wpsAvailable) "" else "Install reaver and pixiewps in the NetHunter chroot, then reconnect Phone mode."
    }

    @Synchronized fun startWps(args:JSONObject,cancelled:()->Boolean={false}):JSONObject {
        check(!cancelled()) { "Native WPS start cancelled" }
        if(!wpsAvailable) return failure(wpsUnavailableReason)
        if(lease.busy) return failure("The native WPS session is already running or finishing cleanup")
        val id=args.optString("run_id")
        require(Regex("[A-Za-z0-9-]{1,64}").matches(id)) { "Invalid WPS run ID" }
        val channel=args.optInt("channel")
        val target=args.optString("bssid")
        val pin=args.optString("pin")
        val captureOnly=args.optBoolean("capture_only")
        val rootPath=kali ?: return failure(wpsUnavailableReason)
        // Validate every target field before acquiring/changing the radio.
        NativeToolCommands.reaver(rootPath,"wlan0",target,channel,pin,captureOnly)
        stopping=false;runId=id
        val output=NativeReaverOutput()
        val proc=lease.start(channel,"fixed",args.optString("band","2g"),250,120) { iface,_ ->
            NativeToolCommands.reaver(rootPath,iface,target,channel,pin,captureOnly)
        }
        progress(id,"Native Reaver/Pixiewps is running. It may validate a recovered PIN to retrieve the key.")
        Thread {
            var error:String?=null
            try {
                proc.inputStream.bufferedReader().useLines { lines -> lines.forEach { line ->
                    val message=output.consume(line)
                    if(!stopping && message!=null) progress(id,message)
                    if(output.locked) lease.requestStop(proc)
                } }
            } catch(e:Exception) { error=e.message }
            finally {
                try {
                    lease.stop(proc)
                    when {
                        stopping -> event(JSONObject().put("type","wps_pixie_progress").put("run_id",id).put("stage","stopped").put("message","Native WPS stopped; Android Wi-Fi restored."))
                        output.locked -> event(JSONObject().put("type","wps_pixie_error").put("run_id",id).put("code","wps_locked").put("message","Target reports WPS lockout. Native session stopped."))
                        output.pin!=null -> event(JSONObject().put("type","wps_pixie_native_result").put("run_id",id).put("pin",output.pin).put("psk",output.psk ?: "").put("message",if(output.psk.isNullOrEmpty()) "WPS PIN recovered; no key was returned." else "WPS PIN and key recovered."))
                        else -> event(JSONObject().put("type","wps_pixie_error").put("run_id",id).put("code","native_finished").put("message",error ?: "Native Reaver/Pixiewps finished without a recovered PIN. ${lease.completionReason}"))
                    }
                } catch(e:Exception) {
                    event(JSONObject().put("type","wps_pixie_error").put("run_id",id).put("code","cleanup_failed").put("message",e.message ?: "Check radio state before retrying"))
                }
            }
        }.apply { isDaemon=true;name="NRSuite-native-wps";start() }
        return JSONObject().put("ok",true).put("native",true)
    }

    @Synchronized fun stopWps(id:String=""):JSONObject {
        if(id.isNotBlank() && id!=runId) return failure("A stale WPS stop request was ignored")
        stopping=true
        lease.stop()
        return JSONObject().put("ok",true)
    }
    fun close() { stopWps() }
    private fun progress(id:String,message:String) = event(JSONObject().put("type","wps_pixie_progress").put("run_id",id).put("stage","native").put("message",message))
    private fun failure(message:String)=JSONObject().put("ok",false).put("msg",message)
}
