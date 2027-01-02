package com.swp81x.nrsuite

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.session.NrSession
import com.swp81x.nrsuite.feature.ir.api.IrFeatureHost
import com.swp81x.nrsuite.feature.ir.api.IrRemoteHttpResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Wires MainViewModel's existing storage, USB session, and Remote Mode API
 * helpers into :feature:ir.
 *
 * The IR feature itself does not depend on MainViewModel or app-only models.
 */
internal class MainViewModelIrHost(
    private val viewModel: MainViewModel,
) : IrFeatureHost {
    override val appContext: Context
        get() = viewModel.app
    override val scope: CoroutineScope
        get() = viewModel.scope
    override val preferences: SharedPreferences
        get() = viewModel.preferences
    override val rootDirectory: StateFlow<Uri?>
        get() = viewModel.exportDirectory
    override val storageAccessIssue: StateFlow<String?>
        get() = viewModel.storageAccessIssue

    override fun ensureStorageAccess(message: String): Boolean =
        viewModel.ensureStorageAccessOrPrompt(message)

    override fun requireRootDirectory() {
        viewModel._requiresRootDirectory.value = true
    }

    override fun showToast(message: String) {
        viewModel._toastMessage.value = message
    }

    override fun queryDocumentDisplayName(uri: Uri): String? =
        viewModel.queryDocumentDisplayNameImpl(uri)

    override fun queryDocumentSize(uri: Uri): Long =
        viewModel.queryDocumentSizeImpl(uri)

    override fun currentSession(): NrSession? = viewModel.session

    override fun isNetworkApiReady(): Boolean =
        viewModel.networkApiCheck.value.kind == NetworkApiCheckKind.READY

    override fun networkApiFeatures(): Set<String> =
        viewModel.networkApiCheck.value.features

    override fun hasRemotePortalConnection(): Boolean =
        viewModel.remotePortalConnection() != null

    override fun requestNetworkApiCheck() {
        viewModel.checkNetworkApiImpl()
    }

    override suspend fun remoteGetJson(
        path: String,
        timeoutMs: Int,
    ): IrRemoteHttpResult? {
        val connection = viewModel.remotePortalConnection() ?: return null
        val response = viewModel.remotePortalHttpRequest(
            connection = connection,
            method = "GET",
            path = path,
            timeoutMs = timeoutMs,
        ) ?: return null
        return IrRemoteHttpResult(code = response.code, body = response.body)
    }

    override suspend fun remotePostJson(
        path: String,
        body: JSONObject,
        timeoutMs: Int,
    ): IrRemoteHttpResult? {
        val connection = viewModel.remotePortalConnection() ?: return null
        val response = viewModel.remoteApiPostJson(
            connection = connection,
            path = path,
            body = body,
            timeoutMs = timeoutMs,
        ) ?: return null
        return IrRemoteHttpResult(code = response.code, body = response.body)
    }
}
