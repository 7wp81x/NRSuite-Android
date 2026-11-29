package com.swp81x.nrsuite.core.hardware

import android.content.Context
import java.io.DataInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Drains the capture stream through Stop so tcpdump can flush before radio restoration. */
class NativeCapture(context: Context, root: (String) -> String,
    private val packet: (ByteArray) -> Unit, private val stopped: (String) -> Unit, wifi:NativeWifiAdapter?=null) {
    private val lease=NativeRadioLease(context,root,"capture",wifi=wifi)
    @Volatile var active=false
        private set
    @Volatile private var generation=0
    private var captureChannel=0
    private var captureMode=""
    @Synchronized fun injectionInterface(channel:Int):String? {
        if(!active) return null
        check(captureMode=="fixed" && captureChannel==channel) { "Concurrent native injection needs a fixed capture on the same channel" }
        return lease.interfaceName
    }
    @Synchronized fun start(channel:Int,mode:String,band:String,interval:Int,filter:String?,eapol:Boolean,hopChannels:List<Int>?=null,cancelled:()->Boolean={false}) {
        check(!cancelled()) { "Native capture start cancelled" }
        val bpf=listOfNotNull(
            filter?.takeIf { Regex("[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}").matches(it) }?.let { "wlan host $it" },
            if(eapol) "ether proto 0x888e" else null).joinToString(" and ")
        val proc=lease.start(channel,mode,band,interval,hopChannels=hopChannels) { iface,_ ->
            "tcpdump -i '$iface' -y IEEE802_11_RADIO -U -s 4096 -w - "+if(bpf.isBlank()) "" else "'$bpf'"
        }
        val input=DataInputStream(proc.inputStream)
        try {
            val deadline=System.currentTimeMillis()+4000
            while(input.available()<24 && NativeProcesses.isAlive(proc) && System.currentTimeMillis()<deadline) Thread.sleep(40)
            if(input.available()<24) throw IOException("Driver did not start a radiotap capture")
            val global=ByteArray(24).also { input.readFully(it) }
            val order=when {
                global.take(4).toByteArray().contentEquals(byteArrayOf(0xd4.toByte(),0xc3.toByte(),0xb2.toByte(),0xa1.toByte())) -> ByteOrder.LITTLE_ENDIAN
                global.take(4).toByteArray().contentEquals(byteArrayOf(0xa1.toByte(),0xb2.toByte(),0xc3.toByte(),0xd4.toByte())) -> ByteOrder.BIG_ENDIAN
                else -> throw IOException("Unexpected tcpdump format")
            }
            if(ByteBuffer.wrap(global).order(order).getInt(20)!=127) throw IOException("Driver did not provide radiotap Wi-Fi frames")
            captureChannel=channel;captureMode=mode
            active=true
            val owner=++generation
            Thread {
                var failure="Phone capture ended"
                try {
                    while(true) {
                        val header=ByteArray(16).also { input.readFully(it) }
                        val length=ByteBuffer.wrap(header).order(order).getInt(8)
                        if(length !in 1..4096) throw IOException("Invalid packet size")
                        val data=ByteArray(length).also { input.readFully(it) }
                        if(active && generation==owner) packet(data)
                    }
                } catch(e:Exception) { failure=e.message ?: failure }
                finally {
                    synchronized(this@NativeCapture) {
                        if(generation==owner) {
                            val unexpected=active
                            runCatching { stop() }
                            if(unexpected) stopped(failure)
                        }
                    }
                }
            }.apply { isDaemon=true;name="NRSuite-phone-capture";start() }
        } catch(e:Exception) {
            Thread { runCatching { val bytes=ByteArray(4096);while(input.read(bytes)>=0) { } } }.apply { isDaemon=true;start() }
            lease.stop()
            throw e
        }
    }
    @Synchronized fun stop() {
        generation++
        active=false
        lease.stop()
    }
}
