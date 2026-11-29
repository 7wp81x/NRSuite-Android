package com.swp81x.nrsuite.core.hardware

/** Pin one adapter for a session. Never fall back to another radio after unplugging. */
class NativeWifiAdapter(private val root:(String)->String, val usb:Boolean) {
    data class Device(val name:String,val phy:String,val path:String,val usb:Boolean)
    private var selected:Device?=null
    val name:String? get()=selected?.name
    fun probe() {
        val candidates=NativeWifiInterfaces.managedInterfaces(root("iw dev")).mapNotNull { inspect(it) }
            .filter { it.usb==usb }
        check(!usb || candidates.size==1) {
            if(candidates.isEmpty()) "USB Wi-Fi unavailable. Connect a USB Wi-Fi adapter through OTG and check its kernel driver/power."
            else "Multiple USB Wi-Fi adapters found. Connect only the adapter you want to use."
        }
        selected=candidates.firstOrNull()
    }
    private fun inspect(name:String):Device? {
        require(Regex("[A-Za-z0-9_]{1,15}").matches(name))
        val path=root("readlink -f /sys/class/net/$name/device 2>/dev/null || true").trim()
        val phy=root("readlink -f /sys/class/net/$name/phy80211 2>/dev/null || true").trim().substringAfterLast('/')
        if(!Regex("phy[0-9]+").matches(phy) || !path.startsWith("/sys/devices/") || !Regex("[A-Za-z0-9_./:,-]+").matches(path)) return null
        val bus=root("readlink -f /sys/class/net/$name/device/subsystem 2>/dev/null || true").trim().substringAfterLast('/')
        return Device(name,phy,path,bus=="usb")
    }
    fun device(requireManaged:Boolean=true):Device {
        val saved=selected ?: error("Selected Wi-Fi adapter unavailable. Reconnect Phone mode.")
        check(inspect(saved.name)==saved) { "Selected Wi-Fi adapter disconnected or changed. Reconnect Phone mode." }
        if(requireManaged) check(saved.name in NativeWifiInterfaces.managedInterfaces(root("iw dev"))) {
            "Selected Wi-Fi adapter is busy or no longer managed. Stop its current tool first."
        }
        return saved
    }
    fun identityCheck():String {
        val d=device(false)
        return """[ "${'$'}(readlink -f /sys/class/net/${d.name}/device)" = '${d.path}' ] && [ "${'$'}(basename "${'$'}(readlink -f /sys/class/net/${d.name}/phy80211)")" = '${d.phy}' ]"""
    }
    fun description():String {
        val d=device(false)
        val descriptors=root("""
            p='${d.path}'
            while [ -n "${'$'}p" ] && [ "${'$'}p" != / ]; do
                if [ -r "${'$'}p/idVendor" ] && [ -r "${'$'}p/idProduct" ]; then
                    for field in manufacturer product idVendor idProduct; do
                        if [ -r "${'$'}p/${'$'}field" ]; then head -c 256 "${'$'}p/${'$'}field" | tr -d '\r\n'; fi
                        printf '\n'
                    done
                    break
                fi
                p="${'$'}{p%/*}"
            done
        """.trimIndent())
        return NativeUsbWifiIdentity.describe(descriptors,d.name)
    }
    fun capabilities():String {
        val saved=device(false)
        return root("iw phy '${saved.phy}' info")
    }
}
