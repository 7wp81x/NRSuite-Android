package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.wpa.WpaCrackerBenchmarkRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun MainViewModel.runCrackerBenchmarkImpl(
    durationSeconds: Int,
    workerCount: Int,
) {
    if (_crackerRunning.value || _crackerBenchmarkRunning.value) return
    if (!crackerNativeAvailable) {
        _crackerBenchmarkError.value = "Native engine is unavailable on this device."
        _crackerBenchmarkResult.value = null
        return
    }

    _crackerBenchmarkRunning.value = true
    _crackerBenchmarkError.value = null
    _crackerBenchmarkResult.value = null
    crackerBenchmarkJob = scope.launch(Dispatchers.Default) {
        try {
            val result = WpaCrackerBenchmarkRunner.run(
                durationSeconds = durationSeconds,
                workerCount = workerCount,
            )
            if (result == null) {
                _crackerBenchmarkError.value = "Native engine is unavailable on this device."
            } else {
                _crackerBenchmarkResult.value = result
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            _crackerBenchmarkError.value = "Benchmark cancelled."
            throw cancelled
        } catch (error: Throwable) {
            _crackerBenchmarkError.value =
                error.message ?: error.javaClass.simpleName
        } finally {
            _crackerBenchmarkRunning.value = false
            crackerBenchmarkJob = null
        }
    }
}

internal fun MainViewModel.cancelCrackerBenchmarkImpl() {
    crackerBenchmarkJob?.cancel()
    crackerBenchmarkJob = null
    _crackerBenchmarkRunning.value = false
    _crackerBenchmarkError.value = "Benchmark cancelled."
}
