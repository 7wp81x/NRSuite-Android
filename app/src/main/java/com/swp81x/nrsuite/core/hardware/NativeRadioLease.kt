package com.swp81x.nrsuite.core.hardware

import android.content.Context
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** One owned radio job. Stop requests are nonce-scoped files, never shared PIDs. */
class NativeRadioLease(private val context: Context, private val root: (String) -> String, private val label: String, private val ownsRadio: Boolean = true, private val wifi:NativeWifiAdapter?=null) {
    companion object { private val owner = AtomicReference<String?>(null) }
    private var token: String? = null
    private var proc: java.lang.Process? = null
    private var stopFile: File? = null
    private var doneFile: File? = null
    private var managedFiles = emptyList<File>()
    private var verify = ""
    private var wifiWasEnabled=false
    private var changesAndroidWifi=true
    var interfaceName: String? = null
        private set
    var completionReason = ""
        private set
    var exitCode: Int? = null
        private set
    val busy get() = token != null

    @Synchronized fun start(channel: Int, mode: String, band: String, intervalMs: Int,
        maximumSeconds: Int = 0, borrowedInterface: String? = null, radioKind: String = "monitor", hopChannels: List<Int>? = null, command: (String, String) -> String): java.lang.Process {
        check(!busy) { "The previous radio job has not finished cleanup" }
        require(channel in 1..196 && mode in setOf("fixed", "hop"))
        require(radioKind in setOf("monitor","ap","scan") && (radioKind=="monitor" || (ownsRadio && mode=="fixed")))
        require(band in setOf("2g", "5g", "auto", "all", "2.4", "5"))
        require(ownsRadio == (borrowedInterface == null))
        val iface = borrowedInterface ?: wifi?.device()?.name ?: NativeWifiInterfaces.managedInterface(root("iw dev"))
            ?: throw IOException("No managed Wi-Fi interface. Stop the current radio tool first.")
        require(Regex("[A-Za-z0-9_]{1,15}").matches(iface))
        if (!ownsRadio) check(root("iw dev '$iface' info").contains("type monitor")) { "The capture interface is no longer in monitor mode" }
        val driver = root("readlink -f /sys/class/net/$iface/device/driver 2>/dev/null || true").trim().substringAfterLast('/')
        val qca = driver == "icnss"
        if(qca && ownsRadio) check(root("cat /sys/module/wlan/parameters/con_mode").trim()=="0") { "Qualcomm radio is owned by another tool" }
        val oldMac=if(radioKind=="ap") root("cat /sys/class/net/$iface/address").trim() else ""
        require(oldMac.isEmpty() || Regex("[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}").matches(oldMac))
        val external=this.wifi?.usb==true
        val identity=if(external) this.wifi!!.identityCheck() else "true"
        changesAndroidWifi=!external
        val wifi = root("settings get global wifi_on").trim()=="1"
        val linkWasUp=Regex("<[^>]*\\bUP\\b[^>]*>").containsMatchIn(root("ip link show dev '$iface'"))
        val linkState=if(linkWasUp) "up" else "down"
        wifiWasEnabled=wifi
        val id = UUID.randomUUID().toString()
        if(hopChannels!=null) require(hopChannels.isNotEmpty() && hopChannels.size<=196 && hopChannels.all { it in 1..196 })
        val supported=if(external || mode=="hop" || hopChannels!=null) NativeWifiChannels.available(this.wifi?.capabilities() ?: root("iw list"),band) else emptyList()
        val hopping=if(hopChannels!=null) hopChannels.distinct().also { requested -> require(requested.all { it in supported }) { "Selected hopping channels are unavailable under the driver/regulatory settings" } } else supported
        if(external && mode=="fixed" && radioKind=="monitor") check(channel in supported) { "Selected channel is unavailable on the USB adapter" }
        if(mode=="hop") check(hopping.isNotEmpty()) { "The driver has no usable channels in the selected band" }
        val tool = command(iface,id)
        check(!ownsRadio || owner.compareAndSet(null,id)) { "Another NRSuite phone tool owns the radio" }
        token=id; interfaceName=iface
        try {
        val script=File(context.filesDir,"native-$label-$id.sh")
        val stop=File(context.filesDir,"native-$label-$id.stop")
        val done=File(context.filesDir,"native-$label-$id.done")
        val ready=File(context.filesDir,"native-$label-$id.ready")
        val pid=File(context.filesDir,"native-$label-$id.pid")
        stopFile=stop; doneFile=done; managedFiles=listOf(script,stop,done,ready,pid)
        done.writeText("pending");ready.writeText("pending");pid.writeText("")
        val appPid=Process.myPid()
        val appStart=File("/proc/$appPid/stat").readText().substringAfterLast(") ").split(' ')[19]
        val restore=(if(qca) "echo 0 > /sys/module/wlan/parameters/con_mode" else "iw dev '$iface' set type managed")+
            if(radioKind=="ap") "\nip link set '$iface' address '$oldMac'" else ""
        verify="""[ "${'$'}(settings get global wifi_on)" = "${if(wifi) 1 else 0}" ] && iw dev '$iface' info | grep -q 'type managed'"""
        if(radioKind=="ap") verify+=""" && [ "${'$'}(cat /sys/class/net/$iface/address)" = '$oldMac' ]"""
        if(qca) verify+=""" && [ "${'$'}(cat /sys/module/wlan/parameters/con_mode)" = 0 ]"""
        if(external) verify="iw dev '$iface' info | grep -q 'type managed'"
        if(external && radioKind=="ap") verify+=""" && [ "${'$'}(cat /sys/class/net/$iface/address)" = '$oldMac' ]"""
        if(external) verify+=""" && [ ${'$'}(( ${'$'}(cat /sys/class/net/$iface/flags) & 1 )) = ${if(linkWasUp) 1 else 0} ]"""
        if(ownsRadio) verify="{ $identity; } && { $verify; }"
        if(!ownsRadio) verify="true"
        val channels=hopping.joinToString(" ")
        val body="""
            #!/system/bin/sh
            set -e
            capture=''; hopper=''; reason=exited
            cleanup() {
                trap - EXIT TERM INT HUP
                set +e
                if [ -n "${'$'}hopper" ]; then kill -TERM "${'$'}hopper" 2>/dev/null; wait "${'$'}hopper" 2>/dev/null; fi
                code=0
                if [ -n "${'$'}capture" ]; then kill -TERM "${'$'}capture" 2>/dev/null; wait "${'$'}capture"; code=${'$'}?; fi
                ${if(ownsRadio) """if $identity; then
                ip link set '$iface' down 2>/dev/null
                $restore
                ip link set '$iface' ${if(external) linkState else "up"} 2>/dev/null
                ${if(external) "" else "cmd wifi set-wifi-enabled ${if(wifi) "enabled" else "disabled"} >/dev/null 2>&1"}
                fi""" else ""}
                printf 'done:%s:%s\n' "${'$'}reason" "${'$'}code" > '${done.absolutePath}'
            }
            trap cleanup EXIT
            trap 'reason=signal; cleanup; exit 0' TERM INT HUP
            echo "${'$'}${'$'}" > '${pid.absolutePath}'
            ${if(ownsRadio) """$identity || { reason=adapter_changed; exit 1; }
            ${if(external) "" else "cmd wifi set-wifi-enabled disabled >/dev/null\nsleep 1"}
            ip link set '$iface' down
            ${if(radioKind!="monitor") "" else if(qca) "echo 4 > /sys/module/wlan/parameters/con_mode\nsleep 1" else "iw dev '$iface' set type monitor"}
            ip link set '$iface' up
            ${if(radioKind=="monitor") "iw dev '$iface' set channel ${if(mode=="hop") hopping.first() else channel}" else ""}""" else ""}
            $tool &
            capture=${'$'}!
            ${if(mode=="hop") "( trap - EXIT TERM INT HUP; while kill -0 \"\$capture\" 2>/dev/null; do for ch in $channels; do { $identity; } || exit 0; iw dev '$iface' set channel \"\$ch\" 2>/dev/null || true; sleep ${intervalMs.coerceIn(100,2000)/1000.0}; done; done ) &\nhopper=\$!" else ""}
            echo ready > '${ready.absolutePath}'
            started=${'$'}(date +%s)
            while :; do
                if [ -e '${stop.absolutePath}' ]; then reason=stopped; break; fi
                if ! { $identity; }; then reason=adapter_changed; break; fi
                if [ "${'$'}(sed 's/.*) //' /proc/$appPid/stat 2>/dev/null | awk '{print ${'$'}20}')" != '$appStart' ]; then reason=app_gone; break; fi
                state=${'$'}(sed 's/.*) //' /proc/${'$'}capture/stat 2>/dev/null | cut -d ' ' -f 1)
                case "${'$'}state" in ''|Z) break;; esac
                if [ $maximumSeconds -gt 0 ] && [ ${'$'}(( ${'$'}(date +%s) - started )) -ge $maximumSeconds ]; then reason=timeout; break; fi
                sleep 0.2
            done
            cleanup
        """.trimIndent()
        script.writeText(body)
            val child=NativeProcesses.startWithErrorFile(
                ProcessBuilder("su","-c","sh '${script.absolutePath}'"),
                File(context.filesDir,"native-$label-last-error.txt"))
            proc=child
            child.outputStream.close()
            val deadline=SystemClock.elapsedRealtime()+8000
            while(ready.readText().trim()!="ready" && NativeProcesses.isAlive(child) && SystemClock.elapsedRealtime()<deadline) Thread.sleep(40)
            if(ready.readText().trim()!="ready") throw IOException("Phone radio setup failed. See native tool diagnostics.")
            return child
        } catch(e:Exception) {
            if(proc!=null) runCatching { stop() } else clear()
            throw e
        }
    }

