package com.swp81x.nrsuite

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.swp81x.nrsuite.core.protocol.*
import com.swp81x.nrsuite.core.session.*
import com.swp81x.nrsuite.core.usb.NrTransport
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Simulated ESP endpoint. Exercises the production NrSession and unchanged frame codec. */
@RunWith(AndroidJUnit4::class)
class EspSessionCompatibilityTest {
    private class Esp:NrTransport {
        override var isOpen=false
        val commands=mutableListOf<JSONObject>()
        val queue=LinkedBlockingQueue<ByteArray>()
        private val decoder=FrameDecoder()
        private var rest=byteArrayOf()
        override fun open() { isOpen=true }
        override fun read(buffer:ByteArray,timeoutMs:Int):Int {
            if(rest.isEmpty()) rest=queue.poll(timeoutMs.toLong(),TimeUnit.MILLISECONDS) ?: return 0
            val count=minOf(rest.size,buffer.size);rest.copyInto(buffer,endIndex=count);rest=rest.copyOfRange(count,rest.size);return count
        }
        override fun write(data:ByteArray,timeoutMs:Int) {
            for(frame in decoder.feed(data)) if(frame.type==FrameType.COMMAND) {
                val command=JSONObject(frame.payloadAsString);synchronized(commands) { commands+=command }
                val result=JSONObject().put("ok",true)
                if(command.optString("cmd")=="STATUS") result.put("chip","ESP32-S3").put("fw","3.2.0")
                    .put("device_id","fixture-esp").put("transport","usb").put("proto",1).put("proto_minor",2)
                queue.put(FrameCodec.encode(FrameType.RESPONSE,frame.id,result.toString().toByteArray()))
            }
        }
        override fun close() { isOpen=false }
    }
    @Test fun nativeExtensionsLeaveEspCommandPayloadsAndStatusCompatible():Unit=runBlocking {
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default);val transport=Esp();val session=NrSession(transport,scope)
        try {
            session.connect()
            val state=session.state.value as ConnectionState.Connected
            assertEquals("ESP32-S3",state.chip);assertEquals("usb",state.transport);assertTrue(state.nativeUnavailable.isEmpty())
            val requests=listOf(
                "DEAUTH" to JSONObject().put("bssid","02:00:00:00:00:01").put("client","FF:FF:FF:FF:FF:FF").put("channel",6).put("mode","burst").put("count",10).put("reason",7),
                "START_BEACON" to JSONObject().put("ssids","fixture").put("channel",6).put("interval_ms",100).put("hidden",false),
                "WPS_PIXIE_ATTEMPT" to JSONObject().put("run_id","fixture").put("capture_only",true).put("channel",6),
                "START_SNIFF" to JSONObject().put("mode","fixed").put("channel",6),
                "STOP_ALL" to JSONObject())
            for((cmd,args) in requests) {
                assertTrue(session.sendCommand(cmd,args)?.optBoolean("ok")==true)
                val recorded=synchronized(transport.commands) { transport.commands.last() }
                assertEquals(cmd,recorded.getString("cmd"))
                val transmitted=recorded.getJSONObject("args")
                assertEquals(args.toString(),transmitted.toString())
                assertFalse(transmitted.has("native_job_id"));assertFalse(recorded.has("native"))
            }
            assertEquals(listOf("PING","STATUS"),synchronized(transport.commands) { transport.commands.take(2).map { it.getString("cmd") } })
        } finally { session.disconnect();scope.cancel() }
    }
}
