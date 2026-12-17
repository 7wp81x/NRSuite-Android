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
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Remove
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
import com.swp81x.nrsuite.core.led.LED_EFFECT_CHOICES
import com.swp81x.nrsuite.core.led.LedApplyRequest
import com.swp81x.nrsuite.core.led.LedColor
import com.swp81x.nrsuite.core.led.LedColorOrder
import com.swp81x.nrsuite.core.led.LedEffect
import com.swp81x.nrsuite.core.led.LedStatus
import com.swp81x.nrsuite.core.led.LedTargetOption
import com.swp81x.nrsuite.core.led.LedType
import com.swp81x.nrsuite.core.led.LedUiMode
import com.swp81x.nrsuite.core.led.ledEffectiveBrightnessPct
import com.swp81x.nrsuite.core.led.ledEstimatedCurrentMa
import com.swp81x.nrsuite.core.led.parseLedHexColor
import com.swp81x.nrsuite.ui.components.ModuleStatusCard
import com.swp81x.nrsuite.ui.components.ModuleStatusState
import com.swp81x.nrsuite.ui.components.NrFilterChip
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrSurface
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LedControlScreen(
    status: LedStatus,
    targets: List<LedTargetOption>,
    selectedTarget: LedTargetOption?,
    busy: Boolean,
    message: String?,
    messageError: Boolean,
    onSelectTarget: (String) -> Unit,
    onApply: (LedApplyRequest) -> Unit,
    onClearMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetAvailable = selectedTarget != null
    var selectedMode by remember { mutableStateOf(LedUiMode.fromStatus(status)) }
    var lastHardwareType by remember { mutableStateOf(status.type) }
    var selectedPin by remember {
        mutableIntStateOf(
            when {
                status.pin >= 0 && status.pin in status.safeGpios -> status.pin
                status.builtinRgbGpio in status.safeGpios -> status.builtinRgbGpio
                else -> status.safeGpios.firstOrNull() ?: -1
            },
        )
    }
    var selectedCount by remember { mutableIntStateOf(status.count.coerceIn(1, status.maxPixels)) }
    var selectedOrder by remember { mutableStateOf(status.colorOrder) }
    var brightnessPct by remember {
        mutableFloatStateOf(status.brightnessPct.coerceIn(0, status.maxBrightnessPct).toFloat())
    }
    var enableOnBoot by remember { mutableStateOf(status.applyOnBoot) }
    var selectedEffect by remember {
        mutableStateOf(status.effect.takeIf { it != LedEffect.OFF } ?: LedEffect.SOLID)
    }
    var selectedColor by remember { mutableStateOf(status.color) }
    var hexText by remember { mutableStateOf(status.color.toHex()) }
    var hexError by remember { mutableStateOf(false) }
    var speedMs by remember {
        mutableFloatStateOf(
            status.speedMs.coerceIn(status.minSpeedMs, status.maxSpeedMs).toFloat(),
        )
    }
    var durationMs by remember { mutableIntStateOf(status.durationMs) }
    var targetMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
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
        status.builtinRgbGpio,
        status.maxPixels,
        status.maxBrightnessPct,
    ) {
        if (status.type != LedType.NONE) {
            selectedPin = status.pin
            selectedCount = status.count.coerceIn(1, status.maxPixels)
            selectedOrder = status.colorOrder
            lastHardwareType = status.type
        } else if (selectedPin < 0 || selectedPin !in status.safeGpios) {
            selectedPin = status.builtinRgbGpio.takeIf { it in status.safeGpios }
                ?: status.safeGpios.firstOrNull() ?: -1
        }
        brightnessPct = status.brightnessPct
            .coerceIn(0, status.maxBrightnessPct)
            .toFloat()
        enableOnBoot = status.applyOnBoot
    }
    LaunchedEffect(status.effect, status.type) {
        if (status.effect != LedEffect.OFF && status.type != LedType.NONE) {
            selectedMode = LedUiMode.fromStatus(status)
            selectedEffect = status.effect
            lastHardwareType = status.type
        } else {
            selectedMode = LedUiMode.OFF
        }
    }
    LaunchedEffect(status.color) {
        selectedColor = status.color
        hexText = status.color.toHex()
        hexError = false
    }
    LaunchedEffect(status.speedMs, status.minSpeedMs, status.maxSpeedMs) {
        speedMs = status.speedMs.coerceIn(status.minSpeedMs, status.maxSpeedMs).toFloat()
    }
    LaunchedEffect(status.durationMs, status.maxDurationMs) {
        durationMs = status.durationMs.coerceIn(0, status.maxDurationMs)
    }

    fun defaultPinFor(type: LedType): Int {
        if (type == LedType.WS2812 &&
            status.builtinRgbGpio >= 0 &&
            status.builtinRgbGpio in status.safeGpios
        ) {
            return status.builtinRgbGpio
        }
        return status.safeGpios.firstOrNull() ?: -1
    }

    fun buildRequest(
        mode: LedUiMode = selectedMode,
        pin: Int = selectedPin,
        count: Int = selectedCount,
        order: LedColorOrder = selectedOrder,
        brightness: Int = brightnessPct.roundToInt(),
        boot: Boolean = enableOnBoot,
        effect: LedEffect = selectedEffect,
        color: LedColor = selectedColor,
        speed: Int = speedMs.roundToInt(),
        duration: Int = durationMs,
    ): LedApplyRequest {
        val hardwareType = if (mode == LedUiMode.OFF) {
            status.type.takeIf { it != LedType.NONE } ?: lastHardwareType
        } else {
            mode.hardwareType ?: LedType.NONE
        }
        val activePin = if (hardwareType == LedType.NONE) {
            -1
        } else if (pin >= 0 && pin in status.safeGpios) {
            pin
        } else {
            defaultPinFor(hardwareType)
        }
        val activeEffect = if (mode == LedUiMode.OFF) LedEffect.OFF else effect
        return LedApplyRequest(
            type = hardwareType,
            pin = activePin,
            count = if (hardwareType == LedType.GPIO) 1 else count.coerceIn(1, status.maxPixels),
            colorOrder = order,
            brightnessPct = brightness.coerceIn(0, status.maxBrightnessPct),
            applyOnBoot = boot,
            effect = activeEffect,
            color = color,
            speedMs = speed.coerceIn(status.minSpeedMs, status.maxSpeedMs),
            durationMs = duration.coerceIn(0, status.maxDurationMs),
        )
    }

    fun submitRequest(
        mode: LedUiMode = selectedMode,
        pin: Int = selectedPin,
        count: Int = selectedCount,
        order: LedColorOrder = selectedOrder,
        brightness: Int = brightnessPct.roundToInt(),
        boot: Boolean = enableOnBoot,
        effect: LedEffect = selectedEffect,
        color: LedColor = selectedColor,
        speed: Int = speedMs.roundToInt(),
        duration: Int = durationMs,
    ) {
        if (!targetAvailable) return
        val request = buildRequest(
            mode = mode,
            pin = pin,
            count = count,
            order = order,
            brightness = brightness,
            boot = boot,
            effect = effect,
            color = color,
            speed = speed,
            duration = duration,
        )
        if (request.type != LedType.NONE && request.pin < 0) return
        onApply(request)
    }

    val powerOn = selectedMode != LedUiMode.OFF
    val displayHardwareType = when {
        selectedMode == LedUiMode.WS2812 -> LedType.WS2812
        selectedMode == LedUiMode.GPIO -> LedType.GPIO
        status.type != LedType.NONE -> status.type
        else -> lastHardwareType
    }
    val displayCount = if (displayHardwareType == LedType.WS2812) selectedCount else 1
    val effectiveBrightness = if (!powerOn) {
        0
    } else {
        ledEffectiveBrightnessPct(
            requestedPct = brightnessPct.roundToInt(),
            pixelCount = displayCount,
            maxBrightnessPct = status.maxBrightnessPct,
            currentCapMa = status.currentCapMa,
        )
    }
    val estimatedCurrentMa = if (!powerOn) {
        0
    } else if (selectedEffect == LedEffect.RAINBOW || selectedEffect == LedEffect.COLOR_CYCLE) {
        ledEstimatedCurrentMa(
            pixelCount = displayCount,
            color = LedColor(255, 255, 255),
            effectiveBrightnessPct = effectiveBrightness,
        )
    } else {
        ledEstimatedCurrentMa(
            pixelCount = displayCount,
            color = selectedColor,
            effectiveBrightnessPct = effectiveBrightness,
        )
    }
    val lightPreview = Color(
        red = selectedColor.r,
        green = selectedColor.g,
        blue = selectedColor.b,
    )
    val overviewState = when {
        !targetAvailable || messageError -> ModuleStatusState.ALERT
        powerOn -> ModuleStatusState.RUNNING
        else -> ModuleStatusState.READY
    }
    val overviewSubtitle = when {
        !targetAvailable -> "No LED target available"
        !powerOn -> "Off · ${selectedTarget?.label.orEmpty()}"
        displayHardwareType == LedType.WS2812 ->
            "WS2812 · GPIO $selectedPin · $displayCount px · ${selectedEffect.label}"
        else -> "GPIO · GPIO $selectedPin · ${selectedEffect.label}"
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
            if (targets.size > 1) {
                Box {
                    OutlinedButton(
                        onClick = { targetMenu = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = selectedTarget?.label ?: "Select LED target",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            selectedTarget?.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NrOnSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose LED target")
                    }
                    DropdownMenu(
                        expanded = targetMenu,
                        onDismissRequest = { targetMenu = false },
                    ) {
                        targets.forEach { target ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(target.label)
                                        Text(
                                            text = target.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NrOnSurfaceVariant,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                },
                                onClick = {
                                    targetMenu = false
                                    onSelectTarget(target.id)
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            } else if (selectedTarget != null) {
                Text(
                    text = "Target: ${selectedTarget.label} · ${selectedTarget.detail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(8.dp))
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LedStatusPill(
                    label = if (powerOn) selectedEffect.label else "Off",
                    color = if (powerOn) StatusGreen else StatusNeutral,
                )
                LedStatusPill(
                    label = "$effectiveBrightness% effective",
                    color = MaterialTheme.colorScheme.primary,
                )
                LedStatusPill(
                    label = "~$estimatedCurrentMa / ${status.currentCapMa} mA",
                    color = if (estimatedCurrentMa > status.currentCapMa) StatusAmber else StatusNeutral,
                )
            }

            if (powerOn || status.color != LedColor(0, 0, 0)) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(lightPreview),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = selectedColor.toHex(),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "R ${selectedColor.r} · G ${selectedColor.g} · B ${selectedColor.b}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NrOnSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            if (busy) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Syncing LED state…",
                    style = MaterialTheme.typography.labelSmall,
                    color = NrOnSurfaceVariant,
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

        if (!targetAvailable) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NrSurface),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        text = "LED output",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "No LED-capable ESP32 is connected over USB or paired for Remote API control.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NrOnSurfaceVariant,
                    )
                }
            }
        } else {

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = NrSurface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = "LED output",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "LED type",
                    style = MaterialTheme.typography.labelMedium,
                    color = NrOnSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Box {
                    OutlinedButton(
                        onClick = { typeMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = selectedMode.label,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose LED type")
                    }
                    DropdownMenu(
                        expanded = typeMenu,
                        onDismissRequest = { typeMenu = false },
                    ) {
                        LedUiMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                onClick = {
                                    typeMenu = false
                                    if (mode == LedUiMode.OFF) {
                                        selectedMode = LedUiMode.OFF
                                        submitRequest(mode = LedUiMode.OFF)
                                        return@DropdownMenuItem
                                    }
                                    val newType = mode.hardwareType ?: return@DropdownMenuItem
                                    val previousHardware = lastHardwareType
                                    val newPin = when {
                                        status.type == newType && status.pin in status.safeGpios ->
                                            status.pin
                                        previousHardware == newType && selectedPin in status.safeGpios ->
                                            selectedPin
                                        else -> defaultPinFor(newType)
                                    }
                                    selectedMode = mode
                                    lastHardwareType = newType
                                    selectedPin = newPin
                                    if (selectedEffect == LedEffect.OFF) {
                                        selectedEffect = LedEffect.SOLID
                                    }
                                    submitRequest(
                                        mode = mode,
                                        pin = newPin,
                                        effect = selectedEffect,
                                    )
                                },
                            )
                        }
                    }
                }

                if (selectedMode != LedUiMode.OFF) {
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
                            enabled = status.safeGpios.isNotEmpty(),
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
                                        gpioMenu = false
                                        selectedPin = gpio
                                        submitRequest(pin = gpio)
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Enable on boot",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Turn the last saved LED effect back on after the ESP32 starts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NrOnSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = enableOnBoot,
                            onCheckedChange = { checked ->
                                enableOnBoot = checked
                                submitRequest(boot = checked)
                            },
                        )
                    }

                    if (selectedMode == LedUiMode.WS2812) {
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
                                onClick = {
                                    val count = (selectedCount - 1).coerceAtLeast(1)
                                    selectedCount = count
                                    submitRequest(count = count)
                                },
                                enabled = selectedCount > 1,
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
                                onClick = {
                                    val count = (selectedCount + 1).coerceAtMost(status.maxPixels)
                                    selectedCount = count
                                    submitRequest(count = count)
                                },
                                enabled = selectedCount < status.maxPixels,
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
                                            orderMenu = false
                                            selectedOrder = order
                                            submitRequest(order = order)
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
                                    "$effectiveBrightness% effective after current cap",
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
                        onValueChangeFinished = {
                            submitRequest(brightness = brightnessPct.roundToInt())
                        },
                        valueRange = 0f..status.maxBrightnessPct.toFloat(),
                    )
                }
            }
        }

        if (selectedMode != LedUiMode.OFF) {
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
                    Spacer(Modifier.height(6.dp))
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
                        LED_EFFECT_CHOICES.forEach { effect ->
                            NrFilterChip(
                                selected = selectedEffect == effect,
                                onClick = {
                                    selectedEffect = effect
                                    submitRequest(effect = effect)
                                },
                                label = effect.label,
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
                                    .clickable {
                                        selectedColor = preset.color
                                        hexText = preset.color.toHex()
                                        hexError = false
                                        submitRequest(color = preset.color)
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
                            if (parsed != null) {
                                selectedColor = parsed
                                submitRequest(color = parsed)
                            }
                        },
                        label = { Text("Custom color (#RRGGBB)") },
                        singleLine = true,
                        isError = hexError,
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
                            onValueChangeFinished = {
                                submitRequest(speed = speedMs.roundToInt())
                            },
                            valueRange = status.minSpeedMs.toFloat()..status.maxSpeedMs.toFloat(),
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
                                    onClick = {
                                        durationMs = value
                                        submitRequest(duration = value)
                                    },
                                    label = label,
                                )
                            }
                    }

                    if (selectedMode == LedUiMode.WS2812) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Power safety: use an external 5 V supply with a common ground. " +
                                "Firmware clamps brightness to the ${status.currentCapMa} mA estimate.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NrOnSurfaceVariant,
                        )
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
