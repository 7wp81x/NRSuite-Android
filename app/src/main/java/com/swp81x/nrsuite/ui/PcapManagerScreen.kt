package com.swp81x.nrsuite.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.PcapManagerEntry
import com.swp81x.nrsuite.PcapManagerUiState
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.RemoteStatusCyan
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PcapManagerRoute(
    viewModel: MainViewModel,
    onOpenCracker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.pcapManagerState.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshPcapManager() }
    PcapManagerScreen(
        state = state,
        onRefresh = viewModel::refreshPcapManager,
        onToggleSelection = viewModel::togglePcapManagerSelection,
        onClearSelection = viewModel::clearPcapManagerSelection,
        onDeleteEntries = viewModel::deletePcapManagerEntries,
        onOpen = { id ->
            if (viewModel.openPcapManagerEntryInCracker(id)) onOpenCracker()
        },
        modifier = modifier,
    )
}

@Composable
internal fun PcapManagerScreen(
    state: PcapManagerUiState,
    onRefresh: () -> Unit,
    onToggleSelection: (String, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onDeleteEntries: (Set<String>) -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var deleteTarget by remember { mutableStateOf<PcapManagerEntry?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    val selectedCount = state.selectedIds.size
    val selectedExternal = state.entries.any { it.id in state.selectedIds && it.isExternal }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "PCAP Manager",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                        Text(
                            text = "App captures + NRSuite root · ${state.entries.size} file(s)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onRefresh, enabled = !state.loading) {
                        Text("Refresh")
                    }
                }
                if (state.loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (selectedCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$selectedCount selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onClearSelection) { Text("Clear") }
                        TextButton(onClick = { confirmDeleteSelected = true }) {
                            Text("Delete selected", color = StatusRed)
                        }
                    }
                }
                state.message?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = NrOnSurfaceVariant)
                }
                state.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                }
            }
        }

        if (state.entries.isEmpty() && !state.loading) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("No PCAP files found", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Captures are scanned from app storage and the selected NRSuite capture folders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        }

        state.entries.forEach { entry ->
            var menuExpanded by remember(entry.id) { mutableStateOf(false) }
            val duplicateSource = entry.duplicateOfId?.let { id ->
                state.entries.firstOrNull { it.id == id }?.displayName
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = entry.id in state.selectedIds,
                            onCheckedChange = { checked ->
                                onToggleSelection(entry.id, checked)
                            },
                            enabled = entry.protectedByCount == 0,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = entry.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NrOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatPcapSize(entry.sizeBytes)} · " +
                                    formatPcapDate(entry.modifiedAt),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                            )
                        }
                        NetworkStatusBadge(
                            text = if (entry.readable) "${entry.handshakeCount} handshake(s)" else "Unreadable",
                            color = if (entry.readable) StatusGreen else StatusRed,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (entry.cracked) NetworkStatusBadge("Cracked", StatusGreen)
                        if (entry.usedByCount > 0) NetworkStatusBadge("Used", RemoteStatusCyan)
                        if (entry.protectedByCount > 0) {
                            NetworkStatusBadge("Protected", StatusAmber)
                        }
                        if (entry.isExternal) NetworkStatusBadge("External", StatusNeutral)
                        if (entry.duplicateOfId != null) {
                            NetworkStatusBadge("Duplicate", StatusAmber)
                        }
                    }

                    val targetLine = buildString {
                        if (entry.ssids.isNotEmpty()) append(entry.ssids.joinToString(", "))
                        if (entry.bssids.isNotEmpty()) {
                            if (isNotEmpty()) append(" · ")
                            append(entry.bssids.joinToString(", "))
                        }
                    }
                    if (targetLine.isNotBlank()) {
                        Text(
                            text = targetLine,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    entry.sha256?.let { hash ->
                        Text(
                            text = "SHA-256 ${hash.take(16)}…",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    duplicateSource?.let {
                        Text(
                            text = "Duplicate of $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                        )
                    }
                    if (entry.protectedByCount > 0) {
                        Text(
                            text = "Kept because ${entry.protectedByCount} saved session(s) reference it.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onOpen(entry.id) },
                            enabled = entry.readable && entry.uriString.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open in Cracker")
                        }
                        TextButton(
                            onClick = { sharePcapEntry(context, entry) },
                            enabled = entry.uriString.isNotBlank(),
                        ) {
                            Text("Share")
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "PCAP actions",
                                    tint = NrOnSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Delete",
                                            color = if (entry.protectedByCount > 0) {
                                                NrOnSurfaceVariant
                                            } else {
                                                StatusRed
                                            },
                                        )
                                    },
                                    enabled = entry.protectedByCount == 0,
                                    onClick = {
                                        menuExpanded = false
                                        deleteTarget = entry
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete PCAP?") },
            text = {
                Text(
                    "Delete ${entry.displayName}?" +
                        if (entry.isExternal) {
                            " This removes the actual selected SAF file, not only an app index entry."
                        } else {
                            ""
                        } +
                        if (entry.usedByCount > 0) {
                            " This file is referenced by saved session data."
                        } else {
                            ""
                        },
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteEntries(setOf(entry.id))
                    deleteTarget = null
                }) {
                    Text("Delete", color = StatusRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("Delete selected PCAPs?") },
            text = {
                Text(
                    "Delete $selectedCount selected PCAP file(s)?" +
                        if (selectedExternal) {
                            " External SAF files will be permanently removed."
                        } else {
                            ""
                        },
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteEntries(state.selectedIds)
                    confirmDeleteSelected = false
                }) {
                    Text("Delete", color = StatusRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) { Text("Cancel") }
            },
        )
    }
}

private fun sharePcapEntry(context: android.content.Context, entry: PcapManagerEntry) {
    if (entry.uriString.isBlank()) return
    val uri = Uri.parse(entry.uriString)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.tcpdump.pcap"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share ${entry.displayName}"))
}

private fun formatPcapSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatPcapDate(timestamp: Long): String {
    if (timestamp <= 0L) return "unknown date"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}
