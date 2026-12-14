package com.swp81x.nrsuite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.WordlistGeneratorUiState
import com.swp81x.nrsuite.core.wordlist.SavedWordlistGeneratorConfig
import com.swp81x.nrsuite.core.wordlist.WordlistGeneratorOptions
import com.swp81x.nrsuite.core.wordlist.WordlistOutputFormat
import com.swp81x.nrsuite.core.wordlist.estimateWordlistGeneration
import com.swp81x.nrsuite.core.wordlist.normalizeWordlistOutputName
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.theme.NrOnSurface
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordlistGeneratorScreen(
    state: WordlistGeneratorUiState,
    initialConfig: SavedWordlistGeneratorConfig,
    onConfigChanged: (SavedWordlistGeneratorConfig) -> Unit,
    nativeAvailable: Boolean,
    managedDestinationAvailable: Boolean,
    existingManagedWordlistNames: Set<String> = emptySet(),
    onGenerate:
        (WordlistGeneratorOptions, String, WordlistOutputFormat, Boolean) -> Unit,
    onCancel: () -> Unit,
    onCountExact: (WordlistGeneratorOptions) -> Unit,
    onCancelExactCount: () -> Unit,
    onClearExactCount: () -> Unit,
    onUseInCracker: () -> Unit,
    onOpenWordlistManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val tokens = remember {
        mutableStateListOf<String>().apply { addAll(initialConfig.tokens) }
    }
    var tokenInput by rememberSaveable { mutableStateOf("") }
    var minLengthText by rememberSaveable {
        mutableStateOf(initialConfig.minLength.toString())
    }
    var maxLengthText by rememberSaveable {
        mutableStateOf(initialConfig.maxLength.toString())
    }
    var outputFileName by rememberSaveable {
        mutableStateOf(initialConfig.outputName)
    }
    var outputFormatName by rememberSaveable {
        mutableStateOf(initialConfig.outputFormat.name)
    }
    var caseVariants by rememberSaveable { mutableStateOf(initialConfig.caseVariants) }
    var leetVariants by rememberSaveable { mutableStateOf(initialConfig.leetVariants) }
    var includeSuffixes by rememberSaveable { mutableStateOf(initialConfig.includeSuffixes) }
    var suffixesText by rememberSaveable {
        mutableStateOf(initialConfig.suffixes.joinToString(", "))
    }
    var alphaFirst by rememberSaveable { mutableStateOf(initialConfig.alphaFirst) }
    var pendingLargeOutput by remember { mutableStateOf<WordlistGenerateRequest?>(null) }
    var pendingOverwriteRequest by remember { mutableStateOf<WordlistGenerateRequest?>(null) }
    var showResetConfirmation by rememberSaveable { mutableStateOf(false) }
    val outputFormat = runCatching {
        WordlistOutputFormat.valueOf(outputFormatName)
    }.getOrDefault(WordlistOutputFormat.PLAIN_TEXT)

    fun selectOutputFormat(format: WordlistOutputFormat) {
        outputFormatName = format.name
        outputFileName = normalizeWordlistOutputName(outputFileName, format)
    }

    fun startGeneration(request: WordlistGenerateRequest, overwriteExisting: Boolean) {
        // Generation supersedes an optional exact-output preview.
        onCancelExactCount()
        onGenerate(
            request.options,
            request.outputName,
            request.outputFormat,
            overwriteExisting,
        )
    }

    fun submitGenerate(request: WordlistGenerateRequest) {
        val normalizedName = normalizeWordlistOutputName(
            request.outputName,
            request.outputFormat,
        )
        if (managedDestinationAvailable && normalizedName in existingManagedWordlistNames) {
            pendingOverwriteRequest = request.copy(outputName = normalizedName)
        } else {
            startGeneration(request.copy(outputName = normalizedName), overwriteExisting = false)
        }
    }

    fun addToken(value: String = tokenInput) {
        val clean = value.trim()
        if (clean.isNotEmpty() && tokens.none { it == clean }) {
            tokens.add(clean)
        }
        if (value == tokenInput) tokenInput = ""
    }

    fun resetConfiguration() {
        tokens.clear()
        tokens.addAll(WordlistGeneratorOptions.DEFAULT_STARTER_TOKENS)
        tokenInput = ""
        minLengthText = "8"
        maxLengthText = "20"
        outputFileName = "nrsuite-wordlist.txt"
        outputFormatName = WordlistOutputFormat.PLAIN_TEXT.name
        caseVariants = true
        leetVariants = false
        includeSuffixes = true
        suffixesText = WordlistGeneratorOptions.DEFAULT_SUFFIXES.joinToString(", ")
        alphaFirst = true
    }

    val suffixes = remember(suffixesText) {
        suffixesText.split(Regex("[,;\n]"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val options = WordlistGeneratorOptions(
        tokens = tokens.toList().distinct(),
        minLength = minLengthText.toIntOrNull() ?: 0,
        maxLength = maxLengthText.toIntOrNull() ?: 0,
        caseVariants = caseVariants,
        leetVariants = leetVariants,
        includeSuffixes = includeSuffixes,
        suffixes = suffixes,
        alphaFirst = alphaFirst,
    ).normalized()
    val validationError = options.validationError()
    val estimate = remember(options) { estimateWordlistGeneration(options) }
    val estimateText = remember(
        estimate.upperBound,
        estimate.estimatedOutputBytes,
        estimate.saturated,
    ) {
        if (estimate.saturated) {
            "Estimated output: exceeds the supported count/size"
        } else {
            "Estimated output: ~${formatCount(estimate.upperBound)} lines · " +
                "~${formatBytes(estimate.estimatedOutputBytes)}"
        }
    }
    val estimateDetailText = remember(estimate.upperBound, estimate.estimatedOutputBytes) {
        if (estimate.saturated || estimate.upperBound <= 0L) {
            null
        } else {
            "Average line: ~${formatOneDecimal(estimate.averageLineBytes)} bytes " +
                "(including newline)"
        }
    }
    val capMayBind = estimate.exceedsLimit
    val generationProgress = if (
        state.running &&
        estimate.upperBound > 0L &&
        estimate.upperBound != Long.MAX_VALUE
    ) {
        (state.processed.toDouble() / estimate.upperBound.toDouble())
            .coerceIn(0.0, 1.0)
            .toFloat()
    } else {
        null
    }
    val exactCountProgress = if (
        state.counting &&
        estimate.upperBound > 0L &&
        estimate.upperBound != Long.MAX_VALUE
    ) {
        (state.processed.toDouble() / estimate.upperBound.toDouble())
            .coerceIn(0.0, 1.0)
            .toFloat()
    } else {
        null
    }
    val latestState by rememberUpdatedState(state)
    LaunchedEffect(options) {
        onCancelExactCount()
        onClearExactCount()
    }
    LaunchedEffect(options, nativeAvailable, validationError) {
        if (!nativeAvailable || validationError != null) return@LaunchedEffect
        val estimatedLines = estimate.upperBound
        if (estimatedLines <= 0L ||
            estimatedLines == Long.MAX_VALUE ||
            estimatedLines > AUTO_EXACT_COUNT_MAX_LINES
        ) {
            return@LaunchedEffect
        }
        delay(AUTO_EXACT_COUNT_DEBOUNCE_MS)
        val current = latestState
        if (current.running ||
            current.counting ||
            (current.exactCount != null && current.exactCountOptions == options)
        ) {
            return@LaunchedEffect
        }
        onCountExact(options)
    }
    LaunchedEffect(
        tokens.toList(),
        minLengthText,
        maxLengthText,
        outputFileName,
        outputFormatName,
        caseVariants,
        leetVariants,
        includeSuffixes,
        suffixesText,
        alphaFirst,
    ) {
        onConfigChanged(
            SavedWordlistGeneratorConfig(
                tokens = tokens.toList(),
                minLength = minLengthText.toIntOrNull() ?: 8,
                maxLength = maxLengthText.toIntOrNull() ?: 20,
                caseVariants = caseVariants,
                leetVariants = leetVariants,
                includeSuffixes = includeSuffixes,
                suffixes = suffixes,
                alphaFirst = alphaFirst,
                outputFormat = outputFormat,
                outputName = outputFileName,
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Tokens",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = NrOnSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { showResetConfirmation = true },
                        enabled = !state.running,
                    ) {
                        Text("Reset")
                    }
                }
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { value ->
                        tokenInput = value.replace("\n", "").replace("\r", "")
                    },
                    enabled = !state.running,
                    singleLine = true,
                    label = { Text("Add a word or character set") },
                    placeholder = { Text("Type and press Enter") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addToken() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tokens.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tokens.forEach { token ->
                            TokenPill(
                                token = token,
                                enabled = !state.running,
                                onRemove = { tokens.remove(token) },
                            )
                        }
                    }
                }
                Text(
                    text = "Starter tokens are loaded by default. Remove any you do not need; " +
                        "Reset restores them. The generator combines the rest into every ordered " +
                        "subset, applies the selected transforms, and deduplicates the output.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minLengthText,
                        onValueChange = { minLengthText = it.filter(Char::isDigit).take(4) },
                        enabled = !state.running,
                        singleLine = true,
                        label = { Text("Min length") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = maxLengthText,
                        onValueChange = { maxLengthText = it.filter(Char::isDigit).take(4) },
                        enabled = !state.running,
                        singleLine = true,
                        label = { Text("Max length") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Transforms",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                )
                GeneratorToggle("Case variants", caseVariants, !state.running) { caseVariants = it }
                GeneratorToggle("Leet variants", leetVariants, !state.running) { leetVariants = it }
                GeneratorToggle("Common suffixes", includeSuffixes, !state.running) {
                    includeSuffixes = it
                }
                if (includeSuffixes) {
                    OutlinedTextField(
                        value = suffixesText,
                        onValueChange = { suffixesText = it },
                        enabled = !state.running,
                        singleLine = true,
                        label = { Text("Custom suffixes") },
                        supportingText = {
                            Text("Comma-separated; appended to complete token sequences.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                GeneratorToggle("Alpha first", alphaFirst, !state.running) { alphaFirst = it }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Output",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                )
                OutlinedTextField(
                    value = outputFileName,
                    onValueChange = { outputFileName = it },
                    enabled = !state.running,
                    singleLine = true,
                    label = { Text("Output filename") },
                    supportingText = {
                        Text(
                            if (managedDestinationAvailable) {
                                "Saved directly to NRSuite/Wordlists."
                            } else {
                                "NRSuite root not configured; a file picker will be used."
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Output format",
                    style = MaterialTheme.typography.labelMedium,
                    color = NrOnSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NrFilterChip(
                        selected = outputFormat == WordlistOutputFormat.PLAIN_TEXT,
                        onClick = {
                            selectOutputFormat(WordlistOutputFormat.PLAIN_TEXT)
                        },
                        enabled = !state.running,
                        label = WordlistOutputFormat.PLAIN_TEXT.label,
                    )
                    NrFilterChip(
                        selected = outputFormat == WordlistOutputFormat.GZIP,
                        onClick = {
                            selectOutputFormat(WordlistOutputFormat.GZIP)
                        },
                        enabled = !state.running,
                        label = WordlistOutputFormat.GZIP.label,
                    )
                }
                Text(
                    text = "Output cap: 500 MB. Generation stops cleanly at the cap; " +
                        "free storage is checked before generation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NrOnSurfaceVariant,
                )
                Text(
                    text = estimateText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = if (capMayBind) StatusAmber else NrOnSurfaceVariant,
                )
                estimateDetailText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                if (capMayBind) {
                    Text(
                        text = "The 500 MB cap may bind before all estimated candidates are written. " +
                            "Actual lines can be lower when different token combinations form the " +
                            "same string.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber,
                    )
                } else {
                    Text(
                        text = "Estimate is before duplicate-string removal; actual output can be smaller.",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                    )
                }
                if (!state.running) {
                    if (state.counting) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (exactCountProgress != null) {
                                LinearProgressIndicator(
                                    progress = { exactCountProgress },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.weight(1f))
                            }
                            OutlinedButton(onClick = onCancelExactCount) {
                                Text("Cancel count")
                            }
                        }
                        state.exactCountStatus?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = NrOnSurfaceVariant,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onCountExact(options) },
                            enabled = validationError == null && nativeAvailable,
                        ) {
                            Text("Calculate exact output")
                        }
                        Text(
                            text = "Auto-checks exact output for estimates up to " +
                                "${formatCount(AUTO_EXACT_COUNT_MAX_LINES)} lines; tap to verify " +
                                "larger outputs. No wordlist file is written.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
                val exactCountIsCurrent = !state.running &&
                    state.exactCount != null &&
                    state.exactCountOptions == options
                if (exactCountIsCurrent) {
                    Text(
                        text = "Exact output: ${formatCount(state.exactCount ?: 0L)} lines · " +
                            formatBytes(state.exactBytes ?: 0L) +
                            if (state.exactCountLimitReached) " (stopped at 500 MB cap)" else "",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = StatusGreen,
                    )
                } else if (!state.counting && !state.running) {
                    state.exactCountStatus?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                }
                validationError?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                    )
                }
                if (!nativeAvailable) {
                    Text(
                        text = "Native generator unavailable on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Generation",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.running) {
                        OutlinedButton(onClick = onCancel) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    } else {
                        Button(
                            onClick = {
                                val request = WordlistGenerateRequest(
                                    options = options,
                                    outputName = outputFileName,
                                    outputFormat = outputFormat,
                                )
                                if (estimate.exceedsLimit) {
                                    pendingLargeOutput = request
                                } else {
                                    submitGenerate(request)
                                }
                            },
                            enabled = nativeAvailable && validationError == null,
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generate")
                        }
                    }
                }
                Text(
                    text = state.status,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        state.error != null -> StatusRed
                        state.completed -> StatusGreen
                        else -> NrOnSurfaceVariant
                    },
                )
                state.error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                    )
                }
                if (state.running) {
                    if (generationProgress != null) {
                        LinearProgressIndicator(
                            progress = { generationProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (estimate.upperBound > 0L && estimate.upperBound != Long.MAX_VALUE) {
                        Text(
                            text = "${formatCount(state.processed)} / " +
                                "${formatCount(estimate.upperBound)} candidates checked",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${formatCount(state.generated)} lines · " +
                            "${formatBytes(state.bytesWritten)} written",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                } else if (state.completed) {
                    Text(
                        text = "${formatCount(state.generated)} lines · " +
                            formatBytes(state.outputSizeBytes),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = NrOnSurfaceVariant,
                    )
                }
                state.outputName?.let { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NrOnSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.completed) {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(name)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy filename")
                            }
                        }
                    }
                }
                if (state.completed && state.managedOutput && state.outputUri != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onUseInCracker) {
                            Text("Use in WPA Cracker")
                        }
                        TextButton(onClick = onOpenWordlistManager) {
                            Text("Open Wordlist Manager")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(80.dp))
    }

    if (showResetConfirmation) {
        AlertDialog(
            onDismissRequest = { showResetConfirmation = false },
            title = { Text("Reset generator configuration?") },
            text = {
                Text(
                    "This restores the starter tokens and default settings, " +
                        "including case variants, common suffixes, lengths, and output options.",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmation = false
                        resetConfiguration()
                    },
                ) {
                    Text("Reset", color = StatusRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmation = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    pendingLargeOutput?.let { request ->
        AlertDialog(
            onDismissRequest = { pendingLargeOutput = null },
            title = { Text("Output cap may bind") },
            text = {
                Text(
                    "$estimateText\n\nThe 500 MB cap may be reached before all candidates " +
                        "are written. Generation will stop cleanly at the cap. Continue?",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingLargeOutput = null
                    submitGenerate(request)
                }) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLargeOutput = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    pendingOverwriteRequest?.let { request ->
        AlertDialog(
            onDismissRequest = { pendingOverwriteRequest = null },
            title = { Text("Wordlist already exists") },
            text = {
                Text(
                    "\"${request.outputName}\" already exists in NRSuite/Wordlists. " +
                        "Overwrite it, keep both files, or cancel?",
                    color = NrOnSurfaceVariant,
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        pendingOverwriteRequest = null
                        startGeneration(request, overwriteExisting = false)
                    }) {
                        Text("Keep both")
                    }
                    TextButton(onClick = {
                        pendingOverwriteRequest = null
                        startGeneration(request, overwriteExisting = true)
                    }) {
                        Text("Overwrite", color = StatusRed)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverwriteRequest = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun TokenPill(
    token: String,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        shape = RoundedCornerShape(50),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = token,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = NrOnSurface,
            )
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove $token",
                    modifier = Modifier.size(15.dp),
                    tint = NrOnSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GeneratorToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = NrOnSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

private fun formatBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1_048_576L -> "${formatOneDecimal(safe / 1_048_576.0)} MB"
        safe >= 1_024L -> "${formatOneDecimal(safe / 1_024.0)} KB"
        else -> "$safe B"
    }
}

private fun formatOneDecimal(value: Double): String {
    val tenths = (value * 10.0).roundToLong()
    return "${tenths / 10}.${abs(tenths % 10)}"
}

private fun formatCount(value: Long): String {
    val raw = value.coerceAtLeast(0L).toString()
    if (raw.length <= 3) return raw
    return buildString {
        raw.forEachIndexed { index, character ->
            if (index > 0 && (raw.length - index) % 3 == 0) append(',')
            append(character)
        }
    }
}

private const val AUTO_EXACT_COUNT_MAX_LINES = 250_000L
private const val AUTO_EXACT_COUNT_DEBOUNCE_MS = 700L

private data class WordlistGenerateRequest(
    val options: WordlistGeneratorOptions,
    val outputName: String,
    val outputFormat: WordlistOutputFormat,
)
