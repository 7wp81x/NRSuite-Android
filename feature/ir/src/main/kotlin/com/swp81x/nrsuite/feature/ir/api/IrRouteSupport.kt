package com.swp81x.nrsuite.feature.ir.api

import com.swp81x.nrsuite.core.session.ConnectionState

/**
 * App-composed IR route support derived from USB, remote API, and IR
 * capability state. Produced by `:app` and consumed by feature routes/screens.
 */
data class IrRouteSupport(
    val connected: ConnectionState.Connected?,
    val deviceFeatures: Set<String>,
    val remoteIrReady: Boolean,
    val remoteIrConfigReady: Boolean,
    val replayBackendAvailable: Boolean,
    val txChipLabel: String,
    val rxChipLabel: String,
)
