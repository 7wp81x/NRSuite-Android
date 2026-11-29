package com.swp81x.nrsuite.core.hardware

/** Display reported USB descriptors. A shared VID/PID does not identify a retail model. */
object NativeUsbWifiIdentity {
    fun describe(descriptors:String,iface:String):String {
        require(Regex("[A-Za-z0-9_]{1,15}").matches(iface))
        val fields=descriptors.lineSequence().take(4).toList()
        fun field(index:Int)=fields.getOrElse(index) { "" }.filterNot { it.isISOControl() }.trim().take(80)
        val maker=field(0);val product=field(1)
        val title=when {
            product.isBlank() -> maker.ifBlank { "USB Wi-Fi adapter" }
            maker.isBlank() || product.startsWith(maker,ignoreCase=true) -> product
            else -> "$maker $product"
        }
        val vendor=field(2).lowercase();val id=field(3).lowercase()
        val usbId=if(Regex("[0-9a-f]{4}").matches(vendor) && Regex("[0-9a-f]{4}").matches(id)) "$vendor:$id" else ""
        return listOf(title,usbId,iface).filter { it.isNotBlank() }.joinToString(" · ")
    }
}
