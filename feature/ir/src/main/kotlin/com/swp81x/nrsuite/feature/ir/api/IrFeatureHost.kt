package com.swp81x.nrsuite.feature.ir.api

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.swp81x.nrsuite.core.session.NrSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** Result of a paired Remote Mode API request initiated by the IR feature. */
data class IrRemoteHttpResult(
    val code: Int,
    val body: String,
)

/**
 * Narrow platform/services boundary implemented by the app composition root.
 *
 * This keeps :feature:ir independent of MainViewModel, SAF pickers, network API
 * credentials, notifications, and foreground services while preserving the
 * existing IR behavior.
 */
interface IrFeatureHost {
    val appContext: Context
    val scope: CoroutineScope
    val preferences: SharedPreferences
    val rootDirectory: StateFlow<Uri?>
    val storageAccessIssue: StateFlow<String?>

    fun ensureStorageAccess(message: String): Boolean
    fun requireRootDirectory()
    fun showToast(message: String)
    fun queryDocumentDisplayName(uri: Uri): String?
    fun queryDocumentSize(uri: Uri): Long

    fun currentSession(): NrSession?
    fun isNetworkApiReady(): Boolean
    fun networkApiFeatures(): Set<String>
    fun hasRemotePortalConnection(): Boolean
    fun requestNetworkApiCheck()

    suspend fun remoteGetJson(path: String, timeoutMs: Int): IrRemoteHttpResult?
    suspend fun remotePostJson(
        path: String,
        body: JSONObject,
        timeoutMs: Int,
    ): IrRemoteHttpResult?

    fun startDatabaseForegroundService(text: String)
    fun stopDatabaseForegroundService()
    fun notifyDatabaseProgress(
        title: String,
        text: String,
        progressPercent: Int?,
        indeterminate: Boolean,
    )
    fun notifyDatabaseResult(title: String, text: String)
    fun notifySearchProgress(title: String, text: String, progressPercent: Int?)
    fun notifySearchResult(title: String, text: String)
}
