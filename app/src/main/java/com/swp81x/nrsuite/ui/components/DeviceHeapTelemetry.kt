package com.swp81x.nrsuite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed
import java.util.Locale

private fun formatHeapBytes(bytes: Int): String = when {
    bytes <= 0 -> "—"
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MiB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.US, "%.1f KiB", bytes / 1024.0)
}

@Composable
private fun heapColor(heapBytes: Int, largestBlockBytes: Int) = when {
    heapBytes <= 0 -> NrOnSurfaceVariant
    heapBytes < 20 * 1024 || largestBlockBytes in 1 until 8 * 1024 -> StatusRed
    heapBytes < 35 * 1024 || largestBlockBytes in 1 until 15 * 1024 -> StatusAmber
    else -> StatusGreen
}

@Composable
fun DeviceHeapTelemetryRow(
    heapBytes: Int,
    largestBlockBytes: Int,
    modifier: Modifier = Modifier,
) {
    if (heapBytes <= 0 && largestBlockBytes <= 0) return
    val color = heapColor(heapBytes, largestBlockBytes)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(NrSurfaceVariant, RoundedCornerShape(9.dp))
            .border(0.5.dp, NrOutline, RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        HeapMetric("HEAP", formatHeapBytes(heapBytes), color)
        HeapMetric("LARGEST BLOCK", formatHeapBytes(largestBlockBytes), color)
    }
}

@Composable
private fun HeapMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NrOnSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = color,
        )
    }
}
