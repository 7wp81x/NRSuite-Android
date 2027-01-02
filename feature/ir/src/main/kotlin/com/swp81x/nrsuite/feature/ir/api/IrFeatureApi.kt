package com.swp81x.nrsuite.feature.ir.api

import android.net.Uri
import com.swp81x.nrsuite.feature.ir.IrCommonButtonsState
import com.swp81x.nrsuite.feature.ir.IrDatabaseMetadata
import com.swp81x.nrsuite.feature.ir.IrDatabaseUiState
import com.swp81x.nrsuite.feature.ir.IrGpioConfigTarget
import com.swp81x.nrsuite.feature.ir.IrGpioStatusSnapshot
import com.swp81x.nrsuite.feature.ir.IrJammerUiState
import com.swp81x.nrsuite.feature.ir.IrLearnedButton
import com.swp81x.nrsuite.feature.ir.IrPhoneCapabilities
import com.swp81x.nrsuite.feature.ir.IrReceivedSignal
import com.swp81x.nrsuite.feature.ir.IrRemote
import com.swp81x.nrsuite.feature.ir.IrRemoteSummary
import com.swp81x.nrsuite.feature.ir.IrScanProgress
import com.swp81x.nrsuite.feature.ir.IrSearchUiState
import com.swp81x.nrsuite.feature.ir.IrSignal
import com.swp81x.nrsuite.feature.ir.IrTransmitBackend
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Public contract for the IR feature.
 *
 * The app composition root creates one implementation and wires platform
 * services through [IrFeatureHost]. Screens and navigation consume only this
 * interface rather than reaching into the app ViewModel.
 */
interface IrFeatureApi {
    val irRemotes: StateFlow<List<IrRemoteSummary>>
    val irSelectedRemote: StateFlow<IrRemote?>
    val irLoadingRemote: StateFlow<Boolean>
    val irImporting: StateFlow<Boolean>
    val irScanProgress: StateFlow<IrScanProgress?>
    val irTransmitting: StateFlow<Boolean>
    val irCapabilities: StateFlow<IrPhoneCapabilities>
    val irStatusMessage: StateFlow<String?>
    val irErrorMessage: StateFlow<String?>
    val irTransmitBackend: StateFlow<IrTransmitBackend>
    val irLoopMode: StateFlow<Boolean>
    val irActiveLoopSignalIds: StateFlow<List<String>>
    val irLoopIntervalMs: StateFlow<Int>
    val irPendingCapture: StateFlow<IrReceivedSignal?>
    val irLearnedButtons: StateFlow<List<IrLearnedButton>>
    val irNextButtonNumber: StateFlow<Int>
    val irJammerState: StateFlow<IrJammerUiState>
    val irSavingReceivedRemote: StateFlow<Boolean>
    val irSavingEsp32Pins: StateFlow<Boolean>
    val irGpioConfigTarget: StateFlow<IrGpioConfigTarget>
    val irRemoteGpioStatus: StateFlow<IrGpioStatusSnapshot?>
    val irFinderCategory: StateFlow<String>
    val irFinderBrand: StateFlow<String>
    val irSearchState: StateFlow<IrSearchUiState>
    val irCommonButtonsState: StateFlow<IrCommonButtonsState>
    val irDatabaseState: StateFlow<IrDatabaseUiState>
    val irDatabaseMetadata: StateFlow<IrDatabaseMetadata?>
    val irDatabasePresent: StateFlow<Boolean>

    fun initialize()
    fun refreshIrDatabasePresence()
    fun refreshIrCapabilities()
    fun importIrFile(uri: Uri)
    fun refreshIrLibrary()
    fun openIrRemote(id: String)
    fun closeIrRemote()
    fun toggleIrFavorite(id: String)
    fun deleteIrRemote(id: String)
    fun sendIrSignal(signal: IrSignal)
    fun toggleIrSignal(signal: IrSignal)
    fun setIrLoopMode(enabled: Boolean)
    fun setIrTransmitBackend(backend: IrTransmitBackend)
    fun setIrLoopIntervalMs(intervalMs: Int)
    fun stopIrTransmission()
    fun clearIrMessages()
    fun prepareIrCommonButtons(category: String, brand: String, minRemotes: Int)
    fun refreshIrCommonButtons(category: String, brand: String, minRemotes: Int)
    fun refreshIrEsp32Status()
    fun setIrEsp32Pins(txGpio: Int, rxGpio: Int)
    fun setIrGpioConfigTarget(target: IrGpioConfigTarget)
    fun startIrEsp32Rx()
    fun stopIrEsp32Rx()
    fun savePendingIrButton(name: String)
    fun discardPendingIrButton()
    fun replayPendingIrButton()
    fun deleteIrLearnedButton(id: String)
    fun renameIrLearnedButton(id: String, name: String)
    fun replayIrLearnedButton(id: String)
    fun clearIrLearnedButtons()
    fun saveIrLearnedRemote(remoteName: String)
    fun removeIrSearchMarkedResult(remoteId: String, buttonName: String)
    fun setIrFinderSelection(category: String, brand: String)
    fun startIrJammer(durationMs: Int)
    fun stopIrJammer()
    fun downloadIrDatabase()
    fun retryIrDatabaseOperation()
    fun cancelIrDatabaseOperation()
    fun importIrZip(uri: Uri)
    fun deleteIrDatabase()
    fun startIrSearch(
        category: String,
        brand: String,
        selectedButtons: List<String>,
        intervalMs: Int,
    )
    fun pauseIrSearch()
    fun resumeIrSearch()
    fun previousIrSearch()
    fun nextIrSearch()
    fun manualSendIrSearch()
    fun toggleIrSearchLoop()
    fun stopIrSearch()
    fun markIrSearchFound()
    fun handleIrRxEvent(event: JSONObject)
    fun handleIrErrorEvent(event: JSONObject)
}
