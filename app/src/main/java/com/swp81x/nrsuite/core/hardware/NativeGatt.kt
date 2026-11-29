package com.swp81x.nrsuite.core.hardware

import android.bluetooth.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

/** Enumerates service/characteristic metadata. Does not pair or write attributes. */
class NativeGatt(private val context: Context, private val event: (JSONObject) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var connection: BluetoothGatt? = null
    private var generation = 0
    private var timeout: Runnable? = null

    @Suppress("MissingPermission") @Synchronized fun start(address: String,cancelled:()->Boolean={false}) {
        check(!cancelled()) { "Native GATT start cancelled" }
        require(BluetoothAdapter.checkBluetoothAddress(address)) { "Invalid Bluetooth address" }
        stop()
        val owner = generation
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: error("Bluetooth adapter unavailable")
        check(adapter.isEnabled) { "Turn on Bluetooth first" }
        fun emitStatus(value: String, message: String = "") = event(JSONObject().put("type", "ble_profile")
            .put("status", value).put("msg", message))
        val listener = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                synchronized(this@NativeGatt) {
                    if (generation != owner) { runCatching { gatt.close() }; return }
                    if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) {
                        emitStatus("failed", "GATT connection closed, status $status")
                        stop()
                    } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                        emitStatus("connected")
                        if (!gatt.discoverServices()) { emitStatus("failed", "Service discovery could not start"); stop() }
                    }
                }
            }
            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                synchronized(this@NativeGatt) {
                    if (generation != owner) return
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        var emitted=0
                        val partial=gatt.services.size>16 || gatt.services.take(16).sumOf { it.characteristics.size }>192
                        gatt.services.take(16).forEach { service ->
                            event(JSONObject().put("type", "ble_service").put("service_uuid", service.uuid.toString()))
                            service.characteristics.take((192-emitted).coerceAtLeast(0)).forEach { characteristic ->
                                emitted++
                                val flags = characteristic.properties
                                event(JSONObject().put("type", "ble_characteristic")
                                    .put("service_uuid", service.uuid.toString()).put("uuid", characteristic.uuid.toString())
                                    .put("properties", JSONObject()
                                        .put("read", flags and BluetoothGattCharacteristic.PROPERTY_READ != 0)
                                        .put("write", flags and BluetoothGattCharacteristic.PROPERTY_WRITE != 0)
                                        .put("write_nr", flags and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)
                                        .put("notify", flags and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                                        .put("indicate", flags and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0)))
                            }
                        }
                        emitStatus("done",if(partial) "Metadata capped at 16 services / 192 characteristics" else "")
                    } else emitStatus("failed", "Service discovery failed, status $status")
                    stop()
                }
            }
        }
        connection = adapter.getRemoteDevice(address).connectGatt(context, false, listener, BluetoothDevice.TRANSPORT_LE)
            ?: error("GATT connection could not start")
        timeout = Runnable {
            synchronized(this) {
                if (generation == owner) { emitStatus("failed", "GATT profile timed out"); stop() }
            }
        }.also { handler.postDelayed(it, 20000) }
    }

    @Suppress("MissingPermission") @Synchronized fun stop() {
        generation++
        timeout?.let { handler.removeCallbacks(it) }
        timeout = null
        connection?.let { gatt -> runCatching { gatt.disconnect() }; runCatching { gatt.close() } }
        connection = null
    }
}
