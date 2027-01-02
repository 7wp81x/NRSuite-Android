package com.swp81x.nrsuite.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCaptureOperationPolicyTest {
    @Test
    fun `polling backoff is monotonic and capped`() {
        val policy = RemotePollingPolicy(
            initialDelayMs = 1_000L,
            maxDelayMs = 5_000L,
            multiplier = 1.6,
        )
        val delays = (0..10).map(policy::delayForAttempt)
        assertEquals(1_000L, delays.first())
        assertTrue(delays.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(delays.all { it in 1_000L..5_000L })
        assertEquals(5_000L, delays.last())
    }

    @Test
    fun `polling deadline and attempt bounds are enforced`() {
        val policy = RemotePollingPolicy(
            initialDelayMs = 1_000L,
            maxDelayMs = 4_000L,
            captureGraceMs = 10_000L,
            maxAttempts = 3,
        )
        assertEquals(45_000L, policy.deadlineAtMs(startedAtMs = 1_000L, captureTimeoutMs = 34_000))
        assertTrue(policy.canAttempt(10_000L, 1_000L, 34_000, 0))
        assertTrue(policy.canAttempt(44_999L, 1_000L, 34_000, 2))
        assertFalse(policy.canAttempt(45_000L, 1_000L, 34_000, 0))
        assertFalse(policy.canAttempt(10_000L, 1_000L, 34_000, 3))
    }

    @Test
    fun `operation state machine follows expected management ap lifecycle`() {
        val started = RemoteCaptureOperationState().requested(
            kind = RemoteCaptureKind.HANDSHAKE,
            ssid = "Lab AP",
            bssid = "AA:BB:CC:DD:EE:FF",
            channel = 6,
            timeoutMs = 30_000,
            nowMs = 1_000L,
        )
        assertEquals(RemoteCaptureOperationPhase.CAPTURE_REQUESTED, started.phase)
        assertTrue(started.isInProgress)

        val accepted = started.accepted(sessionId = 42L, nowMs = 1_100L)
        assertEquals(RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED, accepted.phase)
        assertTrue(accepted.isExpectedOffline)

        val running = accepted.pollAttemptStarting(attempt = 0, nowMs = 2_000L)
        assertEquals(RemoteCaptureOperationPhase.CAPTURE_RUNNING, running.phase)

        val waiting = running.transportLost(nowMs = 3_000L)
        assertEquals(RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP, waiting.phase)
        assertTrue(waiting.isWaitingForReconnect)
        assertEquals(RemoteCaptureFailureKind.NONE, waiting.failure)

        val reconnected = waiting.reconnected(nowMs = 12_000L)
        assertEquals(RemoteCaptureOperationPhase.RECONNECTED, reconnected.phase)

        val synced = reconnected.synced(nowMs = 12_500L, message = "Saved")
        assertEquals(RemoteCaptureOperationPhase.CAPTURE_RESULT_SYNCED, synced.phase)
        assertFalse(synced.isInProgress)
        assertTrue(synced.allowsNewOperation)
        assertEquals("Saved", synced.message)
    }

    @Test
    fun `transport loss never becomes a generic api error state`() {
        val waiting = RemoteCaptureOperationState(
            phase = RemoteCaptureOperationPhase.CAPTURE_RUNNING,
        ).transportLost(nowMs = 10L)
        assertEquals(RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP, waiting.phase)
        assertEquals(RemoteCaptureFailureKind.NONE, waiting.failure)
        assertEquals("Waiting for the management AP to return…", waiting.message)
    }

    @Test
    fun `scan policy enforces timeout and consecutive miss limit`() {
        val policy = RemoteScanPolicy(
            pollIntervalMs = 1_000L,
            maxConsecutiveMisses = 3,
            totalTimeoutMs = 20_000L,
        )
        assertFalse(policy.isTimedOut(1_000L, 20_999L))
        assertTrue(policy.isTimedOut(1_000L, 21_000L))
        assertFalse(policy.shouldAbortAfterMisses(2))
        assertTrue(policy.shouldAbortAfterMisses(3))
    }

    @Test
    fun `action gate consolidates readiness and target reasons`() {
        val blocked = resolveRemoteCaptureActionGate(
            readiness = RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED,
            operation = RemoteCaptureOperationState(),
            scanning = false,
            scanBusy = false,
            captureBusy = false,
            downloading = false,
            hasTarget = true,
        )
        assertFalse(blocked.canScan)
        assertFalse(blocked.canStart)
        assertNotNull(blocked.disabledReason)
        assertTrue(blocked.disabledReason!!.contains("management AP"))

        val noTarget = resolveRemoteCaptureActionGate(
            readiness = RemoteReadiness.READY,
            operation = RemoteCaptureOperationState(),
            scanning = false,
            scanBusy = false,
            captureBusy = false,
            downloading = false,
            hasTarget = false,
        )
        assertTrue(noTarget.canScan)
        assertFalse(noTarget.canStart)
        assertEquals("Select a target access point before starting.", noTarget.disabledReason)

        val capturing = resolveRemoteCaptureActionGate(
            readiness = RemoteReadiness.READY,
            operation = RemoteCaptureOperationState(
                phase = RemoteCaptureOperationPhase.CAPTURE_RUNNING,
            ),
            scanning = false,
            scanBusy = false,
            captureBusy = true,
            downloading = false,
            hasTarget = true,
        )
        assertFalse(capturing.canScan)
        assertFalse(capturing.canStart)
        assertEquals("A remote capture is already in progress.", capturing.disabledReason)
    }

    @Test
    fun `action gate allows scan and start when ready with target`() {
        val allowed = resolveRemoteCaptureActionGate(
            readiness = RemoteReadiness.READY,
            operation = RemoteCaptureOperationState(),
            scanning = false,
            scanBusy = false,
            captureBusy = false,
            downloading = false,
            hasTarget = true,
        )
        assertTrue(allowed.canScan)
        assertTrue(allowed.canStart)
        assertNull(allowed.disabledReason)
    }

    @Test
    fun `remote pmkid capture requires firmware capability advertisement`() {
        assertTrue(isRemoteCaptureFeatureSupported(RemoteCaptureKind.HANDSHAKE, emptySet()))
        assertFalse(isRemoteCaptureFeatureSupported(RemoteCaptureKind.PMKID, emptySet()))
        assertTrue(
            isRemoteCaptureFeatureSupported(
                RemoteCaptureKind.PMKID,
                setOf("remote_pmkid"),
            ),
        )

        val unsupported = resolveRemoteCaptureActionGate(
            readiness = RemoteReadiness.READY,
            operation = RemoteCaptureOperationState(),
            scanning = false,
            scanBusy = false,
            captureBusy = false,
            downloading = false,
            hasTarget = true,
            requiredFeatureSupported = false,
            missingFeatureMessage = "Firmware does not advertise remote PMKID capture.",
        )
        assertFalse(unsupported.canScan)
        assertFalse(unsupported.canStart)
        assertEquals(
            "Firmware does not advertise remote PMKID capture.",
            unsupported.disabledReason,
        )
    }

    @Test
    fun `remote target presentation includes optional vendor and wps`() {
        val selection = RemoteWifiNetwork(
            ssid = "Lab AP",
            bssid = "aa:bb:cc:dd:ee:ff",
            channel = 36,
            rssi = -58,
            security = "WPA2",
            vendor = "ExampleCorp",
            wps = true,
        ).toTargetSelection()
        assertEquals("AA:BB:CC:DD:EE:FF", selection.bssid)
        assertTrue(selection.hasTarget)
        assertEquals("Lab AP · AA:BB:CC:DD:EE:FF", selection.summaryLine)
        val meta = formatRemoteTargetMeta(selection)
        assertTrue(meta.contains("ch 36"))
        assertTrue(meta.contains("WPA2"))
        assertTrue(meta.contains("-58 dBm"))
        assertTrue(meta.contains("WPS"))
        assertTrue(meta.contains("ExampleCorp"))
    }
}
