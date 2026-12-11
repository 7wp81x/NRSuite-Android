package com.swp81x.nrsuite.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.categoryColor
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber

@Composable
fun AdvancedPortalOptions(
    firmwareNoticeEnabled: Boolean,
    onFirmwareNoticeEnabledChange: (Boolean) -> Unit,
    dnsHijackEnabled: Boolean,
    onDnsHijackEnabledChange: (Boolean) -> Unit,
    controlsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val accent = categoryColor("WiFi Attacks")
    val summary = buildString {
        append("Firmware notice ")
        append(if (firmwareNoticeEnabled) "on" else "off")
        append(" · Custom DNS ")
        append(if (dnsHijackEnabled) "on" else "off")
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Advanced portal options",
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) {
                    "Collapse advanced portal options"
                } else {
                    "Expand advanced portal options"
                },
                tint = accent,
            )
        }
        NrAnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!controlsEnabled) {
                    Text(
                        text = "Stop the portal to change these options.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber,
                    )
                }
                PortalFirmwareNoticeToggle(
                    enabled = firmwareNoticeEnabled,
                    onEnabledChange = onFirmwareNoticeEnabledChange,
                    controlEnabled = controlsEnabled,
                )
                PortalDnsHijackToggle(
                    enabled = dnsHijackEnabled,
                    onEnabledChange = onDnsHijackEnabledChange,
                    controlEnabled = controlsEnabled,
                )
            }
        }
    }
}
