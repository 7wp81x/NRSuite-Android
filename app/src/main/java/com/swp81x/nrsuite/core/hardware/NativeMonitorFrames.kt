package com.swp81x.nrsuite.core.hardware

/** Bounds-checked radiotap/802.11 observations. No raw frame or target is persisted here. */
data class NativeMonitorObservation(val kind:String,val bssid:String,val client:String,
    val ssid:String?,val channel:Int,val rssi:Int,val subtype:Int,val reason:Int=0,val source:String="")

object NativeMonitorFrames {
    fun parse(bytes:ByteArray):NativeMonitorObservation? {
        fun u(i:Int)=bytes[i].toInt() and 255
        fun le(i:Int)=u(i) or (u(i+1) shl 8)
        if(bytes.size<8 || u(0)!=0) return null
        val radio=le(2)
        if(radio !in 8..bytes.size || bytes.size-radio<24) return null
        var mapOffset=4
        var present=0
        do {
            if(mapOffset+4>radio) return null
            val bits=(0..3).fold(0) { n,j -> n or (u(mapOffset+j) shl (8*j)) }
            if(mapOffset==4) present=bits
            mapOffset+=4
        } while(bits<0 && mapOffset<radio)
        var field=mapOffset;var channel=0;var rssi=-127
        val align=intArrayOf(8,1,1,2,2,1);val size=intArrayOf(8,1,1,4,2,1)
        for(bit in 0..5) if(present and (1 shl bit)!=0) {
            field=(field+align[bit]-1)/align[bit]*align[bit]
            if(field+size[bit]>radio) return null
            if(bit==1 && u(field) and 0x40!=0) return null // bad FCS
            if(bit==3) channel=NativeWifiRow("","",le(field),0,0.0,"").channel
            if(bit==5) rssi=bytes[field].toInt()
            field+=size[bit]
        }
        val fc=le(radio);val type=(fc ushr 2) and 3;val subtype=(fc ushr 4) and 15
        if(fc and 3!=0 || fc and 0x4400!=0 || le(radio+22) and 15!=0) return null
        fun mac(offset:Int)=(offset until offset+6).joinToString(":") { "%02X".format(u(radio+it)) }
        val destination=mac(4);val source=mac(10);val bssid=mac(16)
        fun ssid(offset:Int):String? {
            var pos=radio+offset
            while(pos+2<=bytes.size) {
                val id=u(pos);val len=u(pos+1);pos+=2
                if(pos+len>bytes.size) return null
                if(id==0) {
                    if(len>32) return null
                    return bytes.copyOfRange(pos,pos+len).let { name ->
                        if(name.all { it==0.toByte() }) "" else name.toString(Charsets.UTF_8)
                    }
                }
                pos+=len
            }
            return null
        }
        return when {
            type==0 && subtype in setOf(10,12) && bytes.size>=radio+26 ->
                NativeMonitorObservation("deauth",bssid,destination,null,channel,rssi,subtype,le(radio+24),source)
            type==0 && subtype==4 -> ssid(24)?.let { NativeMonitorObservation("probe",bssid,source,it,channel,rssi,subtype) }
            type==0 && subtype in setOf(0,2) -> ssid(if(subtype==0) 28 else 34)?.let { NativeMonitorObservation("association",bssid,source,it,channel,rssi,subtype) }
            type==0 && subtype in setOf(5,8) -> ssid(36)?.let { NativeMonitorObservation("ap",bssid,source,it,channel,rssi,subtype) }
            type==2 && fc and 0x0300==0x0100 -> NativeMonitorObservation("data",destination,source,null,channel,rssi,subtype)
            type==2 && fc and 0x0300==0x0200 -> NativeMonitorObservation("data",source,destination,null,channel,rssi,subtype)
            else -> null
        }
    }
}
