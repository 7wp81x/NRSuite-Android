package com.swp81x.nrsuite.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Shared target-scan control.
 *
 * The active branch is intentionally driven only by [scanActive]. Once the
 * user presses Stop, the button must return to its idle state immediately even
 * if an in-flight one-shot scan pass is still winding down.
 */
@Composable
fun TargetScanButton(
    scanActive: Boolean,
    @Suppress("UNUSED_PARAMETER") scanning: Boolean,
    enabled: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    idleLabel: String = "Scan WiFi networks",
    modifier: Modifier = Modifier,
) {
    if (scanActive) {
        OutlinedButton(
            onClick = onStopScan,
            enabled = enabled,
            modifier = modifier,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
                disabledContentColor = MaterialTheme.colorScheme.error.copy(alpha = 0.50f),
            ),
        ) {
            ScanningStopIcon(
                contentDescription = "Stop scan",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.width(6.dp))
            Text("Stop scan")
        }
    } else {
        OutlinedButton(
            onClick = onStartScan,
            enabled = enabled,
            modifier = modifier,
        ) {
            ScanButtonContent(
                scanning = false,
                idleLabel = idleLabel,
            )
        }
    }
}
