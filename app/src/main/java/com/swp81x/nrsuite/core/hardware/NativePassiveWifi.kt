package com.swp81x.nrsuite.core.hardware

import android.content.Context
import org.json.JSONObject

/** Passive tools share capture ownership, but never share a firmware transport. */
class NativePassiveWifi(context:Context,root:(String)->String,private val event:(JSONObject)->Unit,wifi:NativeWifiAdapter?=null) {
    @Volatile private var mode=""
    private var fixed=false
    private var channel=0
    private val hidden=linkedSetOf<String>()
    private data class WpsSession(val id:Long,val first:Long,var last:Long,var frames:Int=0,val seen:MutableSet<String> = mutableSetOf())
    private val sessions=linkedMapOf<String,WpsSession>()
    private var nextId=System.currentTimeMillis()
    private var targets=emptySet<String>()
    private val lockRows=java.util.concurrent.ConcurrentHashMap<String,String>()
    private var includeNonWps=false
    private val capture=NativeCapture(context,root,::packet, { message ->
        val ended=mode;mode=""
        event(JSONObject().put("type","native_passive_stopped").put("tool",ended).put("msg",message))
    },wifi)
    @Synchronized fun start(tool:String,args:JSONObject,cancelled:()->Boolean={false}):JSONObject {
        check(!cancelled()) { "Native monitor start cancelled" }
        check(mode.isEmpty()) { "Stop the active native monitor before starting another" }
        require(tool in setOf("client","hidden","detector","wps","lock_scan"))
        val selected=args.optJSONArray("channels")?.let { array -> (0 until array.length()).map { array.getInt(it).also { n -> require(n in 1..196) } }.distinct() }
        targets=args.optJSONArray("targets")?.let { array -> (0 until array.length()).map { array.getString(it).uppercase().also { mac -> require(Regex("[0-9A-F]{2}(:[0-9A-F]{2}){5}").matches(mac)) } }.toSet() } ?: emptySet()
        mode=tool;fixed=args.optString("mode","fixed")=="fixed";channel=args.optInt("channel",selected?.firstOrNull() ?: if(args.optString("band")=="5g") 36 else 1);hidden.clear();sessions.clear();lockRows.clear();includeNonWps=args.optBoolean("include_non_wps")
        try {
            capture.start(channel,if(fixed) "fixed" else "hop",args.optString("band","2g"),args.optInt("interval_ms",300),
                args.optString("bssid").takeIf { it.isNotBlank() },false,selected,cancelled)
        } catch(e:Exception) { mode="";throw e }
        return JSONObject().put("ok",true).put("channel",channel)
    }
    @Synchronized fun stop():JSONObject { mode="";capture.stop();return JSONObject().put("ok",true) }
    fun scanLocks(args:JSONObject,cancelled:()->Boolean={false}):JSONObject {
        start("lock_scan",JSONObject(args.toString()).put("mode","hop").put("interval_ms",150),cancelled)
        try {
            val end=android.os.SystemClock.elapsedRealtime()+8000
            while(mode=="lock_scan" && android.os.SystemClock.elapsedRealtime()<end) Thread.sleep(50)
            return JSONObject().put("ok",true).put("count",lockRows.size)
        } finally { stop() }
    }
    private fun packet(bytes:ByteArray) {
        val tool=mode;if(tool.isEmpty()) return
        if(tool=="wps" || tool=="lock_scan") {
            beacon(bytes,tool=="lock_scan")
            if(tool=="wps") wps(bytes)
            return
        }
        val row=NativeMonitorFrames.parse(bytes) ?: return
        val frequencyChannel=row.channel.takeIf { it>0 } ?: if(fixed) channel else 0
        fun base(type:String)=JSONObject().put("type",type).put("bssid",row.bssid).put("client",row.client)
            .put("channel",frequencyChannel).put("rssi",row.rssi).put("ssid",row.ssid ?: "")
        when(tool) {
            "detector" -> if(row.kind=="deauth") event(base("deauth_detected").put("source",row.source).put("reason",row.reason))
            "client" -> if(row.kind in setOf("probe","association","data") && unicast(row.client))
                event(base("client_detected").put("subtype",if(row.kind=="probe") "probe_request" else row.kind))
            "hidden" -> when {
                row.kind=="ap" && row.ssid.isNullOrEmpty() -> {
                    if(hidden.size<512) hidden.add(row.bssid)
                    event(base("hidden_ap"))
                }
                row.kind=="probe" && !row.ssid.isNullOrEmpty() -> event(base("hidden_ssid_candidate"))
                row.kind in setOf("ap","association") && row.bssid in hidden && !row.ssid.isNullOrEmpty() ->
                    event(base("hidden_ssid_resolved").put("subtype",row.subtype))
            }
        }
    }
    private fun beacon(bytes:ByteArray,scan:Boolean) {
        val row=NativeWpsBeacons.parse(bytes) ?: return
        if(!row.wps && (!scan || !includeNonWps)) return
        if(targets.isNotEmpty() && row.ap.bssid !in targets) return
        if(lockRows.size>=512 && !lockRows.containsKey(row.ap.bssid)) return
        val signature="${row.wps}:${row.lock}:${row.version}:${row.methods}:${row.registrar}:${row.security}:${row.ap.channel}:${row.ap.ssid}"
        if(lockRows.put(row.ap.bssid,signature)==signature) return
        event(JSONObject().put("type",if(scan) "wps_lock_ap" else "wps_ap_lock_state").put("bssid",row.ap.bssid)
            .put("ssid",row.ap.ssid ?: "").put("rssi",row.ap.rssi).put("channel",row.ap.channel)
            .put("wps",row.wps).put("wps_parsed",row.wps).put("lock_reported",row.lock!=null)
            .put("ap_setup_locked",row.lock ?: false).put("wps_version",row.version).put("config_methods",row.methods)
            .put("selected_registrar",row.registrar).put("security",row.security).put("last_seen_ms",System.currentTimeMillis()))
    }
    private fun wps(bytes:ByteArray) {
        val row=NativeWpsFrames.parse(bytes) ?: return
        if(targets.isNotEmpty() && row.bssid !in targets) return
        val now=android.os.SystemClock.elapsedRealtime()
        val key=row.bssid+row.client
        val existing=sessions[key]
        val started=existing==null || now-existing.last>10000
        if(started) {
            if(sessions.size>=512) sessions.remove(sessions.keys.first())
            sessions[key]=WpsSession(++nextId,now,now)
        }
        val state=sessions.getValue(key);state.last=now;state.frames++;state.seen+=row.stage
        val json=JSONObject().put("type","wps_attempt_session").put("session_id",state.id).put("bssid",row.bssid).put("client",row.client)
            .put("channel",row.channel.takeIf { it>0 } ?: if(fixed) channel else 0).put("rssi",row.rssi).put("stage",row.stage)
            .put("message_type",row.messageType).put("frames",state.frames).put("state",if(started) "started" else "updated")
            .put("first_seen_ms",state.first).put("last_seen_ms",now).put("duration_ms",now-state.first)
            .put("m2d_seen","M2D" in state.seen).put("nack_seen","NACK" in state.seen)
        for(n in 1..8) json.put("m${n}_seen","M$n" in state.seen)
        event(json)
    }
    private fun unicast(mac:String)=mac.take(2).toIntOrNull(16)?.let { it and 1==0 && mac!="00:00:00:00:00:00" }==true
}
