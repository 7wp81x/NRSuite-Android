package com.swp81x.nrsuite.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.WordlistGeneratorUiState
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
import java.util.Locale

@Composable
internal fun WordlistGeneratorScreen(
    state: WordlistGeneratorUiState,
    nativeAvailable: Boolean,
    managedDestinationAvailable: Boolean,
    existingManagedWordlistNames: Set<String> = emptySet(),
    onGenerate:
        (WordlistGeneratorOptions, String, WordlistOutputFormat, Boolean) -> Unit,
    onCancel: () -> Unit,
    onUseInCracker: () -> Unit,
    onOpenWordlistManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    var tokensText by rememberSaveable { mutableStateOf("") }
    var separator by rememberSaveable { mutableStateOf("") }
    var minLengthText by rememberSaveable { mutableStateOf("8") }
    var maxLengthText by rememberSaveable { mutableStateOf("20") }
    var maxCandidatesText by rememberSaveable { mutableStateOf("1000000") }
    var outputFileName by rememberSaveable { mutableStateOf("nrsuite-wordlist.txt") }
    var outputFormatName by rememberSaveable {
        mutableStateOf(WordlistOutputFormat.PLAIN_TEXT.name)
    }
    var caseVariants by rememberSaveable { mutableStateOf(false) }
    var leetVariants by rememberSaveable { mutableStateOf(false) }
    var includeSuffixes by rememberSaveable { mutableStateOf(true) }
    var suffixesText by rememberSaveable {
        mutableStateOf(WordlistGeneratorOptions.DEFAULT_SUFFIXES.joinToString(", "))
    }
    var alphaFirst by rememberSaveable { mutableStateOf(true) }
    var deduplicate by rememberSaveable { mutableStateOf(true) }
    var pendingLargeOutput by remember { mutableStateOf<WordlistGenerateRequest?>(null) }
    var pendingOverwriteRequest by remember { mutableStateOf<WordlistGenerateRequest?>(null) }
    val outputFormat = runCatching {
        WordlistOutputFormat.valueOf(outputFormatName)
    }.getOrDefault(WordlistOutputFormat.PLAIN_TEXT)

    fun selectOutputFormat(format: WordlistOutputFormat) {
        outputFormatName = format.name
        outputFileName = normalizeWordlistOutputName(outputFileName, format)
    }

    fun submitGenerate(request: WordlistGenerateRequest) {
        val normalizedName = normalizeWordlistOutputName(
            request.outputName,
            request.outputFormat,
        )
        if (managedDestinationAvailable && normalizedName in existingManagedWordlistNames) {
            pendingOverwriteRequest = request.copy(outputName = normalizedName)
        } else {
            onGenerate(
                request.options,
                normalizedName,
                request.outputFormat,
                false,
            )
        }
    }

    val tokens = remember(tokensText) {
        tokensText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    }
    val suffixes = remember(suffixesText) {
        suffixesText.split(Regex("[,;\n]")).map { it.trim() }.filter { it.isNotEmpty() }
    }
    val options = WordlistGeneratorOptions(
        tokens = tokens,
        separator = separator,
        minLength = minLengthText.toIntOrNull() ?: 0,
        maxLength = maxLengthText.toIntOrNull() ?: 0,
        caseVariants = caseVariants,
        leetVariants = leetVariants,
        includeSuffixes = includeSuffixes,
        suffixes = suffixes,
        alphaFirst = alphaFirst,
        deduplicate = deduplicate,
        maxCandidates = maxCandidatesText.toIntOrNull() ?: 0,
    )
    val validationError = options.validationError()
    val estimate = remember(options) { estimateWordlistGeneration(options) }
    val estimateText = remember(estimate.upperBound) {
        if (estimate.upperBound == Long.MAX_VALUE) {
            "Upper bound: more than the candidate limit"
        } else {
            "Upper bound: ${String.format(Locale.US, "%,d", estimate.upperBound)} candidate(s)"
        }
    }
    val examples = remember(options) { buildGeneratorExamples(options) }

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
                        onClick = {
                            minLengthText = "8"
                            maxLengthText = "20"
                            maxCandidatesText = "1000000"
                            caseVariants = false
                            leetVariants = false
                            includeSuffixes = true
                            suffixesText = WordlistGeneratorOptions.DEFAULT_SUFFIXES.joinToString(", ")
                            alphaFirst = true
                            deduplicate = true
                        },
                        enabled = !state.running,
                    ) {
                        Text("Common preset")
                    }
                }
                Text(
                    text = "Common preset: 8–20 chars, alpha-first, suffixes, no case/leet expansion.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
                OutlinedTextField(
                    value = tokensText,
                    onValueChange = { tokensText = it },
                    enabled = !state.running,
                    minLines = 3,
                    maxLines = 6,
                    label = { Text("One token per line") },
                    supportingText = {
                        Text("Up to ${WordlistGeneratorOptions.MAX_TOKENS} tokens.")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = separator,
                    onValueChange = { separator = it.take(WordlistGeneratorOptions.MAX_SEPARATOR_LENGTH) },
                    enabled = !state.running,
                    singleLine = true,
                    label = { Text("Separator") },
                    modifier = Modifier.fillMaxWidth(),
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
                GeneratorToggle("Deduplicate", deduplicate, !state.running) { deduplicate = it }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Example output",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = NrOnSurface,
                )
                Text(
                    text = "Illustrative combinations from the current tokens and options.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                )
                examples.forEach { example ->
                    Text(
                        text = example,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = if (example.isBlank()) NrOnSurfaceVariant else StatusGreen,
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
                OutlinedTextField(
                    value = maxCandidatesText,
                    onValueChange = { maxCandidatesText = it.filter(Char::isDigit).take(7) },
                    enabled = !state.running,
                    singleLine = true,
                    label = { Text("Maximum candidates") },
                    supportingText = {
                        Text("Hard maximum ${WordlistGeneratorOptions.HARD_MAX_CANDIDATES}.")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = estimateText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = if (estimate.exceedsLimit) StatusAmber else NrOnSurfaceVariant,
                )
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
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (state.running || state.generated > 0L || state.completed) {
                    Text(
                        text = "${state.generated} generated · ${state.duplicates} duplicate(s) · " +
                            "${state.skipped} filtered · ${formatBytes(state.bytesWritten)}",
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

    pendingLargeOutput?.let { request ->
        AlertDialog(
            onDismissRequest = { pendingLargeOutput = null },
            title = { Text("Large candidate estimate") },
            text = {
                Text(
                    "$estimateText\n\nGeneration will stop at " +
                        "${request.options.maxCandidates} candidates. Continue?",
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
                        onGenerate(
                            request.options,
                            request.outputName,
                            request.outputFormat,
                            false,
                        )
                    }) {
                        Text("Keep both")
                    }
                    TextButton(onClick = {
                        pendingOverwriteRequest = null
                        onGenerate(
                            request.options,
                            request.outputName,
                            request.outputFormat,
                            true,
                        )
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

private fun buildGeneratorExamples(options: WordlistGeneratorOptions): List<String> {
    val tokens = options.tokens.ifEmpty {
        listOf("word1", "word2", "2026")
    }.take(3)
    val examples = linkedSetOf<String>()
    examples += tokens.joinToString(options.separator)
    if (tokens.size > 1) {
        examples += tokens.reversed().joinToString(options.separator)
    }
    if (options.caseVariants && tokens.isNotEmpty()) {
        examples += tokens.mapIndexed { index, token ->
            if (index == 0) token.replaceFirstChar { it.uppercase() } else token
        }.joinToString(options.separator)
    }
    if (options.leetVariants && tokens.isNotEmpty()) {
        val leet = tokens[0]
            .replace('a', '4')
            .replace('e', '3')
            .replace('i', '1')
            .replace('o', '0')
            .replace('s', '5')
        examples += (listOf(leet) + tokens.drop(1)).joinToString(options.separator)
    }
    val first = examples.firstOrNull().orEmpty()
    if (options.includeSuffixes && first.isNotEmpty()) {
        options.suffixes.take(2).forEach { suffix ->
            examples += "$first$suffix"
        }
    }
    return examples.take(5).toList()
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private data class WordlistGenerateRequest(
    val options: WordlistGeneratorOptions,
    val outputName: String,
    val outputFormat: WordlistOutputFormat,
)
