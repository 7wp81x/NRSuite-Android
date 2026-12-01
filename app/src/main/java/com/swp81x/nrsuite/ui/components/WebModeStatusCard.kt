package com.swp81x.nrsuite.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.ui.RemoteStatusKind
import com.swp81x.nrsuite.ui.RemoteStatusUi
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.RemoteStatusCyan
import com.swp81x.nrsuite.ui.theme.StatusNeutral

@Composable
fun WebModeStatusCard(
    status: RemoteStatusUi,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val statusColor = if (status.kind == RemoteStatusKind.READY) {
        RemoteStatusCyan
    } else {
        StatusNeutral
    }
    val statusText = when (status.kind) {
        RemoteStatusKind.READY -> "Ready"
        RemoteStatusKind.CHECKING -> "Checking…"
        RemoteStatusKind.HIDDEN -> when {
            status.usbWebModeActive -> "Active · API not verified"
            !status.hasTarget -> "Not configured"
            else -> "Offline"
        }
        RemoteStatusKind.ATTENTION -> "Offline"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(
                    modifier = Modifier
                        .size(9.dp)
                        .background(statusColor, CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Remote API",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                    )
                }
                IconButton(
                    onClick = { status.onCheck?.invoke() },
                    enabled = status.canCheck && status.kind != RemoteStatusKind.CHECKING,
                ) {
                    if (status.kind == RemoteStatusKind.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Check Remote API",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (status.detail.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = status.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }

            status.activeDeviceId?.takeIf { it.isNotBlank() }?.let { deviceId ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Active device: $deviceId",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NrOnSurfaceVariant,
                )
            }

            if (status.kind == RemoteStatusKind.READY) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${status.apiUrl.ifBlank { "Remote target" }} · Uptime ${formatUptime(status.uptimeMs)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NrOnSurfaceVariant,
                )
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_WIFI_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Wi-Fi settings")
            }

            if (status.canRebootRemote && status.onRebootRemote != null) {
                Spacer(Modifier.height(10.dp))
                var confirmReboot by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { confirmReboot = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !status.rebooting,
                ) {
                    if (status.rebooting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (status.rebooting) "Rebooting device…" else "Reboot device")
                }
                if (confirmReboot) {
                    AlertDialog(
                        onDismissRequest = { confirmReboot = false },
                        title = { Text("Reboot device?") },
                        text = {
                            Text(
                                "The management AP and Remote API will disconnect. " +
                                    "The device will restart and should restore Remote Mode automatically. " +
                                    "Do not unplug the device while it restarts.",
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    confirmReboot = false
                                    status.onRebootRemote?.invoke()
                                },
                            ) { Text("Reboot") }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmReboot = false }) { Text("Cancel") }
                        },
                    )
                }
            }
            if (status.canStopUsb) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { status.onStopUsb?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop USB Remote Mode")
                }
            }
            if (status.canStopRemote) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { status.onStopRemote?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Remote API")
                }
            }
            if (status.canStopUsb && status.canStopRemote) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "USB and a separate remote target are both active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
            }
        }
    }
}

private fun formatUptime(uptimeMs: Long): String {
    if (uptimeMs <= 0L) return "—"
    val totalSeconds = uptimeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}
