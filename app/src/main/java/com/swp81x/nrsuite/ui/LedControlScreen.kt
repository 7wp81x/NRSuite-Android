package com.swp81x.nrsuite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.core.led.LED_COLOR_PRESETS
import com.swp81x.nrsuite.core.led.LedColor
import com.swp81x.nrsuite.core.led.LedColorOrder
import com.swp81x.nrsuite.core.led.LedEffect
import com.swp81x.nrsuite.core.led.LedStatus
import com.swp81x.nrsuite.core.led.LedType
import com.swp81x.nrsuite.core.led.parseLedHexColor
import com.swp81x.nrsuite.ui.components.ModuleStatusCard
import com.swp81x.nrsuite.ui.components.ModuleStatusState
import com.swp81x.nrsuite.ui.components.NrAnimatedVisibility
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LedControlScreen(
    status: LedStatus,
    busy: Boolean,
    message: String?,
    messageError: Boolean,
    onRefresh: () -> Unit,
    onSetConfig: (
        type: LedType,
        pin: Int,
        count: Int,
        colorOrder: LedColorOrder,
        brightnessPct: Int,
        applyOnBoot: Boolean,
    ) -> Unit,
    onStartEffect: (
        effect: LedEffect,
        color: LedColor,
        brightnessPct: Int,
        speedMs: Int,
        durationMs: Int,
    ) -> Unit,
    onStopEffect: () -> Unit,
    onClearMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var configExpanded by remember { mutableStateOf(status.type == LedType.NONE || !status.active) }
    var selectedType by remember { mutableStateOf(status.type) }
    var selectedPin by remember { mutableIntStateOf(status.pin) }
    var selectedCount by remember { mutableIntStateOf(status.count) }
    var selectedOrder by remember { mutableStateOf(status.colorOrder) }
    var brightnessPct by remember { mutableFloatStateOf(status.brightnessPct.toFloat()) }
    var applyOnBoot by remember { mutableStateOf(status.applyOnBoot) }

    var selectedEffect by remember {
        mutableStateOf(status.effect.takeIf { it != LedEffect.OFF } ?: LedEffect.SOLID)
    }
    var selectedColor by remember { mutableStateOf(status.color) }
    var hexText by remember { mutableStateOf(status.color.toHex()) }
    var hexError by remember { mutableStateOf(false) }
    var speedMs by remember { mutableFloatStateOf(status.speedMs.coerceAtLeast(status.minSpeedMs).toFloat()) }
    var durationMs by remember { mutableIntStateOf(status.durationMs) }
    var gpioMenu by remember { mutableStateOf(false) }
    var orderMenu by remember { mutableStateOf(false) }

    LaunchedEffect(
        status.type,
        status.pin,
        status.count,
        status.colorOrder,
        status.brightnessPct,
        status.applyOnBoot,
        status.safeGpios,
    ) {
        selectedType = status.type
        selectedPin = if (status.pin >= 0) status.pin else status.safeGpios.firstOrNull() ?: -1
        selectedCount = status.count.coerceIn(1, status.maxPixels)
        selectedOrder = status.colorOrder
        brightnessPct = status.brightnessPct.toFloat()
        applyOnBoot = status.applyOnBoot
    }
    LaunchedEffect(status.color) {
        selectedColor = status.color
        hexText = status.color.toHex()
        hexError = false
    }
    LaunchedEffect(status.effect) {
        if (status.effect != LedEffect.OFF) selectedEffect = status.effect
    }
    LaunchedEffect(status.speedMs, status.minSpeedMs, status.maxSpeedMs) {
        speedMs = status.speedMs.coerceIn(status.minSpeedMs, status.maxSpeedMs).toFloat()
    }
    LaunchedEffect(Unit) { onRefresh() }

    val configured = status.type != LedType.NONE && status.pin >= 0
    val overviewState = when {
        messageError -> ModuleStatusState.ALERT
        status.active -> ModuleStatusState.RUNNING
        configured -> ModuleStatusState.READY
        else -> ModuleStatusState.READY
    }
    val overviewSubtitle = when (status.type) {
        LedType.NONE -> "No LED configured · output off"
        LedType.GPIO -> "GPIO ${status.pin} · ${status.effect.label}"
        LedType.WS2812 -> "WS2812 · GPIO ${status.pin} · ${status.count} px · ${status.effect.label}"
    }
    val lightPreview = Color(
        red = selectedColor.r,
        green = selectedColor.g,
        blue = selectedColor.b,
    )
    val expectedEffectiveBrightness = if (selectedCount <= 0 || brightnessPct <= 0f) {
        0
    } else {
        val cap = maxOf(1, (status.currentCapMa * 100) / (selectedCount.coerceAtLeast(1) * 60))
        min(brightnessPct.roundToInt(), min(status.maxBrightnessPct, cap))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ModuleStatusCard(
            icon = Icons.Default.Lightbulb,
            title = "Status",
            subtitle = overviewSubtitle,
            state = overviewState,
        ) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LedStatusPill(
                    label = status.effect.label,
                    color = if (status.active) StatusGreen else StatusNeutral,
                )
                LedStatusPill(
                    label = "${status.effectiveBrightnessPct}% brightness",
                    color = MaterialTheme.colorScheme.primary,
                )
                LedStatusPill(
                    label = "~${status.estimatedCurrentMa} / ${status.currentCapMa} mA",
                    color = if (status.estimatedCurrentMa > status.currentCapMa) StatusAmber else StatusNeutral,
                )
            }
            if (message != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (messageError) StatusRed else StatusGreen,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearMessage) {
                        Text("Dismiss")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Configuration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { configExpanded = !configExpanded },
                        enabled = !busy,
                    ) {
                        Icon(
                            imageVector = if (configExpanded) {
                                Icons.Default.ExpandLess
                            } else {
                                Icons.Default.ExpandMore
                            },
                            contentDescription = if (configExpanded) {
                                "Collapse LED configuration"
                            } else {
                                "Expand LED configuration"
                            },
                        )
                    }
                }
                NrAnimatedVisibility(visible = configExpanded) {
                    Text(
                        text = "LED type",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        LedType.entries.forEach { type ->
                            NrFilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    selectedType = type
                                    if (type != LedType.NONE && selectedPin < 0) {
                                        selectedPin = status.safeGpios.firstOrNull() ?: -1
                                    }
                                    if (type == LedType.GPIO) selectedCount = 1
                                },
                                label = type.label,
                                enabled = !busy,
                            )
                        }
                    }

                    if (selectedType != LedType.NONE) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "GPIO",
                            style = MaterialTheme.typography.labelMedium,
                            color = NrOnSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box {
                            OutlinedButton(
                                onClick = { gpioMenu = true },
                                enabled = !busy && status.safeGpios.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (selectedPin >= 0) "GPIO $selectedPin" else "Select safe GPIO",
                                    modifier = Modifier.weight(1f),
                                    fontFamily = FontFamily.Monospace,
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose LED GPIO")
                            }
                            DropdownMenu(
                                expanded = gpioMenu,
                                onDismissRequest = { gpioMenu = false },
                            ) {
                                status.safeGpios.forEach { gpio ->
                                    DropdownMenuItem(
                                        text = { Text("GPIO $gpio", fontFamily = FontFamily.Monospace) },
                                        onClick = {
                                            selectedPin = gpio
                                            gpioMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (selectedType == LedType.WS2812) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Pixel count",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = "1–${status.maxPixels} pixels · ${selectedCount * 60} mA max at full white",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { selectedCount = (selectedCount - 1).coerceAtLeast(1) },
                                enabled = !busy && selectedCount > 1,
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease pixel count")
                            }
                            Text(
                                text = selectedCount.toString(),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                            )
                            IconButton(
                                onClick = { selectedCount = (selectedCount + 1).coerceAtMost(status.maxPixels) },
                                enabled = !busy && selectedCount < status.maxPixels,
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase pixel count")
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Color order",
                            style = MaterialTheme.typography.labelMedium,
                            color = NrOnSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box {
                            OutlinedButton(
                                onClick = { orderMenu = true },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = selectedOrder.wireName,
                                    modifier = Modifier.weight(1f),
                                    fontFamily = FontFamily.Monospace,
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose color order")
                            }
                            DropdownMenu(
                                expanded = orderMenu,
                                onDismissRequest = { orderMenu = false },
                            ) {
                                LedColorOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.wireName,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                        },
                                        onClick = {
                                            selectedOrder = order
                                            orderMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Brightness",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${brightnessPct.roundToInt()}% requested · " +
                                    "effective ${expectedEffectiveBrightness}% after current cap",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                        Text(
                            text = "${brightnessPct.roundToInt()}%",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                        )
                    }
                    Slider(
                        value = brightnessPct,
                        onValueChange = { brightnessPct = it },
                        valueRange = 0f..status.maxBrightnessPct.toFloat(),
                        enabled = !busy,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Restore on boot",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Reapply the last saved effect after the ESP32 starts. Off by default.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = applyOnBoot,
                            onCheckedChange = { applyOnBoot = it },
                            enabled = !busy,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onSetConfig(
                                selectedType,
                                if (selectedType == LedType.NONE) -1 else selectedPin,
                                if (selectedType == LedType.GPIO) 1 else selectedCount,
                                selectedOrder,
                                brightnessPct.roundToInt(),
                                applyOnBoot,
                            )
                        },
                        enabled = !busy &&
                            (selectedType == LedType.NONE || selectedPin >= 0),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (busy) "Applying…" else "Apply configuration")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = "Effects",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                if (status.type == LedType.NONE) {
                    Text(
                        text = "Choose and apply an LED type before starting an effect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Effect",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        LedEffect.entries.forEach { effect ->
                            NrFilterChip(
                                selected = selectedEffect == effect,
                                onClick = { selectedEffect = effect },
                                label = effect.label,
                                enabled = !busy,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Color",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LED_COLOR_PRESETS.forEach { preset ->
                            val selected = preset.color == selectedColor
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Color(
                                            red = preset.color.r,
                                            green = preset.color.g,
                                            blue = preset.color.b,
                                        ),
                                    )
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                width = 2.dp,
                                                color = MaterialTheme.colorScheme.primary,
                                                shape = CircleShape,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable(enabled = !busy) {
                                        selectedColor = preset.color
                                        hexText = preset.color.toHex()
                                        hexError = false
                                    },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { value ->
                            hexText = value.take(9)
                            val parsed = parseLedHexColor(hexText)
                            hexError = parsed == null
                            if (parsed != null) selectedColor = parsed
                        },
                        label = { Text("Custom color (#RRGGBB)") },
                        singleLine = true,
                        isError = hexError,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        supportingText = {
                            Text(
                                text = if (hexError) {
                                    "Enter a 6-digit hex color, e.g. #FF8000"
                                } else {
                                    "R ${selectedColor.r} · G ${selectedColor.g} · B ${selectedColor.b}"
                                },
                                fontFamily = FontFamily.Monospace,
                            )
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(lightPreview),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (selectedEffect != LedEffect.SOLID) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Speed",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = "Effect cycle / step interval",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NrOnSurfaceVariant,
                                )
                            }
                            Text(
                                text = "${speedMs.roundToInt()} ms",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                            )
                        }
                        Slider(
                            value = speedMs,
                            onValueChange = { speedMs = it },
                            valueRange = status.minSpeedMs.toFloat()..status.maxSpeedMs.toFloat(),
                            enabled = !busy,
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Duration",
                        style = MaterialTheme.typography.labelMedium,
                        color = NrOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        listOf(0 to "Until stopped", 10_000 to "10 s", 30_000 to "30 s", 60_000 to "60 s")
                            .forEach { (value, label) ->
                                NrFilterChip(
                                    selected = durationMs == value,
                                    onClick = { durationMs = value },
                                    label = label,
                                    enabled = !busy,
                                )
                            }
                    }

                    if (selectedType == LedType.WS2812) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Power safety: use an external 5 V supply with a common ground. " +
                                "Firmware clamps brightness to the ${status.currentCapMa} mA estimate.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                onStartEffect(
                                    selectedEffect,
                                    selectedColor,
                                    brightnessPct.roundToInt(),
                                    speedMs.roundToInt(),
                                    durationMs,
                                )
                            },
                            enabled = !busy && selectedEffect != LedEffect.OFF && configured,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (busy) "Working…" else "Start effect")
                        }
                        OutlinedButton(
                            onClick = onStopEffect,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Stop")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedStatusPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(99.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
