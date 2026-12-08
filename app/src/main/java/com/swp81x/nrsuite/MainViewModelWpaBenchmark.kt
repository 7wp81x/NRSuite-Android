package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.wpa.WpaCrackerBenchmarkRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal fun MainViewModel.runCrackerBenchmarkImpl() {
    if (_crackerRunning.value || _crackerBenchmarkRunning.value) return
    if (!crackerNativeAvailable) {
        _crackerBenchmarkError.value = "Native engine is unavailable on this device."
        _crackerBenchmarkResult.value = null
        return
    }

    _crackerBenchmarkRunning.value = true
    _crackerBenchmarkError.value = null
    _crackerBenchmarkResult.value = null
    scope.launch(Dispatchers.Default) {
        try {
            val result = WpaCrackerBenchmarkRunner.run()
            if (result == null) {
                _crackerBenchmarkError.value = "Native engine is unavailable on this device."
            } else {
                _crackerBenchmarkResult.value = result
            }
        } catch (error: Throwable) {
            _crackerBenchmarkError.value =
                error.message ?: error.javaClass.simpleName
        } finally {
            _crackerBenchmarkRunning.value = false
        }
    }
}
