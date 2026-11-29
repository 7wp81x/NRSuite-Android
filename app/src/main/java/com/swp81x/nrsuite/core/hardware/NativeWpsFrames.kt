package com.swp81x.nrsuite.core.hardware

data class NativeWpsFrame(val bssid:String,val client:String,val channel:Int,val rssi:Int,val messageType:Int,val stage:String)

/** Passive WSC classification only. Key material, PINs and message payloads are discarded. */
object NativeWpsFrames {
    fun parse(data:ByteArray):NativeWpsFrame? {
        fun u(i:Int)=data[i].toInt() and 255
        fun le(i:Int)=u(i) or (u(i+1) shl 8)
        fun be(i:Int)=(u(i) shl 8) or u(i+1)
        if(data.size<8 || u(0)!=0) return null
        val radio=le(2);if(radio<8 || radio+24>data.size) return null
        val fc=le(radio)
        if(fc and 0x0c!=8 || fc and 0x4400!=0 || le(radio+22) and 15!=0) return null
        val ds=(fc ushr 8) and 3;if(ds !in 1..2) return null
        val subtype=(fc ushr 4) and 15
        val header=24+(if(subtype and 8!=0) 2 else 0)+(if(subtype and 8!=0 && fc and 0x8000!=0) 4 else 0)
        val llc=radio+header
        if(llc+12>data.size || !data.copyOfRange(llc,llc+8).contentEquals(byteArrayOf(0xaa.toByte(),0xaa.toByte(),3,0,0,0,0x88.toByte(),0x8e.toByte()))) return null
        val eapol=llc+8;if(u(eapol+1)!=0) return null
        val end=eapol+4+be(eapol+2)
        val eap=eapol+4
        if(end>data.size || eap+5>end || u(eap) !in 1..2) return null
        val eapEnd=eap+be(eap+2)
        if(eapEnd>end || eapEnd<eap+5) return null
        val type=u(eap+4)
        var message=0;var stage="Identity"
        if(type==1) {
            val identity=data.copyOfRange(eap+5,eapEnd).toString(Charsets.US_ASCII)
            if(!identity.startsWith("WFA-SimpleConfig-")) return null
        } else {
            if(type!=254 || eap+14>eapEnd || !data.copyOfRange(eap+5,eap+12).contentEquals(byteArrayOf(0,0x37,0x2a,0,0,0,1))) return null
            val opcode=u(eap+12);val flags=u(eap+13)
            if(flags and 1!=0) return null // WSC fragments need reassembly, never infer partial messages.
            if(opcode==3) { message=14;stage="NACK" }
            else {
                if(opcode!=4) return null
                var pos=eap+14
                if(flags and 2!=0) { if(pos+2>eapEnd || be(pos)!=eapEnd-pos-2) return null;pos+=2 }
                while(pos+4<=eapEnd) {
                    val attribute=be(pos);val length=be(pos+2);pos+=4
                    if(pos+length>eapEnd) return null
                    if(attribute==0x1022 && length==1) message=u(pos)
                    pos+=length
                }
                if(pos!=eapEnd) return null
                stage=when(message) { 4 -> "M1";5 -> "M2";6 -> "M2D";7 -> "M3";8 -> "M4";9 -> "M5";10 -> "M6";11 -> "M7";12 -> "M8";14 -> "NACK";else -> return null }
            }
        }
        fun mac(offset:Int)=(offset until offset+6).joinToString(":") { "%02X".format(u(radio+it)) }
        val bssid=mac(if(ds==1) 4 else 10);val client=mac(if(ds==1) 10 else 4)
        if(client.take(2).toInt(16) and 1!=0) return null
        val metadata=NativeMonitorFrames.parse(data)
        return NativeWpsFrame(bssid,client,metadata?.channel ?: 0,metadata?.rssi ?: -127,message,stage)
    }
}
