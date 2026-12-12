package com.swp81x.nrsuite.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.ducky.DuckyScriptEntry
import com.swp81x.nrsuite.core.ducky.DuckyScriptStore
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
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

private const val DUCKY_LIBRARY_TAB = 0
private const val DUCKY_EDITOR_TAB = 1
private const val MAX_DUCKY_IMPORT_BYTES = DuckyScriptStore.MAX_DUCKY_SCRIPT_BYTES

private const val SAMPLE_DUCKY = """REM NRSuite DuckyScript
DELAY 1000
STRING Hello from NRSuite
ENTER
"""

@Composable
fun DuckyScriptStudioScreen(
    entries: List<DuckyScriptEntry>,
    loading: Boolean,
    onSaveScript: (String, String) -> Unit,
    onDeleteScript: (String) -> Unit,
    onUseInBadUsb: (String) -> Unit,
    onUseInBleHid: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var selectedTab by rememberSaveable { mutableIntStateOf(DUCKY_LIBRARY_TAB) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var editorText by rememberSaveable { mutableStateOf("") }
    var savedText by rememberSaveable { mutableStateOf("") }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveNameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<DuckyScriptEntry?>(null) }
    var exportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val filteredEntries = remember(entries, query) {
        val needle = query.trim()
        if (needle.isBlank()) {
            entries
        } else {
            entries.filter { entry ->
                entry.name.contains(needle, ignoreCase = true) ||
                    entry.script.contains(needle, ignoreCase = true)
            }
        }
    }
    val duplicateHashes = remember(entries) {
        entries.groupBy { it.sha256 }
            .filterValues { it.size > 1 }
            .keys
    }
    val selectedEntry = entries.firstOrNull { it.name == selectedName }
    val hasUnsavedChanges = editorText != savedText

    fun openEntry(entry: DuckyScriptEntry) {
        selectedName = entry.name
        editorText = entry.script
        savedText = entry.script
        selectedTab = DUCKY_EDITOR_TAB
    }

    fun newScript() {
        selectedName = null
        editorText = SAMPLE_DUCKY
        savedText = ""
        selectedTab = DUCKY_EDITOR_TAB
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val imported = readDuckyImport(context, uri)
        if (imported == null) {
            Toast.makeText(context, "Could not import DuckyScript.", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        onSaveScript(imported.name, imported.script)
        selectedName = imported.name
        editorText = imported.script
        savedText = imported.script
        selectedTab = DUCKY_EDITOR_TAB
        Toast.makeText(
            context,
            "Imported ${imported.name}",
            Toast.LENGTH_SHORT,
        ).show()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val target = exportTarget
        exportTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        val success = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(target.second.toByteArray(Charsets.UTF_8))
                true
            } ?: false
        }.getOrDefault(false)
        Toast.makeText(
            context,
            if (success) "Exported ${target.first}.txt" else "Could not export DuckyScript.",
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun exportScript(name: String, script: String) {
        if (script.isBlank()) {
            Toast.makeText(context, "Nothing to export.", Toast.LENGTH_SHORT).show()
            return
        }
        exportTarget = name to script
        exportLauncher.launch("${safeDuckyExportName(name)}.txt")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "DuckyScript Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                        Text(
                            text = "${entries.size} payload(s) · app-managed library",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
                RoundedTabRow(
                    selectedIndex = selectedTab,
                    tabs = listOf("Library", "Editor"),
                    onSelect = {
                        focusManager.clearFocus()
                        selectedTab = it
                    },
                )
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        if (selectedTab == DUCKY_LIBRARY_TAB) {
            DuckyLibraryTab(
                entries = entries,
                filteredEntries = filteredEntries,
                duplicateHashes = duplicateHashes,
                query = query,
                onQueryChange = { query = it },
                onClearQuery = { query = "" },
                onNewScript = ::newScript,
                onImport = { importLauncher.launch(arrayOf("text/plain", "*/*")) },
                onOpenEntry = ::openEntry,
                onUseInBadUsb = onUseInBadUsb,
                onUseInBleHid = onUseInBleHid,
                onExportEntry = ::exportScript,
                onDeleteEntry = { deleteTarget = it },
                modifier = Modifier.weight(1f),
            )
        } else {
            DuckyEditorTab(
                selectedName = selectedName,
                selectedEntry = selectedEntry,
                script = editorText,
                hasUnsavedChanges = hasUnsavedChanges,
                onScriptChange = { editorText = it },
                onSave = {
                    saveNameInput = selectedName.orEmpty()
                    showSaveDialog = true
                },
                onExport = {
                    exportScript(selectedName ?: "ducky", editorText)
                },
                onUseInBadUsb = selectedEntry?.let { entry ->
                    { onUseInBadUsb(entry.name) }
                },
                onUseInBleHid = selectedEntry?.let { entry ->
                    { onUseInBleHid(entry.name) }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(if (selectedName == null) "Save DuckyScript" else "Save DuckyScript as") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = saveNameInput,
                        onValueChange = { saveNameInput = it },
                        label = { Text("Script name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Saving under an existing name replaces that payload. " +
                            "Use a new name to keep both versions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = saveNameInput.trim()
                        if (name.isBlank()) return@TextButton
                        onSaveScript(name, editorText)
                        selectedName = name
                        savedText = editorText
                        saveNameInput = ""
                        showSaveDialog = false
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            },
        )
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete DuckyScript?") },
            text = {
                Text(
                    "Delete \"${entry.name}\"? This removes the saved payload from the library.",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteScript(entry.name)
                        if (selectedName == entry.name) {
                            selectedName = null
                            savedText = ""
                        }
                        deleteTarget = null
                    },
                ) {
                    Text("Delete", color = StatusRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DuckyLibraryTab(
    entries: List<DuckyScriptEntry>,
    filteredEntries: List<DuckyScriptEntry>,
    duplicateHashes: Set<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onNewScript: () -> Unit,
    onImport: () -> Unit,
    onOpenEntry: (DuckyScriptEntry) -> Unit,
    onUseInBadUsb: (String) -> Unit,
    onUseInBleHid: (String) -> Unit,
    onExportEntry: (String, String) -> Unit,
    onDeleteEntry: (DuckyScriptEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text("Search payloads…", maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = if (query.isNotBlank()) {
                {
                    IconButton(onClick = onClearQuery) {
                        Icon(Icons.Default.Close, contentDescription = "Clear payload search")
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
                text = if (query.isBlank()) {
                    "${entries.size} saved payload(s)"
                } else {
                    "${filteredEntries.size} of ${entries.size} shown"
                },
                style = MaterialTheme.typography.labelMedium,
                color = NrOnSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            NrSecondaryButton(
                text = "Import",
                onClick = onImport,
                compact = true,
            )
            Spacer(Modifier.width(6.dp))
            NrPrimaryButton(
                text = "New",
                onClick = onNewScript,
                compact = true,
                leadingIcon = Icons.Default.Add,
            )
        }

        if (filteredEntries.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (entries.isEmpty()) "No DuckyScript payloads yet" else "No payloads match",
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (entries.isEmpty()) {
                            "Import a .txt payload or create one in the editor."
                        } else {
                            "Try a different name or script-content search."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                    TextButton(onClick = if (entries.isEmpty()) onNewScript else onClearQuery) {
                        Text(if (entries.isEmpty()) "Create payload" else "Clear search")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredEntries, key = { it.name }) { entry ->
                    DuckyScriptLibraryCard(
                        entry = entry,
                        duplicate = entry.sha256 in duplicateHashes,
                        onOpen = { onOpenEntry(entry) },
                        onUseInBadUsb = { onUseInBadUsb(entry.name) },
                        onUseInBleHid = { onUseInBleHid(entry.name) },
                        onExport = { onExportEntry(entry.name, entry.script) },
                        onDelete = { onDeleteEntry(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DuckyScriptLibraryCard(
    entry: DuckyScriptEntry,
    duplicate: Boolean,
    onOpen: () -> Unit,
    onUseInBadUsb: () -> Unit,
    onUseInBleHid: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember(entry.name) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NrSurface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(20.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatDuckySize(entry.sizeBytes)} · ${formatDuckyDate(entry.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NrOnSurfaceVariant,
                )
            }
            if (duplicate) {
                NetworkStatusBadge("Duplicate", StatusAmber)
            }
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "DuckyScript actions",
                    tint = NrOnSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Open in Editor") },
                    onClick = {
                        menuExpanded = false
                        onOpen()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Use in BadUSB") },
                    onClick = {
                        menuExpanded = false
                        onUseInBadUsb()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Use in BLE HID") },
                    onClick = {
                        menuExpanded = false
                        onUseInBleHid()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Export .txt") },
                    enabled = entry.script.isNotBlank(),
                    onClick = {
                        menuExpanded = false
                        onExport()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = StatusRed) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun DuckyEditorTab(
    selectedName: String?,
    selectedEntry: DuckyScriptEntry?,
    script: String,
    hasUnsavedChanges: Boolean,
    onScriptChange: (String) -> Unit,
    onSave: () -> Unit,
    onExport: () -> Unit,
    onUseInBadUsb: (() -> Unit)?,
    onUseInBleHid: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = selectedName ?: "New DuckyScript",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                hasUnsavedChanges -> "Unsaved changes"
                                selectedEntry != null -> "Saved in library"
                                else -> "Not saved yet"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasUnsavedChanges) StatusAmber else NrOnSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onSave, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                        Text("Save")
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(
                        onClick = onExport,
                        enabled = script.isNotBlank(),
                    ) {
                        Text("Export")
                    }
                }
                if (selectedEntry != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NrSecondaryButton(
                            text = "Use in BadUSB",
                            onClick = onUseInBadUsb ?: {},
                            compact = true,
                        )
                        NrSecondaryButton(
                            text = "Use in BLE HID",
                            onClick = onUseInBleHid ?: {},
                            compact = true,
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = script,
            onValueChange = onScriptChange,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            label = { Text("DuckyScript") },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            placeholder = { Text("STRING Hello from NRSuite") },
            maxLines = Int.MAX_VALUE,
        )
    }
}

private data class DuckyImportPayload(
    val name: String,
    val script: String,
)

private fun readDuckyImport(context: Context, uri: Uri): DuckyImportPayload? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return@runCatching null
    if (bytes.isEmpty() || bytes.size > MAX_DUCKY_IMPORT_BYTES) return@runCatching null
    val script = bytes.toString(Charsets.UTF_8)
    if (script.contains('\u0000')) return@runCatching null
    val rawName = queryDuckyDisplayName(context, uri)
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "imported-ducky.txt"
    val name = rawName
        .substringBeforeLast('.', rawName)
        .trim()
        .ifBlank { "imported-ducky" }
    DuckyImportPayload(name = name, script = script)
}.getOrNull()

private fun queryDuckyDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
    }
}.getOrNull()

private fun safeDuckyExportName(raw: String): String =
    raw.trim()
        .replace(Regex("[^A-Za-z0-9._ -]"), "_")
        .take(96)
        .ifBlank { "ducky" }

private fun formatDuckySize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatDuckyDate(timestamp: Long): String {
    if (timestamp <= 0L) return "unknown date"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}
