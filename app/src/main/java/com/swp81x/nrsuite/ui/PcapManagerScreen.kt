package com.swp81x.nrsuite.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.PcapManagerEntry
import com.swp81x.nrsuite.PcapManagerSourceFilter
import com.swp81x.nrsuite.PcapManagerStatusFilter
import com.swp81x.nrsuite.PcapManagerUiState
import com.swp81x.nrsuite.filterPcapManagerEntries
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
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
    onOpenCredentials: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.pcapManagerState.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshPcapManager() }
    LaunchedEffect(state.deleteFeedback?.token) {
        val feedback = state.deleteFeedback ?: return@LaunchedEffect
        Toast.makeText(
            context,
            feedback.message,
            if (feedback.hasFailure) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
        ).show()
        viewModel.clearPcapManagerDeleteFeedback()
    }
    PcapManagerScreen(
        state = state,
        onRefresh = viewModel::refreshPcapManager,
        onToggleSelection = viewModel::togglePcapManagerSelection,
        onClearSelection = viewModel::clearPcapManagerSelection,
        onDeleteEntries = viewModel::deletePcapManagerEntries,
        onOpen = { id, openCredentials ->
            if (openCredentials) {
                onOpenCredentials()
            } else if (viewModel.openPcapManagerEntryInCracker(id)) {
                onOpenCracker()
            }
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
    onOpen: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var sourceFilter by rememberSaveable { mutableStateOf(PcapManagerSourceFilter.ALL) }
    var statusFilter by rememberSaveable { mutableStateOf(PcapManagerStatusFilter.ALL) }
    var summaryExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedEntryIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var deleteTarget by remember { mutableStateOf<PcapManagerEntry?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    val filteredEntries = remember(state.entries, query, sourceFilter, statusFilter) {
        filterPcapManagerEntries(
            entries = state.entries,
            query = query,
            sourceFilter = sourceFilter,
            statusFilter = statusFilter,
        )
    }
    val selectedCount = state.selectedIds.size
    val hiddenSelectedCount =
        (state.selectedIds - filteredEntries.map { it.id }.toSet()).size
    val selectedExternal = state.entries.any { it.id in state.selectedIds && it.isExternal }
    val crackedCount = state.entries.count { it.cracked }
    val usedCount = state.entries.count { it.usedByCount > 0 }
    val duplicateCount = state.entries.count { it.duplicateOfId != null }
    val protectedCount = state.entries.count { it.protectedByCount > 0 }
    val externalCount = state.entries.count { it.isExternal }
    val activeFilterLabels = buildList {
        if (sourceFilter != PcapManagerSourceFilter.ALL) add(sourceFilter.label)
        if (statusFilter != PcapManagerStatusFilter.ALL) add(statusFilter.label)
    }
    val activeFilterSummary = activeFilterLabels.joinToString(" · ")

    fun clearFilters() {
        sourceFilter = PcapManagerSourceFilter.ALL
        statusFilter = PcapManagerStatusFilter.ALL
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(24.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "PCAP Manager",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                        Text(
                            text = "App captures · NRSuite root · " +
                                pcapFileCountLabel(state.entries.size),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onRefresh, enabled = !state.loading) {
                        Text("Refresh")
                    }
                    IconButton(onClick = { summaryExpanded = !summaryExpanded }) {
                        Icon(
                            imageVector = if (summaryExpanded) {
                                Icons.Default.ExpandLess
                            } else {
                                Icons.Default.ExpandMore
                            },
                            contentDescription = if (summaryExpanded) {
                                "Hide summary and filters"
                            } else {
                                "Show summary and filters"
                            },
                            tint = NrOnSurfaceVariant,
                        )
                    }
                }

                if (state.loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            "Search captures…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = if (query.isNotBlank()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${filteredEntries.size} of ${state.entries.size} shown" +
                            if (activeFilterSummary.isNotBlank()) {
                                " · $activeFilterSummary"
                            } else {
                                ""
                            } +
                            if (hiddenSelectedCount > 0) {
                                " · $hiddenSelectedCount selected hidden"
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!summaryExpanded && activeFilterLabels.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                focusManager.clearFocus()
                                clearFilters()
                            },
                        ) {
                            Text("Clear filters")
                        }
                    }
                }

                if (selectedCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$selectedCount selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onClearSelection) { Text("Clear") }
                        TextButton(onClick = { confirmDeleteSelected = true }) {
                            Text("Delete selected", color = StatusRed)
                        }
                    }
                }

                if (summaryExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PcapSummaryPill(
                            label = pcapFileCountLabel(state.entries.size),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (externalCount > 0) {
                            PcapSummaryPill(
                                label = "$externalCount external",
                                color = RemoteStatusCyan,
                            )
                        }
                        PcapSummaryPill(label = "$crackedCount cracked", color = StatusGreen)
                        PcapSummaryPill(label = "$duplicateCount duplicates", color = StatusAmber)
                        PcapSummaryPill(label = "$protectedCount protected", color = StatusAmber)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NrFilterChip(
                            selected = sourceFilter == PcapManagerSourceFilter.ALL &&
                                statusFilter == PcapManagerStatusFilter.ALL,
                            onClick = {
                                focusManager.clearFocus()
                                clearFilters()
                            },
                            label = "All",
                        )
                        NrFilterChip(
                            selected = sourceFilter == PcapManagerSourceFilter.APP_LOCAL,
                            onClick = {
                                focusManager.clearFocus()
                                sourceFilter =
                                    if (sourceFilter == PcapManagerSourceFilter.APP_LOCAL) {
                                        PcapManagerSourceFilter.ALL
                                    } else {
                                        PcapManagerSourceFilter.APP_LOCAL
                                    }
                            },
                            label = "App-local",
                        )
                        NrFilterChip(
                            selected = sourceFilter == PcapManagerSourceFilter.EXTERNAL,
                            onClick = {
                                focusManager.clearFocus()
                                sourceFilter =
                                    if (sourceFilter == PcapManagerSourceFilter.EXTERNAL) {
                                        PcapManagerSourceFilter.ALL
                                    } else {
                                        PcapManagerSourceFilter.EXTERNAL
                                    }
                            },
                            label = "External",
                        )
                        NrFilterChip(
                            selected = statusFilter == PcapManagerStatusFilter.CRACKED,
                            onClick = {
                                focusManager.clearFocus()
                                statusFilter =
                                    if (statusFilter == PcapManagerStatusFilter.CRACKED) {
                                        PcapManagerStatusFilter.ALL
                                    } else {
                                        PcapManagerStatusFilter.CRACKED
                                    }
                            },
                            label = "Cracked ($crackedCount)",
                        )
                        NrFilterChip(
                            selected = statusFilter == PcapManagerStatusFilter.USED,
                            onClick = {
                                focusManager.clearFocus()
                                statusFilter =
                                    if (statusFilter == PcapManagerStatusFilter.USED) {
                                        PcapManagerStatusFilter.ALL
                                    } else {
                                        PcapManagerStatusFilter.USED
                                    }
                            },
                            label = "Used ($usedCount)",
                        )
                        NrFilterChip(
                            selected = statusFilter == PcapManagerStatusFilter.PROTECTED,
                            onClick = {
                                focusManager.clearFocus()
                                statusFilter =
                                    if (statusFilter == PcapManagerStatusFilter.PROTECTED) {
                                        PcapManagerStatusFilter.ALL
                                    } else {
                                        PcapManagerStatusFilter.PROTECTED
                                    }
                            },
                            label = "Protected ($protectedCount)",
                        )
                        NrFilterChip(
                            selected = statusFilter == PcapManagerStatusFilter.DUPLICATE,
                            onClick = {
                                focusManager.clearFocus()
                                statusFilter =
                                    if (statusFilter == PcapManagerStatusFilter.DUPLICATE) {
                                        PcapManagerStatusFilter.ALL
                                    } else {
                                        PcapManagerStatusFilter.DUPLICATE
                                    }
                            },
                            label = "Duplicates ($duplicateCount)",
                        )
                        NrFilterChip(
                            selected = statusFilter == PcapManagerStatusFilter.UNREADABLE,
                            onClick = {
                                focusManager.clearFocus()
                                statusFilter =
                                    if (statusFilter == PcapManagerStatusFilter.UNREADABLE) {
                                        PcapManagerStatusFilter.ALL
                                    } else {
                                        PcapManagerStatusFilter.UNREADABLE
                                    }
                            },
                            label = "Unreadable",
                        )
                    }

                    state.message?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }

                state.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (state.entries.isEmpty() && !state.loading) {
                item {
                    PcapEmptyCard(
                        title = "No PCAP files found",
                        body = "Captures are scanned from app storage and the selected NRSuite capture folders.",
                    )
                }
            } else if (filteredEntries.isEmpty()) {
                item {
                    PcapEmptyCard(
                        title = "No captures match this search",
                        body = "Clear the search or status/source filters to show the full inventory.",
                        action = {
                            TextButton(onClick = {
                                query = ""
                                clearFilters()
                            }) {
                                Text("Clear search and filters")
                            }
                        },
                    )
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    val duplicateSource = entry.duplicateOfId?.let { id ->
                        state.entries.firstOrNull { it.id == id }?.displayName
                    }
                    PcapEntryCard(
                        entry = entry,
                        selected = entry.id in state.selectedIds,
                        expanded = entry.id in expandedEntryIds,
                        duplicateSource = duplicateSource,
                        onToggleExpanded = {
                            expandedEntryIds = if (entry.id in expandedEntryIds) {
                                expandedEntryIds - entry.id
                            } else {
                                expandedEntryIds + entry.id
                            }
                        },
                        onToggleSelection = { checked -> onToggleSelection(entry.id, checked) },
                        onOpen = { onOpen(entry.id, entry.credentialSessionId != null) },
                        onShare = { sharePcapEntry(context, entry) },
                        onDelete = { deleteTarget = entry },
                    )
                }
            }
        }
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
                        if (hiddenSelectedCount > 0) {
                            " $hiddenSelectedCount selected file(s) are currently hidden by filters but will also be deleted."
                        } else {
                            ""
                        } +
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

