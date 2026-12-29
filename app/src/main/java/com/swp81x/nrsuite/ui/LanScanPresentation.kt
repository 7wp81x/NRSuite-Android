package com.swp81x.nrsuite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanHostRole
import com.swp81x.nrsuite.core.lanscan.lanServiceName

/**
 * Single source of truth for LAN role colors. The same values are used by the
 * host-row role pill and the topology node circles.
 */
fun lanRoleColor(role: LanHostRole): Color = when (role) {
    LanHostRole.GATEWAY -> Color(0xFFFBBF24) // Amber
    LanHostRole.ROUTER -> Color(0xFFFB923C) // Orange
    LanHostRole.SERVER -> Color(0xFF60A5FA) // Blue
    LanHostRole.CAMERA -> Color(0xFFFB7185) // Rose
    LanHostRole.PRINTER -> Color(0xFF2DD4BF) // Teal
    LanHostRole.NAS -> Color(0xFF818CF8) // Indigo
    LanHostRole.PHONE -> Color(0xFF22D3EE) // Cyan
    LanHostRole.IOT -> Color(0xFF4ADE80) // Green
    LanHostRole.UNKNOWN -> Color(0xFF94A3B8) // Slate gray
}

fun lanHostRolePillLabel(role: LanHostRole): String = role.shortLabel

fun lanHostPortCountLabel(portCount: Int): String =
    "$portCount port${if (portCount == 1) "" else "s"}"

fun lanHostPortsSummary(host: LanHostResult): String = if (host.openPorts.isEmpty()) {
    "No open ports"
} else {
    host.openPorts.joinToString(" · ") { port -> "$port ${lanServiceName(port)}" }
}

enum class LanTopologyFilter(val label: String) {
    ALL("All"),
    WITH_PORTS("With ports"),
    GATEWAY("Gateway"),
    ROUTER("Router"),
    SERVER("Server"),
    CAMERA("Camera"),
    PRINTER("Printer"),
    NAS("NAS"),
    PHONE("Phone"),
    IOT("IoT"),
    UNKNOWN("Unknown"),
    ;

    fun matches(host: LanHostResult): Boolean = when (this) {
        ALL -> true
        WITH_PORTS -> host.openPorts.isNotEmpty()
        GATEWAY -> host.isGateway || host.role == LanHostRole.GATEWAY
        ROUTER -> host.role == LanHostRole.ROUTER
        SERVER -> host.role == LanHostRole.SERVER
        CAMERA -> host.role == LanHostRole.CAMERA
        PRINTER -> host.role == LanHostRole.PRINTER
        NAS -> host.role == LanHostRole.NAS
        PHONE -> host.role == LanHostRole.PHONE
        IOT -> host.role == LanHostRole.IOT
        UNKNOWN -> host.role == LanHostRole.UNKNOWN
    }
}

fun filterLanHosts(
    hosts: List<LanHostResult>,
    filter: LanTopologyFilter,
): List<LanHostResult> = if (filter == LanTopologyFilter.ALL) hosts else hosts.filter(filter::matches)

private val LanPillTextStyle
    @Composable get() = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontFamily = FontFamily.Monospace,
    )

/** Tinted, borderless, monospace role chip shared by host rows and details. */
@Composable
fun LanRolePill(
    role: LanHostRole,
    modifier: Modifier = Modifier,
) {
    val color = lanRoleColor(role)
    Text(
        text = lanHostRolePillLabel(role),
        style = LanPillTextStyle,
        color = color,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

/** Compact tinted value pill; no outline, matching the shared Wi-Fi pill language. */
@Composable
fun LanValuePill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = LanPillTextStyle,
        color = color,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}
