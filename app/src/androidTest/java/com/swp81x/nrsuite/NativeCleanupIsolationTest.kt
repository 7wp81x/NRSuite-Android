package com.swp81x.nrsuite

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swp81x.nrsuite.core.protocol.*
import com.swp81x.nrsuite.core.session.NrSession
import com.swp81x.nrsuite.core.usb.NrTransport
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Production ViewModel/session regression fixtures. No USB device or radio is used. */
@RunWith(AndroidJUnit4::class)
class NativeCleanupIsolationTest {
    private class Endpoint : NrTransport {
        override var isOpen=false
        val commands=LinkedBlockingQueue<String>()
        @Volatile var stopResponsePending=false
        @Volatile var closedBeforeStopResponse=false
        private val incoming=LinkedBlockingQueue<ByteArray>()
        private val decoder=FrameDecoder()
        private var rest=byteArrayOf()
        override fun open() { isOpen=true }
        override fun read(buffer:ByteArray,timeoutMs:Int):Int {
            if(rest.isEmpty()) rest=incoming.poll(timeoutMs.toLong(),TimeUnit.MILLISECONDS) ?: return 0
            val n=minOf(buffer.size,rest.size);rest.copyInto(buffer,endIndex=n);rest=rest.copyOfRange(n,rest.size);return n
        }
        override fun write(data:ByteArray,timeoutMs:Int) {
            check(isOpen) { "Endpoint closed before native Stop write" }
            for(frame in decoder.feed(data)) if(frame.type==FrameType.COMMAND) {
                val name=JSONObject(frame.payloadAsString).getString("cmd")
                commands.add(name)
                if(name=="STOP_ALL") { stopResponsePending=true;Thread.sleep(200) }
                val result=JSONObject().put("ok",true)
                if(name=="STATUS") result.put("chip","ESP32-S3").put("fw","3.2.0").put("device_id","simulated-endpoint").put("transport","usb").put("proto",1).put("proto_minor",2)
                incoming.put(FrameCodec.encode(FrameType.RESPONSE,frame.id,result.toString().toByteArray()))
                if(name=="STOP_ALL") stopResponsePending=false
            }
        }
        override fun close() { if(stopResponsePending) closedBeforeStopResponse=true;isOpen=false }
    }
    private suspend fun fixture(block:suspend (MainViewModel,NrSession,Endpoint,NrSession,Endpoint)->Unit) {
        val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val vm=withContext(Dispatchers.Main) { MainViewModel(app) }
        val io=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val phone=Endpoint();val esp=Endpoint()
        val origin=NrSession(phone,io);val replacement=NrSession(esp,io)
        try {
            origin.connect();replacement.connect();phone.commands.clear();esp.commands.clear()
            withContext(Dispatchers.Main) { vm._phoneMode.value=true;vm.phoneSession=origin }
            block(vm,origin,phone,replacement,esp)
        } finally {
            vm.scope.cancel();origin.disconnect();replacement.disconnect();io.cancel()
        }
    }
    private suspend fun watchdog(method:String,stage:String) = fixture { vm,origin,phone,replacement,esp ->
        withContext(Dispatchers.Main) {
            vm._wpsPixieLive.value=WpsPixieLiveUiState(running=true,runId="isolation",stage=stage)
            Class.forName("com.swp81x.nrsuite.MainViewModelWpsPixieLiveKt")
                .getDeclaredMethod(method,MainViewModel::class.java,String::class.java).apply { isAccessible=true }
                .invoke(null,vm,"isolation")
            // Replace the selected session before the delayed production callback executes.
            vm.phoneSession=replacement
            assertSame(replacement,vm.session)
        }
        withTimeout(19000) { while(!phone.commands.contains("WPS_PIXIE_STOP")) delay(50) }
        assertEquals(listOf("WPS_PIXIE_STOP"),phone.commands.toList())
        assertTrue("Phone watchdog wrote to replacement ESP endpoint",esp.commands.isEmpty())
    }
    @Test fun prepareWatchdogKeepsOriginatingPhone():Unit=runBlocking { watchdog("armWpsPixiePrepareWatchdog","prepare") }
    @Test fun m1WatchdogKeepsOriginatingPhone():Unit=runBlocking { watchdog("armWpsPixieM1Watchdog","identity") }
    @Test fun inactiveHandshakeStopKeepsOriginatingPhone():Unit=runBlocking {
        fixture { vm,origin,phone,replacement,esp ->
            withContext(Dispatchers.Main) {
                vm.autoHandshake.nativeSession=origin
                vm.autoHandshake.job=Job().apply { complete() }
                vm.autoHandshake.activePcapJob=Job()
                vm.phoneSession=replacement
                vm.stopAutoHandshakeImpl()
            }
            withTimeout(3000) { while(!phone.commands.contains("STOP_SNIFF")) delay(30) }
            assertTrue("Handshake fallback wrote to ESP",esp.commands.isEmpty())
        }
    }
    @Test fun delayedHandshakeStopKeepsOriginatingPhone():Unit=runBlocking {
        fixture { vm,origin,phone,replacement,esp ->
            withContext(Dispatchers.Main) {
                vm.autoHandshake.nativeSession=origin
                vm.autoHandshake.job=Job()
                vm.autoHandshake.activePcapJob=Job()
                vm.stopAutoHandshakeImpl()
                vm.phoneSession=replacement
            }
            withTimeout(9000) { while(!phone.commands.contains("STOP_SNIFF")) delay(50) }
            assertTrue("Handshake watchdog wrote to ESP",esp.commands.isEmpty())
        }
    }
    @Test fun oldHandshakeWatchdogCannotStopNewRun():Unit=runBlocking {
        fixture { vm,origin,phone,replacement,esp ->
            withContext(Dispatchers.Main) {
                vm.autoHandshake.nativeSession=origin
                vm.autoHandshake.job=Job()
                vm.autoHandshake.activePcapJob=Job()
                vm.stopAutoHandshakeImpl()
                vm.autoHandshake.job=Job()
                vm.phoneSession=replacement
            }
            delay(6800)
            assertTrue("Stale watchdog stopped origin during a newer run",phone.commands.isEmpty())
            assertTrue("Stale watchdog stopped replacement ESP",esp.commands.isEmpty())
            assertNotNull(vm.autoHandshake.activePcapJob)
        }
    }
    @Test fun switchingToUsbCancelsPhoneWorkWithoutEspStop():Unit=runBlocking {
        fixture { vm,origin,phone,_,esp ->
            lateinit var prepare:Job;lateinit var identity:Job;lateinit var live:Job;lateinit var worker:Job
            withContext(Dispatchers.Main) {
                prepare=Job();identity=Job();live=Job();worker=Job()
                vm.wpsPixiePrepareWatchdogJob=prepare;vm.wpsPixieM1WatchdogJob=identity;vm.wpsPixieLiveJob=live
                vm._wpsPixieLive.value=WpsPixieLiveUiState(scanning=true,running=true,stage="prepare")
                vm.autoHandshake.nativeSession=origin;vm.autoHandshake.job=worker
                vm.useUsbHardware()
                assertFalse(vm.phoneMode.value);assertNull(vm.phoneSession)
                assertFalse(vm._wpsPixieLive.value.running)
                assertFalse(vm._wpsPixieLive.value.scanning)
            }
            withTimeout(3000) { while(!phone.commands.contains("STOP_ALL")) delay(30) }
            assertTrue(prepare.isCancelled);assertTrue(identity.isCancelled);assertTrue(live.isCancelled);assertTrue(worker.isCancelled)
            withTimeout(3000) { while(phone.isOpen) delay(20) }
            assertFalse("Transport closed before its Stop response",phone.closedBeforeStopResponse)
            assertTrue(esp.commands.isEmpty())
        }
    }
}