@Composable
private fun PcapSummaryPill(label: String, color: Color) {
    Row(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PcapEmptyCard(
    title: String,
    body: String,
    action: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = NrOnSurfaceVariant,
            )
            action?.invoke()
        }
    }
}

@Composable
private fun PcapEntryCard(
    entry: PcapManagerEntry,
    selected: Boolean,
    expanded: Boolean,
    duplicateSource: String?,
    onToggleExpanded: () -> Unit,
    onToggleSelection: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val credentialAvailable = entry.credentialSessionId != null
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = onToggleSelection,
                    enabled = entry.protectedByCount == 0,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                        maxLines = 2,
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
                if (entry.protectedByCount > 0) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Protected from deletion",
                        tint = StatusAmber,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(16.dp),
                    )
                }
                IconButton(onClick = onToggleExpanded) {
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = if (expanded) {
                            "Collapse PCAP details"
                        } else {
                            "Expand PCAP details"
                        },
                        tint = NrOnSurfaceVariant,
                    )
                }
            }

            NrAnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .background(NrSurfaceVariant, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        NetworkStatusBadge(
                            text = if (entry.readable) {
                                handshakeCountLabel(entry.handshakeCount)
                            } else {
                                "Unreadable"
                            },
                            color = if (entry.readable) StatusGreen else StatusRed,
                        )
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

                    if (entry.handshakeTargets.isNotEmpty()) {
                        Text(
                            text = "Handshake targets · ${entry.handshakeTargets.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurfaceVariant,
                        )
                        entry.handshakeTargets.forEach { target ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = target.ssid.ifBlank { "(hidden SSID)" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NrOnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = target.bssid,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = NrOnSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                if (target.captureCount > 1) {
                                    NetworkStatusBadge(
                                        text = "${target.captureCount} captures",
                                        color = StatusNeutral,
                                    )
                                }
                            }
                        }
                    } else {
                        if (entry.ssids.isNotEmpty()) {
                            Text(
                                text = "SSIDs · ${entry.ssids.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (entry.bssids.isNotEmpty()) {
                            Text(
                                text = "BSSIDs · ${entry.bssids.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    entry.sha256?.let { hash ->
                        Text(
                            text = "SHA-256 · ${hash.take(24)}…",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    duplicateSource?.let {
                        Text(
                            text = "Duplicate of $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (entry.protectedByCount > 0) {
                        Text(
                            text = "Deletion disabled: ${entry.protectedByCount} saved session(s) " +
                                "reference this capture.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                        )
                    }

                    OutlinedButton(
                        onClick = onOpen,
                        enabled = if (credentialAvailable) {
                            true
                        } else {
                            entry.readable && entry.uriString.isNotBlank()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = if (credentialAvailable) {
                                "Open Credentials"
                            } else {
                                "Open in Cracker"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(
                            onClick = onShare,
                            enabled = entry.uriString.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text("Share", maxLines = 1)
                        }
                        TextButton(
                            onClick = onDelete,
                            enabled = entry.protectedByCount == 0,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text(
                                "Delete",
                                color = if (entry.protectedByCount > 0) {
                                    NrOnSurfaceVariant
                                } else {
                                    StatusRed
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun sharePcapEntry(context: Context, entry: PcapManagerEntry) {
    if (entry.uriString.isBlank()) return
    val uri = Uri.parse(entry.uriString)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.tcpdump.pcap"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share ${entry.displayName}"))
}

private fun pcapFileCountLabel(count: Int): String =
    if (count == 1) "1 file" else "$count files"

private fun handshakeCountLabel(count: Int): String =
    if (count == 1) "1 handshake" else "$count handshakes"

private fun formatPcapSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatPcapDate(timestamp: Long): String {
    if (timestamp <= 0L) return "unknown date"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}
