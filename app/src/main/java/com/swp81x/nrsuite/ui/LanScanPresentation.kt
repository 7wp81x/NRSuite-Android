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
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusRed

/**
 * Single source of truth for LAN role colors. The same values are used by the
 * host-row role pill and the topology node circles.
 */
fun lanRoleColor(role: LanHostRole): Color = when (role) {
    LanHostRole.GATEWAY -> Color(0xFFFBBF24) // Amber
    LanHostRole.ROUTER -> Color(0xFFFB923C) // Orange
    LanHostRole.SERVER -> Color(0xFFA3E635) // Lime
    LanHostRole.CAMERA -> Color(0xFFFB7185) // Rose
    LanHostRole.PRINTER -> Color(0xFF2DD4BF) // Teal
    LanHostRole.NAS -> Color(0xFF818CF8) // Indigo
    LanHostRole.PHONE -> Color(0xFF22D3EE) // Cyan
    LanHostRole.IOT -> Color(0xFFE879F9) // Fuchsia
    LanHostRole.UNKNOWN -> Color(0xFF94A3B8) // Slate gray
}

/** Semantic color for a displayed host latency value. */
@Composable
fun lanLatencyPillColor(latencyMs: Long): Color = when {
    latencyMs <= 80L -> StatusGreen
    latencyMs <= 180L -> StatusAmber
    else -> StatusRed
}

/** Color-code open-port service satellites by service family in host focus. */
fun lanServiceColor(port: Int): Color = when (port) {
    80, 81, 443, 8000, 8080, 8443, 8899 -> Color(0xFF60A5FA) // Web
    554, 8554, 34567 -> Color(0xFFFB7185) // Camera / DVR
    22, 23, 3389 -> Color(0xFFA78BFA) // Remote access
    53, 5353, 1883, 8883 -> Color(0xFF4ADE80) // Discovery / IoT
    139, 445, 515, 548, 631, 2049, 9100 -> Color(0xFF2DD4BF) // File / print
    1433, 3306, 5432, 6379, 27017 -> Color(0xFFFB923C) // Database
    else -> Color(0xFF94A3B8)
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
