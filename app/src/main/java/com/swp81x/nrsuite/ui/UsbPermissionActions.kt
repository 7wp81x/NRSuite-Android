package com.swp81x.nrsuite.ui

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.swp81x.nrsuite.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val ACTION_USB_PERMISSION = "com.swp81x.nrsuite.USB_PERMISSION"

/**
 * Owns USB permission prompts and the permission-receiver revision counter.
 *
 * Keeping this outside [NRSuiteContent] prevents the navigation shell from
 * collecting permission/device state merely to forward it to feature routes.
 */
internal class UsbPermissionActions(
    private val context: Context,
    private val usbManager: UsbManager,
    private val viewModel: MainViewModel,
    private val scope: CoroutineScope,
) {
    var revision by mutableIntStateOf(0)
        private set

    fun hasPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    fun onPermissionBroadcast(device: UsbDevice, granted: Boolean) {
        viewModel.clearPermissionRequest(device.deviceId)
        val reallyGranted = granted || usbManager.hasPermission(device)
        viewModel.onPermissionResult(device, reallyGranted)
        revision++
    }

    fun connectOrRequestPermission(
        device: UsbDevice,
        pendingPermissionRequests: Set<Int>,
    ) {
        if (device.deviceId in pendingPermissionRequests) return
        if (usbManager.hasPermission(device)) {
            viewModel.connect(device)
        } else {
            requestPermission(device)
        }
    }

    fun requestPermission(device: UsbDevice) {
        requestWithMarker(device) { viewModel.markPermissionRequested(it) }
    }

    fun requestSerialMonitorPermission(device: UsbDevice) {
        requestWithMarker(device) { viewModel.markSerialMonitorPermissionRequested(it) }
    }

    fun requestFirmwarePermission(device: UsbDevice) {
        requestWithMarker(device) { viewModel.markFirmwarePermissionRequested(it) }
    }

    private fun requestWithMarker(
        device: UsbDevice,
        markRequested: (UsbDevice) -> Unit,
    ) {
        // FLAG_MUTABLE is required so the system can attach
        // EXTRA_DEVICE and EXTRA_PERMISSION_GRANTED to the broadcast.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
        markRequested(device)
        usbManager.requestPermission(device, pendingIntent)

        // Fallback for devices/OEMs that do not deliver the permission
        // broadcast reliably: poll hasPermission() and force a recompose.
        scope.launch {
            repeat(40) {
                delay(250)
                if (usbManager.hasPermission(device)) {
                    revision++
                    return@launch
                }
            }
        }
    }
}

@Composable
internal fun rememberUsbPermissionActions(
    context: Context,
    usbManager: UsbManager,
    viewModel: MainViewModel,
): UsbPermissionActions {
    val uiScope = rememberCoroutineScope()
    val actions = remember(context, usbManager, viewModel, uiScope) {
        UsbPermissionActions(context, usbManager, viewModel, uiScope)
    }
    val permissionReceiver = remember(actions) {
        object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                if (intent?.action != ACTION_USB_PERMISSION) return
                @Suppress("DEPRECATION")
                val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                if (device != null) {
                    actions.onPermissionBroadcast(device, granted)
                }
            }
        }
    }
    DisposableEffect(context, permissionReceiver) {
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        ContextCompat.registerReceiver(
            context,
            permissionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(permissionReceiver) }
        }
    }
    return actions
}