    @Synchronized fun requestStop(expected:java.lang.Process?=null) { if(expected==null || proc===expected) stopFile?.writeText("stop") }
    @Synchronized fun stop(expected:java.lang.Process?=null) {
        if(expected!=null && proc!==expected) return
        if(!busy) return
        requestStop()
        val child=proc
        if(child!=null && !NativeProcesses.waitFor(child,6,TimeUnit.SECONDS)) throw IOException("Radio cleanup is still running; retry Stop")
        val result=doneFile?.readText()?.trim().orEmpty()
        if(!result.startsWith("done:")) throw IOException("Radio supervisor did not confirm cleanup; do not start another radio tool")
        val fields=result.split(':')
        completionReason=fields.getOrElse(1){"unknown"};exitCode=fields.getOrNull(2)?.toIntOrNull()
        root("for n in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do if $verify; then exit 0; fi; sleep 0.1; done; echo 'Android Wi-Fi restoration did not verify'; exit 1")
        if(ownsRadio && changesAndroidWifi) {
            val wifi=context.getSystemService(android.net.wifi.WifiManager::class.java)
            val wanted=if(wifiWasEnabled) android.net.wifi.WifiManager.WIFI_STATE_ENABLED else android.net.wifi.WifiManager.WIFI_STATE_DISABLED
            val deadline=SystemClock.elapsedRealtime()+5000
            while(wifi!=null && wifi.wifiState!=wanted && SystemClock.elapsedRealtime()<deadline) Thread.sleep(100)
            if(wifi!=null && wifi.wifiState!=wanted) throw IOException("Android Wi-Fi service is still restarting; retry Stop")
        }
        runCatching { child?.inputStream?.close() }
        clear()
    }
    private fun clear() {
        if(ownsRadio) owner.compareAndSet(token,null)
        token=null;proc=null;interfaceName=null
        managedFiles.forEach { it.delete() };managedFiles=emptyList();stopFile=null;doneFile=null
    }
}
