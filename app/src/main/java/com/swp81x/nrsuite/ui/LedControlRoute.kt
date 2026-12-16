package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.swp81x.nrsuite.MainViewModel

@Composable
internal fun LedControlRoute(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val status by viewModel.ledStatus.collectAsState()
    val busy by viewModel.ledBusy.collectAsState()
    val message by viewModel.ledMessage.collectAsState()
    val messageError by viewModel.ledMessageError.collectAsState()

    LedControlScreen(
        status = status,
        busy = busy,
        message = message,
        messageError = messageError,
        onRefresh = viewModel::refreshLedStatus,
        onSetConfig = viewModel::setLedConfig,
        onStartEffect = viewModel::startLedEffect,
        onStopEffect = viewModel::stopLedEffect,
        onClearMessage = viewModel::clearLedMessage,
        modifier = modifier,
    )
}
