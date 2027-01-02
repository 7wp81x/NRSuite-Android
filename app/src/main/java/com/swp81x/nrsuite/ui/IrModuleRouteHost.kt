package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.feature.ir.IrSearchCandidate
import com.swp81x.nrsuite.feature.ir.presentation.IrConfigRoute
import com.swp81x.nrsuite.feature.ir.presentation.IrJammerRoute
import com.swp81x.nrsuite.feature.ir.presentation.IrReceiverRoute
import com.swp81x.nrsuite.feature.ir.presentation.IrRemotesRoute
import com.swp81x.nrsuite.feature.ir.presentation.IrSearchRoute

/**
 * Composition-root adapter that collects app-owned storage/network state and
 * delegates IR screens to :feature:ir presentation routes.
 */
@Composable
internal fun IrModuleRouteHost(
    viewModel: MainViewModel,
    activeModuleId: String,
    openedFromFinder: Boolean,
    onOpenRemote: (String) -> Unit,
    onOpenMarkedRemote: (IrSearchCandidate) -> Unit,
    onChooseRootDirectory: () -> Unit,
) {
    val irFeature = viewModel.irFeature
    val support = rememberIrRouteSupport(viewModel)
    when (activeModuleId) {
        "ir" -> IrRemotesRoute(
            irFeature = irFeature,
            support = support,
            openedFromFinder = openedFromFinder,
            onOpenRemote = onOpenRemote,
        )
        "ir_search" -> IrSearchRoute(
            irFeature = irFeature,
            onOpenMarkedRemote = onOpenMarkedRemote,
        )
        "ir_receiver" -> IrReceiverRoute(
            irFeature = irFeature,
            support = support,
        )
        "ir_jammer" -> IrJammerRoute(
            irFeature = irFeature,
            support = support,
        )
        "ir_config" -> {
            val exportDirectoryName by viewModel.exportDirectoryName.collectAsState()
            val storageAccessIssue by viewModel.storageAccessIssue.collectAsState()
            val connectionState by viewModel.connectionState.collectAsState()
            val networkModeProfile by viewModel.networkModeProfile.collectAsState()
            val activeNetworkDeviceId by viewModel.activeNetworkDeviceId.collectAsState()
            IrConfigRoute(
                irFeature = irFeature,
                support = support,
                exportDirectoryName = exportDirectoryName,
                storageAccessIssue = storageAccessIssue,
                esp32 = connectionState as? ConnectionState.Connected,
                pairedRemoteTargetId = networkModeProfile.expectedDeviceId
                    .ifBlank { activeNetworkDeviceId.orEmpty() },
                remoteTargetLabel = networkModeProfile.expectedDeviceId,
                onChooseRootDirectory = onChooseRootDirectory,
                onCheckRemoteApi = viewModel::checkNetworkApi,
            )
        }
    }
}
