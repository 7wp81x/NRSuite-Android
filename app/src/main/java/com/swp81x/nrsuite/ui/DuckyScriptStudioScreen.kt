package com.swp81x.nrsuite.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.DuckyCatalogUiState
import com.swp81x.nrsuite.core.ducky.DuckyCatalogCategory
import com.swp81x.nrsuite.core.ducky.DuckyCatalogPayload
import com.swp81x.nrsuite.core.ducky.DuckyScriptEntry
import com.swp81x.nrsuite.core.ducky.DuckyScriptSource
import com.swp81x.nrsuite.core.ducky.DuckyScriptStore
import com.swp81x.nrsuite.core.ducky.uniqueDuckyPayloadName
import com.swp81x.nrsuite.ui.components.NetworkStatusBadge
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.components.NrPrimaryButton
import com.swp81x.nrsuite.ui.components.NrSecondaryButton
import com.swp81x.nrsuite.ui.components.RoundedTabRow
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DUCKY_LIBRARY_TAB = 0
private const val DUCKY_EDITOR_TAB = 1
private const val DUCKY_DOWNLOAD_TAB = 2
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
    catalogState: DuckyCatalogUiState,
    onSaveScript: (String, String) -> Unit,
    onImportScript: (String, String) -> Unit,
    onDeleteScript: (String) -> Unit,
    onUseInBadUsb: (String) -> Unit,
    onUseInBleHid: (String) -> Unit,
    onLoadCatalog: () -> Unit,
    onRefreshCatalog: () -> Unit,
    onDownloadCatalogPayload: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var selectedTab by rememberSaveable { mutableIntStateOf(DUCKY_LIBRARY_TAB) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var editorValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var savedText by rememberSaveable { mutableStateOf("") }
    val editorText = editorValue.text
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

    BackHandler(enabled = selectedTab != DUCKY_LIBRARY_TAB) {
        focusManager.clearFocus()
        selectedTab = DUCKY_LIBRARY_TAB
    }

    fun openEntry(entry: DuckyScriptEntry) {
        selectedName = entry.name
        editorValue = TextFieldValue(
            text = entry.script,
            selection = TextRange(entry.script.length),
        )
        savedText = entry.script
        selectedTab = DUCKY_EDITOR_TAB
    }

    fun newScript() {
        selectedName = null
        editorValue = TextFieldValue(
            text = SAMPLE_DUCKY,
            selection = TextRange(SAMPLE_DUCKY.length),
        )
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
        val importedName = uniqueDuckyPayloadName(
            imported.name,
            entries.mapTo(mutableSetOf()) { it.name },
        )
        onImportScript(importedName, imported.script)
        selectedName = importedName
        editorValue = TextFieldValue(
            text = imported.script,
            selection = TextRange(imported.script.length),
        )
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

    LaunchedEffect(selectedTab) {
        if (selectedTab == DUCKY_DOWNLOAD_TAB &&
            catalogState.catalog == null &&
            !catalogState.loading
        ) {
            onLoadCatalog()
        }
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
                    tabs = listOf("Library", "Editor", "Download"),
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

        when (selectedTab) {
            DUCKY_LIBRARY_TAB -> {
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
            }

            DUCKY_EDITOR_TAB -> {
                DuckyEditorTab(
                    selectedName = selectedName,
                    selectedEntry = selectedEntry,
                    script = editorValue,
                    hasUnsavedChanges = hasUnsavedChanges,
                    onScriptChange = { editorValue = it },
                    onSave = {
                        saveNameInput = selectedName.orEmpty()
                        showSaveDialog = true
                    },
                    onExport = {
                        exportScript(selectedName ?: "ducky", editorValue.text)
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

            DUCKY_DOWNLOAD_TAB -> {
                DuckyDownloadTab(
                    state = catalogState,
                    onRefresh = onRefreshCatalog,
                    onDownloadPayload = onDownloadCatalogPayload,
                    modifier = Modifier.weight(1f),
                )
            }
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
                    text = "${entry.source.label} · ${formatDuckySize(entry.sizeBytes)} · " +
                        formatDuckyDate(entry.updatedAt),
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
    script: TextFieldValue,
    hasUnsavedChanges: Boolean,
    onScriptChange: (TextFieldValue) -> Unit,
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
                            text = buildList {
                                selectedEntry?.source?.label?.let { add(it) }
                                add(
                                    when {
                                        hasUnsavedChanges -> "Unsaved changes"
                                        selectedEntry != null -> "Saved in library"
                                        else -> "Not saved yet"
                                    },
                                )
                            }.joinToString(" · "),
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
                        enabled = script.text.isNotBlank(),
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            OutlinedTextField(
                value = script,
                onValueChange = onScriptChange,
                modifier = Modifier.fillMaxSize(),
                label = { Text("DuckyScript") },
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                placeholder = { Text("STRING Hello from NRSuite") },
                minLines = 8,
                maxLines = Int.MAX_VALUE,
            )
        }
    }
}

@Composable
private fun DuckyDownloadTab(
    state: DuckyCatalogUiState,
    onRefresh: () -> Unit,
    onDownloadPayload: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val catalog = state.catalog
    var selectedPlatformId by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var aboutExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedPayloadIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val platforms = catalog?.platforms.orEmpty()
    LaunchedEffect(catalog?.catalogId, catalog?.catalogVersion, platforms) {
        if (selectedPlatformId !in platforms.map { it.id }) {
            selectedPlatformId = platforms.firstOrNull()?.id.orEmpty()
            selectedCategoryId = null
        }
    }

    val platformCategories = catalog?.categories
        ?.filter { it.platformId == selectedPlatformId }
        ?.sortedBy { it.order }
        .orEmpty()
    if (selectedCategoryId != null &&
        platformCategories.none { it.id == selectedCategoryId }
    ) {
        selectedCategoryId = null
    }
    val categoryNameById = catalog?.categories?.associate { it.id to it.name }.orEmpty()
    val categoryPlatformById = catalog?.categories?.associate { it.id to it.platformId }.orEmpty()
    val platformNameById = catalog?.platforms?.associate { it.id to it.name }.orEmpty()
    val visiblePayloads = catalog?.payloads
        ?.filter { payload ->
            val category = catalog.categories.firstOrNull { it.id == payload.categoryId }
            val matchesLocation = category?.platformId == selectedPlatformId &&
                (selectedCategoryId == null || payload.categoryId == selectedCategoryId)
            val needle = searchQuery.trim()
            val matchesSearch = needle.isBlank() ||
                payload.name.contains(needle, ignoreCase = true) ||
                payload.description.contains(needle, ignoreCase = true) ||
                payload.author.contains(needle, ignoreCase = true) ||
                payload.tags.any { it.contains(needle, ignoreCase = true) } ||
                categoryNameById[payload.categoryId]
                    ?.contains(needle, ignoreCase = true) == true ||
                platformNameById[categoryPlatformById[payload.categoryId]]
                    ?.contains(needle, ignoreCase = true) == true
            matchesLocation && matchesSearch
        }
        .orEmpty()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Payload catalog",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = NrOnSurface,
                        )
                        Text(
                            text = when {
                                catalog != null -> {
                                    "${state.sourceLabel ?: "Catalog"} · " +
                                        "v${catalog.catalogVersion} · " +
                                        "${catalog.payloads.size} payload(s)"
                                }
                                state.loading -> "Loading catalog…"
                                else -> "No catalog loaded"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onRefresh, enabled = !state.loading && !state.refreshing) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Refresh")
                    }
                    if (catalog != null) {
                        TextButton(onClick = { aboutExpanded = !aboutExpanded }) {
                            Text(if (aboutExpanded) "Hide" else "About")
                        }
                    }
                }
                if (state.loading || state.refreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (aboutExpanded) {
                    catalog?.let {
                        Text(
                            text = "${it.repository} · ${it.license} · " +
                                if (state.lastUpdatedAt != null) {
                                    "updated ${formatDuckyCatalogDate(state.lastUpdatedAt)}"
                                } else {
                                    "bundled fallback"
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                        Text(
                            text = it.attribution,
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                state.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusGreen,
                    )
                }
                state.error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                    )
                }
            }
        }

        if (catalog == null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Payload catalog unavailable", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Refresh the remote catalog or check the bundled fallback in the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
            return
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text("Search payloads…", maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = if (searchQuery.isNotBlank()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            platforms.forEach { platform ->
                NrFilterChip(
                    selected = selectedPlatformId == platform.id,
                    onClick = {
                        selectedPlatformId = platform.id
                        selectedCategoryId = null
                    },
                    label = platform.name,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NrFilterChip(
                selected = selectedCategoryId == null,
                onClick = { selectedCategoryId = null },
                label = "All categories",
            )
            platformCategories.forEach { category ->
                NrFilterChip(
                    selected = selectedCategoryId == category.id,
                    onClick = {
                        selectedCategoryId = if (selectedCategoryId == category.id) {
                            null
                        } else {
                            category.id
                        }
                    },
                    label = category.name,
                )
            }
        }
        Text(
            text = "${visiblePayloads.size} payload(s)",
            style = MaterialTheme.typography.labelMedium,
            color = NrOnSurfaceVariant,
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (visiblePayloads.isEmpty()) {
                item {
                    Text(
                        text = "No payloads match the selected platform/category.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            } else {
                items(visiblePayloads, key = { it.id }) { payload ->
                    val install = state.installedByPayloadId[payload.id]
                    val installedCurrent = install != null &&
                        install.sha256.equals(payload.sha256, ignoreCase = true)
                    val updateAvailable = install != null && !installedCurrent
                    DuckyCatalogPayloadCard(
                        payload = payload,
                        categoryName = categoryNameById[payload.categoryId] ?: payload.categoryId,
                        expanded = payload.id in expandedPayloadIds,
                        installedCurrent = installedCurrent,
                        updateAvailable = updateAvailable,
                        downloading = state.downloadingPayloadId == payload.id,
                        downloadProgress = state.downloadProgress,
                        downloadBusy = state.downloadingPayloadId != null,
                        onToggleExpanded = {
                            expandedPayloadIds = if (payload.id in expandedPayloadIds) {
                                expandedPayloadIds - payload.id
                            } else {
                                expandedPayloadIds + payload.id
                            }
                        },
                        onDownload = { onDownloadPayload(payload.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DuckyCatalogPayloadCard(
    payload: DuckyCatalogPayload,
    categoryName: String,
    expanded: Boolean,
    installedCurrent: Boolean,
    updateAvailable: Boolean,
    downloading: Boolean,
    downloadProgress: Float?,
    downloadBusy: Boolean,
    onToggleExpanded: () -> Unit,
    onDownload: () -> Unit,
) {
    val riskColor = when (payload.risk) {
        "low" -> StatusGreen
        "medium" -> StatusAmber
        else -> StatusRed
    }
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
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = payload.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                    )
                    Text(
                        text = "$categoryName · ${formatDuckySize(payload.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                when {
                    installedCurrent -> NetworkStatusBadge("Downloaded", StatusGreen)
                    updateAvailable -> NetworkStatusBadge("Update", StatusAmber)
                }
                IconButton(onClick = onToggleExpanded) {
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = if (expanded) {
                            "Collapse payload details"
                        } else {
                            "Expand payload details"
                        },
                        tint = NrOnSurfaceVariant,
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = payload.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                    Text(
                        text = "${payload.author} · ${payload.risk} risk" +
                            if (payload.requiresAdmin) " · admin required" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = riskColor,
                    )
                    if (payload.tags.isNotEmpty()) {
                        Text(
                            text = payload.tags.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (downloading) {
                            Text(
                                text = if (downloadProgress != null) {
                                    "Downloading ${(downloadProgress * 100).toInt()}%"
                                } else {
                                    "Downloading…"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                            NrPrimaryButton(
                                text = when {
                                    installedCurrent -> "Downloaded"
                                    updateAvailable -> "Update"
                                    else -> "Download"
                                },
                                onClick = onDownload,
                                enabled = !installedCurrent && !downloadBusy,
                                compact = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuckyCatalogDate(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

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
