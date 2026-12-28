package com.swp81x.nrsuite.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swp81x.nrsuite.core.wps.WpsLockState
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber

enum class TargetSelectionControl {
    RADIO,
    CHECKBOX,
    NONE,
}

/**
 * Compact shared scan-target row.
 *
 * The visual order is intentionally fixed across modules:
 *   SSID + WPS/WPS-lock badge + signal badge
 *   BSSID
 *   band/channel pill + security pill
 *
 * Vendor/OUI fields remain accepted for call-site compatibility but are shown
 * in [SelectedTargetInfoCard] instead of the dense list row.
 */
@Composable
fun NetworkTargetRow(
    ssid: String,
    bssid: String,
    channel: Int,
    rssi: Int,
    security: String,
    selected: Boolean,
    wps: Boolean = false,
    wpsColor: androidx.compose.ui.graphics.Color = StatusAmber,
    wpsLockState: WpsLockState? = null,
    vendor: String? = null,
    ouiWhitelisted: Boolean = false,
    ouiBlacklisted: Boolean = false,
    showSelectionIndicator: Boolean = true,
    selectionControl: TargetSelectionControl = TargetSelectionControl.NONE,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: androidx.compose.ui.graphics.Color? = null,
) {
    val selectedAccent = accentColor ?: MaterialTheme.colorScheme.primary
    val containerColor = if (selected) {
        lerp(NrSurfaceVariant, selectedAccent, 0.14f)
    } else {
        NrSurfaceVariant
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ssid.ifBlank { "(hidden)" },
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (wps || wpsLockState != null) {
                        Spacer(Modifier.width(4.dp))
                        WpsStatusBadge(
                            wps = wps,
                            wpsLockState = wpsLockState,
                            wpsColor = wpsColor,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    WifiSignalBadge(rssi = rssi)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = bssid,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    ),
                    color = NrOnSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WifiMetadataPill(channel = channel)
                    SecurityPill(security = security)
                }
            }
            if (showSelectionIndicator) {
                when (selectionControl) {
                    TargetSelectionControl.CHECKBOX -> {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (selected) {
                                Icons.Default.CheckBox
                            } else {
                                Icons.Default.CheckBoxOutlineBlank
                            },
                            contentDescription = if (selected) "Selected" else "Not selected",
                            tint = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                NrOnSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    TargetSelectionControl.RADIO -> {
                        Spacer(Modifier.width(4.dp))
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            enabled = enabled,
                        )
                    }
                    TargetSelectionControl.NONE -> Unit
                }
            }
        }
    }
}
