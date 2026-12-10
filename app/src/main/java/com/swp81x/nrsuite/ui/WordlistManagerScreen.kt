package com.swp81x.nrsuite.ui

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.WordlistDownloadUiState
import com.swp81x.nrsuite.WordlistLibraryUiState
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.core.wordlist.WordlistDownloadSource
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun WordlistManagerScreen(
    state: WordlistLibraryUiState,
    selectedWordlistUri: String?,
    downloadState: WordlistDownloadUiState,
    downloadSources: List<WordlistDownloadSource>,
    onRefresh: () -> Unit,
    onImport: () -> Unit,
    onDownloadSource: (String) -> Unit,
    onCancelDownload: () -> Unit,
    onUseDownloaded: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onUse: (ManagedWordlist) -> Unit,
    modifier: Modifier = Modifier,
) {
    var renameTarget by remember { mutableStateOf<ManagedWordlist?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ManagedWordlist?>(null) }
    var pendingDownloadSource by remember { mutableStateOf<WordlistDownloadSource?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RoundedTabRow(
            selectedIndex = selectedTab,
            tabs = listOf(
                "Wordlists (${state.wordlists.size})",
                "Online wordlists (${downloadSources.size})",
            ),
            onSelect = { selectedTab = it },
        )

        if (selectedTab == 0) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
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
                                    text = "Wordlist Manager",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NrOnSurface,
                                )
                                Text(
                                    text = "NRSuite/Wordlists",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = NrOnSurfaceVariant,
                                )
                            }
                            TextButton(onClick = onRefresh, enabled = !state.loading) {
                                Text("Refresh")
                            }
                            OutlinedButton(onClick = onImport, enabled = !state.loading) {
                                Text("Import")
                            }
                        }
                        if (state.loading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        state.message?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                        state.error?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed,
                            )
                        }
                    }
                }

                if (!state.rootConfigured) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurface),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "NRSuite root required",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = NrOnSurface,
                            )
                            Text(
                                text = "Choose the NRSuite root directory in Settings to manage Wordlists/.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusAmber,
                            )
                        }
                    }
                } else {
                    if (state.wordlists.isEmpty() && !state.loading) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = NrSurface),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(
                                Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "No managed wordlists",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NrOnSurface,
                                )
                                Text(
                                    text = "Import a plain-text .txt, .lst, .dict, .wordlist, " +
                                        "or .wl file, or use the Online wordlists tab.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            }
                        }
                    }

                    state.wordlists.forEach { wordlist ->
                        var menuExpanded by remember(wordlist.uri) { mutableStateOf(false) }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = NrSurface),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = wordlist.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NrOnSurface,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "${formatWordlistSize(wordlist.sizeBytes)} · " +
                                            formatWordlistDate(wordlist.lastModified),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = NrOnSurfaceVariant,
                                    )
                                }
                                if (wordlist.uri == selectedWordlistUri) {
                                    NetworkStatusBadge(text = "In use", color = StatusGreen)
                                }
                                Box {
                                    IconButton(onClick = { menuExpanded = true }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "Wordlist actions",
                                            tint = NrOnSurfaceVariant,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Use in Cracker") },
                                            onClick = {
                                                menuExpanded = false
                                                onUse(wordlist)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Rename") },
                                            onClick = {
                                                menuExpanded = false
                                                renameTarget = wordlist
                                                renameText = wordlist.name
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = StatusRed) },
                                            onClick = {
                                                menuExpanded = false
                                                deleteTarget = wordlist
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
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NrSurface),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Online wordlists",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                        Text(
                            text = "Curated sources are pinned to SecLists commit " +
                                "${com.swp81x.nrsuite.core.wordlist.CuratedWordlistSources.SECLISTS_VERSION.take(12)}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                        Text(
                            text = "SecLists by Daniel Miessler and contributors · MIT License",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
                        if (!state.rootConfigured) {
                            Text(
                                text = "Choose the NRSuite root directory in Settings before downloading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusAmber,
                            )
                        }
                    }
                }

                if (downloadState.running) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NrSurface),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(
                            Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = downloadState.activeSourceName ?: "Downloading…",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = NrOnSurface,
                            )
                            val progress = downloadState.progressFraction
                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            Text(
                                text = "${formatWordlistSize(downloadState.bytesDownloaded)} / " +
                                    formatWordlistSize(downloadState.expectedBytes),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                            )
                            OutlinedButton(onClick = onCancelDownload) {
                                Text("Cancel download")
                            }
                        }
                    }
                } else {
                    downloadSources.groupBy { it.category }.forEach { (category, sources) ->
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = NrOnSurfaceVariant,
                        )
                        sources.forEach { source ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = NrSurface),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = source.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NrOnSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (source.id in downloadState.downloadedSourceIds) {
                                            NetworkStatusBadge(text = "Downloaded", color = StatusGreen)
                                        }
                                    }
                                    Text(
                                        text = "${source.description} · " +
                                            formatWordlistSize(source.expectedSizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NrOnSurfaceVariant,
                                    )
                                    Text(
                                        text = "${source.sourceName} · ${source.licenseName} · " +
                                            "SHA-256 ${source.expectedSha256.take(12)}…",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = NrOnSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { pendingDownloadSource = source },
                                            enabled = state.rootConfigured,
                                        ) {
                                            Text(
                                                if (source.id in downloadState.downloadedSourceIds) {
                                                    "Download again"
                                                } else {
                                                    "Download"
                                                },
                                            )
                                        }
                                        TextButton(onClick = { uriHandler.openUri(source.licenseUrl) }) {
                                            Text("License")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                downloadState.error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                    )
                }
                if (downloadState.status != null && !downloadState.running) {
                    Text(
                        text = downloadState.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                val downloadedUri = downloadState.lastDownloadedUri
                val downloadedName = downloadState.lastDownloadedName
                if (downloadedUri != null && downloadedName != null) {
                    OutlinedButton(onClick = { onUseDownloaded(downloadedUri, downloadedName) }) {
                        Text("Use downloaded wordlist in WPA Cracker")
                    }
                }
                Spacer(Modifier.height(80.dp))
            }
        }
    }

    renameTarget?.let { wordlist ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename wordlist") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Filename") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRename(wordlist.uri, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.isNotBlank(),
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    deleteTarget?.let { wordlist ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete wordlist?") },
            text = { Text("Delete ${wordlist.name}? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(wordlist.uri)
                    deleteTarget = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    pendingDownloadSource?.let { source ->
        AlertDialog(
            onDismissRequest = { pendingDownloadSource = null },
            title = { Text("Download ${source.displayName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "This downloads a plain-text wordlist into NRSuite/Wordlists/.",
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = "Source: ${source.sourceName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurface,
                    )
                    Text(
                        text = "License: ${source.licenseName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurface,
                    )
                    Text(
                        text = "Size: ${formatWordlistSize(source.expectedSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurface,
                    )
                    Text(
                        text = "SHA-256: ${source.expectedSha256}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDownloadSource = null
                    selectedTab = 1
                    onDownloadSource(source.id)
                }) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownloadSource = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

private fun formatWordlistSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatWordlistDate(timestamp: Long): String {
    if (timestamp <= 0L) return "unknown date"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}
