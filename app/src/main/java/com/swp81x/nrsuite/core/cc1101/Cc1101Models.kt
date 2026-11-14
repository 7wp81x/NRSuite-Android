package com.swp81x.nrsuite.core.cc1101

const val CC1101_FRAME_LIMIT = 96
const val CC1101_BINS = 128
const val CC1101_DEFAULT_START_MHZ = 425.0f
const val CC1101_DEFAULT_END_MHZ = 450.0f

data class Cc1101Pins(
    val sck: Int? = null,
    val miso: Int? = null,
    val mosi: Int? = null,
    val csn: Int? = null,
    val gdo0: Int? = null,
    val gdo2: Int? = null,
) {
    val configured: Boolean
        get() = listOf(sck, miso, mosi, csn, gdo0).all { it != null }
}

data class Cc1101SpectrumFrame(
    val sequence: Long,
    val uptimeMs: Long,
    val startMhz: Float,
    val endMhz: Float,
    val activeBins: Int,
    val peakBin: Int,
    val peakFreqMhz: Float,
    val peakRssiDbm: Int,
    val levels: List<Int>,
    val rssiDbm: List<Int>,
    val receivedAtMs: Long,
)

data class Cc1101UiState(
    val supported: Boolean = false,
    val connected: Boolean = false,
    val initialized: Boolean = false,
    val streaming: Boolean = false,
    val starting: Boolean = false,
    val stopping: Boolean = false,
    val version: Int? = null,
    val startMhz: Float = CC1101_DEFAULT_START_MHZ,
    val endMhz: Float = CC1101_DEFAULT_END_MHZ,
    val bins: Int = CC1101_BINS,
    val settleMs: Int = 2,
    val frameMs: Int = 250,
    val activeBins: Int = 0,
    val peakBin: Int = 0,
    val peakFreqMhz: Float = 0f,
    val peakRssiDbm: Int = -128,
    val frames: List<Cc1101SpectrumFrame> = emptyList(),
    val latestFrame: Cc1101SpectrumFrame? = null,
    val pins: Cc1101Pins = Cc1101Pins(),
    val freeHeap: Long? = null,
    val largestBlock: Long? = null,
    val diagnosticsText: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastUpdatedAtMs: Long = 0L,
) {
    val running: Boolean get() = streaming || starting
}

fun parseCc1101Pins(json: org.json.JSONObject?): Cc1101Pins? {
    if (json == null) return null
    val pins = Cc1101Pins(
        sck = json.optInt("sck", -1).takeIf { it >= 0 },
        miso = json.optInt("miso", -1).takeIf { it >= 0 },
        mosi = json.optInt("mosi", -1).takeIf { it >= 0 },
        csn = json.optInt("csn", -1).takeIf { it >= 0 },
        gdo0 = json.optInt("gdo0", -1).takeIf { it >= 0 },
        gdo2 = json.optInt("gdo2", -1).takeIf { it >= 0 },
    )
    return pins.takeIf { it.configured }
}

fun parseCc1101SpectrumFrame(
    event: org.json.JSONObject,
    receivedAtMs: Long = System.currentTimeMillis(),
): Cc1101SpectrumFrame {
    val levelArray = event.optJSONArray("levels")
    val rssiArray = event.optJSONArray("rssi_dbm")
    val levels = buildList {
        for (index in 0 until CC1101_BINS) {
            add((levelArray?.optInt(index, 0) ?: 0).coerceIn(0, 100))
        }
    }
    val rssi = buildList {
        for (index in 0 until CC1101_BINS) {
            add((rssiArray?.optInt(index, -128) ?: -128).coerceIn(-128, 0))
        }
    }
    return Cc1101SpectrumFrame(
        sequence = event.optLong("seq", 0L),
        uptimeMs = event.optLong("uptime_ms", 0L),
        startMhz = event.optDouble("start_mhz", CC1101_DEFAULT_START_MHZ.toDouble()).toFloat(),
        endMhz = event.optDouble("end_mhz", CC1101_DEFAULT_END_MHZ.toDouble()).toFloat(),
        activeBins = event.optInt("active_bins", levels.count { it > 8 }),
        peakBin = event.optInt("peak_bin", 0),
        peakFreqMhz = event.optDouble("peak_freq_mhz", 0.0).toFloat(),
        peakRssiDbm = event.optInt("peak_rssi_dbm", -128),
        levels = levels,
        rssiDbm = rssi,
        receivedAtMs = receivedAtMs,
    )
}

fun appendBoundedCc1101Frame(
    existing: List<Cc1101SpectrumFrame>,
    frame: Cc1101SpectrumFrame,
    limit: Int = CC1101_FRAME_LIMIT,
): List<Cc1101SpectrumFrame> = (existing + frame).takeLast(limit)
