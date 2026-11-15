package com.swp81x.nrsuite.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.ui.RemoteStatusKind
import com.swp81x.nrsuite.ui.RemoteStatusUi
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.RemoteStatusCyan
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral

@Composable
fun WebModeStatusCard(
    status: RemoteStatusUi,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(status.kind) {
        expanded = status.kind != RemoteStatusKind.READY
    }
    val statusColor = when (status.kind) {
        RemoteStatusKind.READY -> RemoteStatusCyan
        RemoteStatusKind.CHECKING -> StatusAmber
        RemoteStatusKind.ATTENTION -> StatusAmber
        RemoteStatusKind.HIDDEN -> StatusNeutral
    }
    val statusText = when (status.kind) {
        RemoteStatusKind.READY -> "API ready"
        RemoteStatusKind.CHECKING -> "Checking API…"
        RemoteStatusKind.ATTENTION -> "Remote attention"
        RemoteStatusKind.HIDDEN -> if (status.usbWebModeActive) {
            "Web Mode active over USB"
        } else {
            "Web Mode inactive"
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, NrOutline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(statusColor, CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Web Mode Status",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    StatusIndicator(label = statusText, color = statusColor)
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse Web Mode status" else "Expand Web Mode Status",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (expanded) {
                NrAnimatedVisibility(visible = true) {
                    Spacer(Modifier.height(10.dp))
                    if (status.activeDeviceId.isNullOrBlank()) {
                        Text(
                            text = "Pair an NRSuite device over USB to configure a persistent API key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Active target: ${status.activeDeviceId}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    if (status.detail.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = status.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { status.onCheck?.invoke() },
                        enabled = status.canCheck && status.kind != RemoteStatusKind.CHECKING,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (status.kind == RemoteStatusKind.CHECKING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check API")
                        }
                    }
                    if (status.canStopUsb) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { status.onStopUsb?.invoke() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop USB Web Mode")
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
                            Text("Stop Remote Web Mode")
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = when {
                            status.canStopUsb && status.canStopRemote ->
                                "USB and a separate remote target are both active. Choose the target to stop."
                            status.canStopUsb ->
                                "USB device owns Web Mode. Stopping restores local radio modules."
                            status.canStopRemote ->
                                "Remote stop uses the most recently verified API target."
                            else ->
                                "Stop is available only for an active USB Web Mode device or a recently verified remote API."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }
    }
}
