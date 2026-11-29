package com.swp81x.nrsuite.core.hardware

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Android Bluetooth HID Device profile. Classic HID, explicitly named as such in phone mode. */
@RequiresApi(Build.VERSION_CODES.P)
@SuppressLint("MissingPermission")
class NativeBluetoothHid(private val context:Context) {
    private val adapter=context.getSystemService(BluetoothManager::class.java)?.adapter
    private val callbacks=Executors.newSingleThreadExecutor()
    private val reports=Any()
    @Volatile private var profile:BluetoothHidDevice?=null
    @Volatile private var device:BluetoothDevice?=null
    @Volatile private var active=false
    @Volatile private var closed=false
    @Volatile private var epoch=0
    @Volatile private var registrationGeneration=0
    private var modifiers=0
    private val keys=linkedSetOf<Int>()
    private var buttons=0
    private val listener=object:BluetoothProfile.ServiceListener {
        override fun onServiceConnected(id:Int,proxy:BluetoothProfile) {
            if(closed) adapter?.closeProfileProxy(id,proxy) else profile=proxy as? BluetoothHidDevice
        }
        override fun onServiceDisconnected(id:Int) { profile=null;device=null;active=false;epoch++;registrationGeneration++ }
    }
    fun probe():Boolean {
        if(adapter?.isEnabled!=true) return false
        return runCatching {
            check(adapter!!.getProfileProxy(context,listener,BluetoothProfile.HID_DEVICE))
            val end=System.currentTimeMillis()+1500
            while(profile==null && System.currentTimeMillis()<end) Thread.sleep(30)
            profile!=null
        }.getOrDefault(false)
    }
    @Synchronized fun start(name:String,cancelled:()->Boolean={false}):JSONObject {
        check(!cancelled()) { "Native HID start cancelled" }
        check(!closed && adapter?.isEnabled==true) { "Enable Bluetooth and allow Nearby devices permission." }
        if(active) return status()
        val proxy=profile ?: error("Android Bluetooth HID profile unavailable. Reconnect Phone mode with Bluetooth enabled.")
        val ready=CountDownLatch(1);var registered=false;val generation=++registrationGeneration
        val callback=object:BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(pluggedDevice:BluetoothDevice?,registeredNow:Boolean) {
                if(generation!=registrationGeneration) return
                registered=registeredNow;active=registeredNow
                device=if(registeredNow) pluggedDevice else null
                if(!registeredNow) epoch++
                ready.countDown()
            }
            override fun onConnectionStateChanged(peer:BluetoothDevice,state:Int) {
                if(generation!=registrationGeneration) return
                if(state==BluetoothProfile.STATE_CONNECTED) device=peer
                else if(device?.address==peer.address && state==BluetoothProfile.STATE_DISCONNECTED) { device=null;epoch++;synchronized(reports) { keys.clear();modifiers=0;buttons=0 } }
            }
            override fun onGetReport(peer:BluetoothDevice,type:Byte,id:Byte,bufferSize:Int) {
                if(generation!=registrationGeneration) return
                synchronized(reports) { proxy.replyReport(peer,type,id,if(id.toInt()==1) keyboard() else byteArrayOf(buttons.toByte(),0,0,0)) }
            }
        }
        val descriptor=hex("05010906a1018501050719e029e71500250175019508810295017508810195067508150025650507190029658100c005010902a10185020901a1000509190129031500250195037501810295017505810105010930093109381581257f750895038106c0c0")
        check(proxy.registerApp(BluetoothHidDeviceAppSdpSettings(name.take(50),"NRSuite phone keyboard and mouse","NRSuite",0xc0.toByte(),descriptor),null,null,callbacks,callback)) { "Android refused HID registration" }
        if(!ready.await(3,TimeUnit.SECONDS) || !registered) { proxy.unregisterApp();error("Android did not activate the HID device profile") }
        return status().put("msg","Android Bluetooth HID active. Pair this phone from your host's Bluetooth settings. This route uses Classic HID.")
    }
    fun status()=JSONObject().put("ok",true).put("active",active).put("advertising",active && device==null)
        .put("connected",device!=null).put("linked",device!=null).put("peer",device?.address ?: "").put("native_profile","classic_hid")
    private fun keyboard()=ByteArray(8).apply { this[0]=modifiers.toByte();keys.take(6).forEachIndexed { i,key -> this[i+2]=key.toByte() } }
    private fun report(id:Int,bytes:ByteArray) {
        check(active) { "Start native Bluetooth HID first" }
        val peer=device ?: error("Pair and connect a HID host first")
        check(profile?.sendReport(peer,id,bytes)==true) { "Android rejected the HID report" }
    }
    fun key(name:String,down:Boolean):JSONObject=synchronized(reports) {
        val key=NativeHidKeys.key(name)
        if(key.modifier!=0) modifiers=if(down) modifiers or key.modifier else modifiers and key.modifier.inv()
        if(key.usage!=0) {
            if(down) { check(keys.size<6 || key.usage in keys);keys.add(key.usage) } else keys.remove(key.usage)
        }
        report(1,keyboard());JSONObject().put("ok",true)
    }
    fun tap(chord:String):JSONObject=synchronized(reports) {
        val saved=keys.toSet();val old=modifiers
        val chordKeys=NativeHidKeys.chord(chord)
        try {
            chordKeys.forEach { modifiers=modifiers or it.modifier;if(it.usage!=0) keys.add(it.usage) }
            check(keys.size<=6);report(1,keyboard());Thread.sleep(15)
        } finally { keys.clear();keys.addAll(saved);modifiers=old;runCatching { report(1,keyboard()) } }
        JSONObject().put("ok",true)
    }
    fun text(value:String):JSONObject {
        require(value.length<=2048)
        val prepared=value.replace("\r\n","\n").map(NativeHidKeys::character);val generation=epoch
        for(key in prepared) synchronized(reports) {
            check(generation==epoch) { "Native HID session changed" }
            val saved=keys.toSet();val old=modifiers
            try { modifiers=modifiers or key.modifier;keys.add(key.usage);report(1,keyboard());Thread.sleep(10) }
            finally { keys.clear();keys.addAll(saved);modifiers=old;runCatching { report(1,keyboard()) } }
        }
        return JSONObject().put("ok",true)
    }
    fun mouse(command:String,args:JSONObject):JSONObject=synchronized(reports) {
        var x=0;var y=0;var wheel=0
        when(command) {
            "BLE_MOUSE_MOVE" -> { x=args.optInt("dx").coerceIn(-127,127);y=args.optInt("dy").coerceIn(-127,127) }
            "BLE_MOUSE_SCROLL" -> wheel=args.optInt("wheel").coerceIn(-127,127)
            "BLE_MOUSE_BUTTON" -> {
                val mask=when(args.optString("button").lowercase()) { "left" -> 1;"right" -> 2;"middle" -> 4;else -> error("Unknown mouse button") }
                buttons=if(args.optBoolean("down")) buttons or mask else buttons and mask.inv()
            }
            "BLE_MOUSE_RELEASE" -> buttons=0
        }
        report(2,byteArrayOf(buttons.toByte(),x.toByte(),y.toByte(),wheel.toByte()));JSONObject().put("ok",true)
    }
    fun script(value:String):JSONObject {
        val steps=NativeHidScript.parse(value);val generation=epoch
        for(step in steps) {
            check(generation==epoch && active) { "Native HID session stopped" }
            if(step.keys.isNotEmpty()) synchronized(reports) {
                check(generation==epoch && active)
                val old=modifiers;val saved=keys.toSet()
                try {
                    step.keys.forEach { modifiers=modifiers or it.modifier;if(it.usage!=0) keys.add(it.usage) }
                    check(keys.size<=6);report(1,keyboard())
                    Thread.sleep(10)
                } finally { modifiers=old;keys.clear();keys.addAll(saved);runCatching { report(1,keyboard()) } }
            }
            var remaining=step.delayMs
            while(remaining>0) { check(generation==epoch && active);val delay=minOf(remaining,25);Thread.sleep(delay.toLong());remaining-=delay }
        }
        return JSONObject().put("ok",true).put("lines",value.lines().size)
    }
    fun release():JSONObject=synchronized(reports) {
        keys.clear();modifiers=0;buttons=0
        if(active && device!=null) { runCatching { report(1,keyboard()) };runCatching { report(2,ByteArray(4)) } }
        JSONObject().put("ok",true)
    }
    @Synchronized fun stop():JSONObject { epoch++;registrationGeneration++;release();profile?.unregisterApp();active=false;device=null;return status() }
    fun close() { stop();closed=true;profile?.let { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE,it) };profile=null;callbacks.shutdownNow() }
    private fun hex(value:String)=value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
