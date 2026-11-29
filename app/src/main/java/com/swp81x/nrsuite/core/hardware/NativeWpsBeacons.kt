package com.swp81x.nrsuite.core.hardware

data class NativeWpsBeacon(val ap:NativeMonitorObservation,val wps:Boolean,val lock:Boolean?,val version:Int=0,val methods:Int=0,val registrar:Boolean=false,val security:String="PROTECTED")

object NativeWpsBeacons {
    fun parse(bytes:ByteArray):NativeWpsBeacon? {
        val ap=NativeMonitorFrames.parse(bytes)?.takeIf { it.kind=="ap" } ?: return null
        fun u(i:Int)=bytes[i].toInt() and 255
        fun be(i:Int)=(u(i) shl 8) or u(i+1)
        val radio=u(2) or (u(3) shl 8)
        if(bytes.size<radio+36) return null
        var pos=radio+36
        var wps=false;var locked:Boolean?=null;var version=0;var methods=0;var registrar=false
        var rsnPresent=false;var wpaPresent=false;var rsn:Set<Int>?=null;var wpa:Set<Int>?=null
        var advertisedChannel=0
        while(pos+2<=bytes.size) {
            val id=u(pos);val len=u(pos+1);pos+=2
            if(pos+len>bytes.size) break
            if(id in setOf(3,61) && len>=1 && u(pos) in 1..196) advertisedChannel=u(pos)
            if(id==48) {
                rsnPresent=true
                rsn=NativeWifiSecurity.akmSuites(bytes.copyOfRange(pos,pos+len),true)
            }
            if(id==221 && len>=4 && bytes.copyOfRange(pos,pos+4).contentEquals(byteArrayOf(0,0x50,0xf2.toByte(),1))) {
                wpaPresent=true
                wpa=NativeWifiSecurity.akmSuites(bytes.copyOfRange(pos+4,pos+len),false)
            }
            if(id==221 && len>=4 && bytes.copyOfRange(pos,pos+4).contentEquals(byteArrayOf(0,0x50,0xf2.toByte(),4))) {
                wps=true;var at=pos+4;val end=pos+len
                while(at+4<=end) {
                    val attr=be(at);val size=be(at+2);at+=4
                    if(at+size>end) { locked=null;break }
                    when {
                        attr==0x1057 && size==1 -> locked=u(at)!=0
                        attr==0x104a && size==1 -> version=u(at)
                        attr==0x1008 && size==2 -> methods=be(at)
                        attr==0x1041 && size==1 -> registrar=u(at)!=0
                    }
                    at+=size
                }
            }
            pos+=len
        }
        val selected=if(ap.channel<=0 && advertisedChannel>0) ap.copy(channel=advertisedChannel) else ap
        val privacy=(u(radio+34) or (u(radio+35) shl 8)) and 0x10!=0
        return NativeWpsBeacon(selected,wps,locked,version,methods,registrar,
            NativeWifiSecurity.label(rsn,wpa,rsnPresent,wpaPresent,privacy))
    }
}
