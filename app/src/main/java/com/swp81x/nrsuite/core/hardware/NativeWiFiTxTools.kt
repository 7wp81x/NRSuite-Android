package com.swp81x.nrsuite.core.hardware

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.UUID

/** Exact-count monitor-frame jobs, isolated from ESP command execution. */
class NativeWiFiTxTools(private val context:Context,private val root:(String)->String,
    private val kali:()->String?,private val captureInterface:(Int)->String?,private val event:(JSONObject)->Unit,private val wifi:NativeWifiAdapter?=null) {
    private val deauthLease=NativeRadioLease(context,root,"deauth",wifi=wifi)
    private val beaconLease=NativeRadioLease(context,root,"beacon",wifi=wifi)
    @Volatile private var burstLease:NativeRadioLease?=null
    private val lock=Any()
    private data class State(val id:String="",val active:Boolean=false,val sent:Int=0,val failed:Int=0,val channel:Int=1,val ssids:Int=0,val elapsed:Long=0)
    @Volatile private var deauth=State()
    @Volatile private var beacon=State()
    var available=false;private set
    var unavailableReason="Native transmitter discovery has not run";private set
    fun probe() {
        val directory=kali()
        available=directory!=null && runCatching { root("[ -x '$directory/usr/bin/python3' ] && echo ready || true").trim()=="ready" }.getOrDefault(false)
        unavailableReason=if(available) "" else "Native transmission needs Python 3 in the running NetHunter chroot."
    }
    private fun configuration(args:JSONObject,kind:String):JSONObject {
        val channel=args.optInt("channel",1);require(channel in 1..196) { "Invalid Wi-Fi channel" }
        val interval=args.optInt(if(kind=="deauth") "deauth_interval_ms" else "interval_ms",100)
        require(interval in 0..10000) { "Invalid transmit interval" }
        return JSONObject().put("mode",kind).put("channel",channel).put("interval_ms",interval).apply {
            if(kind=="deauth") {
                val bssid=args.optString("bssid");val client=args.optString("client").ifBlank { "FF:FF:FF:FF:FF:FF" }
                val pattern=Regex("[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}")
                require(pattern.matches(bssid)&&pattern.matches(client)) { "Invalid target MAC address" }
                val count=if(args.optString("mode")=="loop") 0 else args.optInt("count",1)
                require((count==0 && args.optString("mode")=="loop") || count in 1..1000000) { "Invalid frame count" }
                require(count==0 || count.toLong()*maxOf(interval,1)<=3600000) { "Native finite jobs are limited to one hour" }
                val reason=args.optInt("reason",7);require(reason in 1..65535)
                put("bssid",bssid);put("client",client);put("count",count);put("reason",reason)
            } else {
                val names=args.optString("ssids").split('\n').filter { it.isNotBlank() }
                require(names.size in 1..32 && names.all { it.toByteArray(Charsets.UTF_8).size<=32 }) { "Provide 1-32 SSIDs of at most 32 UTF-8 bytes each" }
                put("ssids",JSONArray(names));put("hidden",args.optBoolean("hidden"));put("random_bssid",args.optBoolean("random_bssid"))
            }
        }
    }
    private fun command(config:JSONObject,iface:String):String {
        val directory=kali() ?: error(unavailableReason)
        require(directory.startsWith("/data/local/nhsystem/") && Regex("[A-Za-z0-9_./-]+").matches(directory) && !directory.contains(".."))
        require(Regex("[A-Za-z0-9_]{1,15}").matches(iface))
        val program=context.assets.open("native-radio.py").bufferedReader().use { it.readText() }
        val data=Base64.getEncoder().encodeToString(config.toString().toByteArray())
        return "chroot ${NativeToolCommands.quote(directory)} /usr/bin/python3 -u -c ${NativeToolCommands.quote(program)} ${NativeToolCommands.quote(data)} ${NativeToolCommands.quote(iface)} 2>&1"
    }
    fun startDeauth(args:JSONObject,cancelled:()->Boolean={false}):JSONObject = synchronized(lock) {
        check(!cancelled()) { "Native transmit start cancelled" }
        check(available) { unavailableReason }
        val config=configuration(args,"deauth")
        val id=args.optString("native_job_id").ifBlank { UUID.randomUUID().toString() }
        require(Regex("[A-Za-z0-9-]{1,64}").matches(id))
        val proc=deauthLease.start(config.getInt("channel"),"fixed",args.optString("band","2g"),250,
            if(config.getInt("count")==0) 0 else 3600) { iface,_ -> command(config,iface) }
        synchronized(lock) { deauth=State(id,true,channel=config.getInt("channel")) }
        read(proc,deauthLease,id,"deauth")
        JSONObject().put("ok",true).put("active",true).put("native_async",true)
    }
    fun burst(args:JSONObject,cancelled:()->Boolean={false}):JSONObject {
        check(available) { unavailableReason }
        val config=configuration(args,"deauth")
        require(config.getInt("count")>0 && config.getInt("count").toLong()*config.getInt("interval_ms").coerceAtLeast(1)<=24000) { "Native bursts must finish within 24 seconds; use the Deauth tool for longer jobs" }
        val (lease,proc)=synchronized(lock) {
            check(!cancelled()) { "Native burst start cancelled" }
            val borrowed=captureInterface(config.getInt("channel"))
            val owned=NativeRadioLease(context,root,"burst",ownsRadio=borrowed==null,wifi=wifi)
            burstLease=owned
            val child=owned.start(config.getInt("channel"),"fixed",args.optString("band","2g"),250,26,borrowedInterface=borrowed) { iface,_ -> command(config,iface) }
            owned to child
        }
        var sent=0;var failed=0;var error:String?=null
        try {
            proc.inputStream.bufferedReader().useLines { lines -> lines.forEach { line ->
                runCatching { JSONObject(line) }.getOrNull()?.let { row ->
                    sent=row.optInt("sent",sent);failed=row.optInt("failed",failed)
                    if(!row.isNull("error")) error=row.optString("error").takeIf { it.isNotBlank() }
                }
            } }
        } finally { lease.stop(proc);if(burstLease===lease) burstLease=null }
        return JSONObject().put("ok",error==null).put("sent_frames",sent).put("failed_frames",failed).put("msg",error ?: "")
    }
    fun startBeacon(args:JSONObject,cancelled:()->Boolean={false}):JSONObject = synchronized(lock) {
        check(!cancelled()) { "Native beacon start cancelled" }
        check(available) { unavailableReason }
        val config=configuration(args,"beacon")
        val id=args.optString("native_job_id").ifBlank { UUID.randomUUID().toString() }
        require(Regex("[A-Za-z0-9-]{1,64}").matches(id))
        val proc=beaconLease.start(config.getInt("channel"),"fixed",args.optString("band","2g"),250) { iface,_ -> command(config,iface) }
        synchronized(lock) { beacon=State(id,true,channel=config.getInt("channel"),ssids=config.getJSONArray("ssids").length()) }
        read(proc,beaconLease,id,"beacon")
        beaconStatus().put("ok",true)
    }
    private fun read(proc:java.lang.Process,lease:NativeRadioLease,id:String,kind:String) {
        Thread {
            var error:String?=null
            var readFailure=false
            try {
                proc.inputStream.bufferedReader().useLines { lines -> lines.forEach { line ->
                    runCatching { JSONObject(line) }.getOrNull()?.let { row ->
                        if(!row.isNull("error")) error=row.optString("error").takeIf { it.isNotBlank() }
                        val state=synchronized(lock) {
                            val old=if(kind=="deauth") deauth else beacon
                            if(old.id!=id) null else old.copy(sent=row.optInt("sent",old.sent),failed=row.optInt("failed",old.failed),elapsed=row.optLong("elapsed_ms",old.elapsed)).also { if(kind=="deauth") deauth=it else beacon=it }
                        }
                        if(kind=="deauth" && state!=null) emitDeauth(state,"running",error)
                    }
                } }
            } catch(e:Exception) { if(error==null) { error=e.message;readFailure=true } }
            finally {
                try { lease.stop(proc);if(readFailure && lease.completionReason=="stopped") error=null;if(lease.completionReason=="timeout") error="Native radio job reached its time limit" } catch(e:Exception) { error=e.message }
                val state=synchronized(lock) {
                    val old=if(kind=="deauth") deauth else beacon
                    if(old.id!=id) null else old.copy(active=false).also { if(kind=="deauth") deauth=it else beacon=it }
                }
                if(state!=null) {
                    if(kind=="deauth") emitDeauth(state,if(error==null) "finished" else "error",error)
                    else event(JSONObject().put("type","native_beacon_stopped").put("native_job_id",id).put("sent",state.sent).put("msg",error ?: "Native beacon job stopped and Wi-Fi restored."))
                }
            }
        }.apply { isDaemon=true;name="NRSuite-native-$kind";start() }
    }
    private fun emitDeauth(state:State,status:String,error:String?)=event(JSONObject().put("type","deauth_stats").put("native_job_id",state.id)
        .put("sent_frames",state.sent).put("failed_frames",state.failed).put("elapsed_ms",state.elapsed).put("channel",state.channel)
        .put("pps",if(state.elapsed>0) state.sent*1000.0/state.elapsed else 0.0).put("status",status).put("msg",error ?: "").put("mode","native"))
    fun stopDeauth():JSONObject = synchronized(lock) { burstLease?.stop();deauthLease.stop();JSONObject().put("ok",true).put("sent_frames",deauth.sent).put("failed_frames",deauth.failed) }
    fun stopBorrowed() { synchronized(lock) { burstLease }?.stop() }
    fun stopBeacon():JSONObject = synchronized(lock) { beaconLease.stop();beaconStatus().put("ok",true) }
    fun beaconStatus():JSONObject { val s=beacon;return JSONObject().put("ok",true).put("active",s.active).put("sent",s.sent).put("ssids",s.ssids).put("channel",s.channel) }
    fun close() { stopBorrowed();stopDeauth();stopBeacon() }
}
