package com.swp81x.nrsuite.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.swp81x.nrsuite.ui.theme.NrOnSurface

/**
 * Shared label for a control/setting row that has a pill, switch, or stepper
 * on the right. Keeps row labels distinct from [NrSectionLabel] overlines.
 */
@Composable
fun NrRowLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = NrOnSurface,
        modifier = modifier,
    )
}
