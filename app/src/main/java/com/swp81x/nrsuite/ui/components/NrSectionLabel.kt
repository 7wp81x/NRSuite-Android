package com.swp81x.nrsuite.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import java.util.Locale

/**
 * Shared overline-style label for section/subtitle headings above controls.
 * Call sites pass natural text; the component owns casing, typography, and
 * muted color so scanning modules stay visually consistent.
 */
@Composable
fun NrSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
        color = NrOnSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier,
    )
}
