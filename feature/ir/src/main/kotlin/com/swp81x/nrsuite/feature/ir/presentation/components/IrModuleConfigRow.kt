package com.swp81x.nrsuite.feature.ir.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import com.swp81x.nrsuite.ui.components.NrQuietButton
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant

@Composable
fun IrModuleConfigRow(
    txLabel: String,
    rxLabel: String,
    backend: IrTransmitBackend,
    remoteIrReady: Boolean,
    onSelectBackend: (IrTransmitBackend) -> Unit,
    onOpenConfig: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
    ) {
        IrBackendDropdownChip(
            label = txLabel,
            backend = backend,
            remoteIrReady = remoteIrReady,
            onSelectBackend = onSelectBackend,
        )
        IrStatusChip(rxLabel)
        Spacer(Modifier.weight(1f))
        NrQuietButton(
            text = "IR Config",
            onClick = onOpenConfig,
            leadingIcon = Icons.Default.Tune,
            leadingIconTint = null,
            compact = true,
        )
    }
}

@Composable
private fun IrBackendDropdownChip(
    label: String,
    backend: IrTransmitBackend,
    remoteIrReady: Boolean,
    onSelectBackend: (IrTransmitBackend) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(NrSurfaceVariant)
                .clickable { expanded = true }
                .padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = NrOnSurfaceVariant,
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Change IR backend",
                tint = NrOnSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            IrTransmitBackend.entries.forEach { item ->
                val itemEnabled = item != IrTransmitBackend.REMOTE || remoteIrReady
                DropdownMenuItem(
                    enabled = itemEnabled,
                    text = {
                        Column {
                            Text(
                                text = irBackendMenuLabel(item),
                                fontWeight = if (item == backend) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                            )
                            if (item == IrTransmitBackend.REMOTE && !remoteIrReady) {
                                Text(
                                    text = "Pair a Remote Mode target and update its firmware",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NrOnSurfaceVariant,
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectBackend(item)
                    },
                )
            }
        }
    }
}

private fun irBackendMenuLabel(backend: IrTransmitBackend): String = when (backend) {
    IrTransmitBackend.AUTO -> "Auto (local)"
    IrTransmitBackend.PHONE -> "Phone IR"
    IrTransmitBackend.ESP32 -> "ESP32 IR (USB)"
    IrTransmitBackend.REMOTE -> "Remote API (ESP32)"
}

@Composable
private fun IrStatusChip(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = NrOnSurfaceVariant,
        modifier = Modifier
            .background(NrSurfaceVariant, RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    )
}
