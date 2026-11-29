package com.swp81x.nrsuite.core.hardware

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.nfc.tech.NfcA
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Android NFC reader route. No PN532/GPIO commands or tag writes. */
class NativeNfcReader(context:Context,private val event:(JSONObject)->Unit) {
    companion object {
        private var host=WeakReference<Activity>(null)
        private val owner=AtomicReference<NativeNfcReader?>(null)
        fun attach(activity:Activity) { host=WeakReference(activity) }
        fun detach(activity:Activity) {
            if(host.get()===activity) { owner.get()?.stop();host.clear() }
        }
    }
    private val adapter=NfcAdapter.getDefaultAdapter(context)
    private val handler=Handler(Looper.getMainLooper())
    @Volatile private var active=false
    private var activity=WeakReference<Activity>(null)
    val available get()=adapter!=null
    fun status()=JSONObject().put("ok",true).put("configured",available).put("connected",adapter?.isEnabled==true)
        .put("scanning",active).put("interface","android_nfc").put("msg",when {
            adapter==null -> "This phone does not expose an NFC adapter."
            !adapter.isEnabled -> "Enable NFC in Android settings."
            active -> "Phone NFC reader active. Present a supported tag."
            else -> "Phone NFC reader ready."
        })
    fun start(cancelled:()->Boolean={false}):JSONObject {
        check(!cancelled()) { "Native NFC start cancelled" }
        check(adapter?.isEnabled==true) { "Enable the phone NFC adapter in Android settings." }
        if(active) return status()
        val target=host.get() ?: error("Keep NRSuite in the foreground to read NFC tags.")
        check(owner.compareAndSet(null,this)) { "Another native NFC reader is active" }
        try {
            activity=WeakReference(target);active=true
            onMain {
                check(active && !cancelled()) { "Native NFC start cancelled" }
                check(!target.isFinishing && !target.isDestroyed) { "NFC activity is no longer available" }
                adapter!!.enableReaderMode(target,{ tag ->
                    if(active) {
                        val a=runCatching { NfcA.get(tag) }.getOrNull()
                        fun hex(bytes:ByteArray)=bytes.joinToString("") { "%02X".format(it.toInt() and 255) }
                        event(JSONObject().put("type","rfid_tag").put("uid",hex(tag.id ?: byteArrayOf()))
                            .put("atqa",a?.atqa?.let(::hex) ?: "").put("sak",a?.sak?.toInt()?.let { "%02X".format(it and 255) } ?: "")
                            .put("tag_type",tag.techList.joinToString(", ") { it.substringAfterLast('.') })
                            .put("read_only",true).put("timestamp_ms",android.os.SystemClock.elapsedRealtime()))
                    }
                },NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or
                    NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_NFC_BARCODE or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,null)
            }
            return status()
        } catch(e:Exception) { stop();throw e }
    }
    fun stop():JSONObject {
        active=false
        activity.get()?.let { target -> onMain { adapter?.disableReaderMode(target) } }
        activity.clear();owner.compareAndSet(this,null)
        return status().also { event(JSONObject(it.toString()).put("type","rfid_status")) }
    }
    private fun onMain(block:()->Unit) {
        if(Looper.myLooper()==Looper.getMainLooper()) { block();return }
        val done=CountDownLatch(1);var failure:Throwable?=null
        handler.post { try { block() } catch(e:Throwable) { failure=e } finally { done.countDown() } }
        check(done.await(3,TimeUnit.SECONDS)) { "NFC UI request timed out" }
        failure?.let { throw it }
    }
}
