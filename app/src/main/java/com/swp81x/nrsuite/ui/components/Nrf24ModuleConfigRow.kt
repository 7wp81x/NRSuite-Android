package com.swp81x.nrsuite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.ui.theme.NrOnSurfaceVariant
import com.swp81x.nrsuite.ui.theme.NrOutline
import com.swp81x.nrsuite.ui.theme.NrSurfaceVariant

@Composable
fun Nrf24ModuleConfigRow(
    profileLabel: String,
    onOpenConfig: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Nrf24StatusChip(profileLabel)
        Spacer(Modifier.weight(1f))
        NrQuietButton(
            text = "NRF24 Config",
            onClick = onOpenConfig,
            leadingIcon = Icons.Default.Tune,
            compact = true,
        )
    }
}

@Composable
private fun Nrf24StatusChip(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = NrOnSurfaceVariant,
        modifier = Modifier
            .background(NrSurfaceVariant, RoundedCornerShape(7.dp))
            .border(0.5.dp, NrOutline, RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    )
}
