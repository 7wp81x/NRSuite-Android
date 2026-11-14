package com.swp81x.nrsuite.core.nrf24

const val NRF24_PACKET_BUFFER_LIMIT = 100
const val NRF24_MONITOR_BUCKET_LIMIT = 240
const val NRF24_EVENT_BUFFER_LIMIT = 80
const val NRF24_LIVE_CHANNEL_LIMIT = 126
const val NRF24_SPECTRUM_FRAME_LIMIT = 96
const val NRF24_PIN_COUNT = 6
const val NRF24_DEFAULT_CHANNEL = 76
const val NRF24_DEFAULT_RATE = "1m"
const val NRF24_DEFAULT_ADDRESS = "E7E7E7E7E7"
const val NRF24_DEFAULT_PAYLOAD_SIZE = 32
const val NRF24_MIN_CHANNEL = 0
const val NRF24_MAX_CHANNEL = 125
const val NRF24_MIN_PAYLOAD_SIZE = 1
const val NRF24_MAX_PAYLOAD_SIZE = 32

val NRF24_RATES = listOf("250k", "1m", "2m")

data class Nrf24Pins(
    val csn: Int? = null,
    val ce: Int? = null,
    val sck: Int? = null,
    val miso: Int? = null,
    val mosi: Int? = null,
) {
    val configured: Boolean
        get() = listOf(csn, ce, sck, miso, mosi).all { it != null }
}

data class Nrf24Packet(
    val counter: Long,
    val channel: Int,
    val pipe: Int,
    val length: Int,
    val dataHex: String,
    val rpd: Boolean,
    val receivedAtMs: Long,
    val firmwareTimestampMs: Long? = null,
)

data class Nrf24ScanChannel(
    val channel: Int,
    val rpdHits: Int,
    val carrierHits: Int,
    val score: Int,
)

data class Nrf24ScanResult(
    val channelsScanned: Int,
    val passes: Int,
    val dwellMs: Int,
    val sampleIntervalMs: Int,
    val activeChannels: Int,
    val activeSamples: Long,
    val includeCarrier: Boolean,
    val topChannels: List<Nrf24ScanChannel>,
    val channels: List<Nrf24ScanChannel>,
    val receivedAtMs: Long,
    val firmwareUptimeMs: Long? = null,
)

data class Nrf24MonitorBucket(
    val channel: Int,
    val bucket: Long,
    val bucketMs: Int,
    val elapsedMs: Long,
    val samples: Long,
    val rpdHits: Long,
    val carrierHits: Long,
    val rpdPercent: Double,
    val receivedAtMs: Long,
)

data class Nrf24MonitorComplete(
    val channel: Int,
    val durationMs: Long,
    val sampleIntervalMs: Int,
    val rxWindowUs: Int,
    val bucketMs: Int,
    val samples: Long,
    val rpdHits: Long,
    val carrierHits: Long,
    val firmwareUptimeMs: Long? = null,
)

data class Nrf24LiveChannel(
    val channel: Int,
    val rpd: Boolean,
    val carrier: Boolean,
    val pass: Int = 0,
)

data class Nrf24SpectrumFrame(
    val sequence: Long,
    val uptimeMs: Long,
    val activeChannels: Int,
    val peakChannel: Int,
    val levels: List<Int>,
    val receivedAtMs: Long,
)

data class Nrf24UiState(
    val supported: Boolean = false,
    val connected: Boolean = false,
    val initialized: Boolean = false,
    val beginOk: Boolean = false,
    val listening: Boolean = false,
    val scanning: Boolean = false,
    val continuousScanning: Boolean = false,
    val monitoring: Boolean = false,
    val starting: Boolean = false,
    val stopping: Boolean = false,
    val channel: Int = NRF24_DEFAULT_CHANNEL,
    val rate: String = NRF24_DEFAULT_RATE,
    val address: String = NRF24_DEFAULT_ADDRESS,
    val payloadSize: Int = NRF24_DEFAULT_PAYLOAD_SIZE,
    val dynamicPayload: Boolean = false,
    val packetCount: Long = 0L,
    val packets: List<Nrf24Packet> = emptyList(),
    val scanResult: Nrf24ScanResult? = null,
    val liveScanChannels: List<Nrf24LiveChannel> = emptyList(),
    val lastScanChannel: Int? = null,
    val spectrumFrames: List<Nrf24SpectrumFrame> = emptyList(),
    val latestSpectrumFrame: Nrf24SpectrumFrame? = null,
    val monitorBuckets: List<Nrf24MonitorBucket> = emptyList(),
    val lastMonitor: Nrf24MonitorComplete? = null,
    val pins: Nrf24Pins = Nrf24Pins(),
    val defaultPins: Nrf24Pins = Nrf24Pins(),
    val availableGpios: List<Int> = emptyList(),
    val pinsCustom: Boolean = false,
    val configSaving: Boolean = false,
    val spiHz: Long? = null,
    val freeHeap: Long? = null,
    val largestBlock: Long? = null,
    val heapGuardOk: Boolean? = null,
    val diagnosticsText: String? = null,
    val lastEventType: String? = null,
    val lastEventJson: String? = null,
    val recentEvents: List<String> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastUpdatedAtMs: Long = 0L,
) {
    val running: Boolean get() =
        listening || scanning || continuousScanning || monitoring || starting
    val lastPacket: Nrf24Packet? get() = packets.firstOrNull()
}

fun normalizeNrf24Address(raw: String): String =
    raw.filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }.uppercase()

fun isValidNrf24Address(raw: String): Boolean =
    normalizeNrf24Address(raw).length == 10

fun sanitizeNrf24PayloadSize(value: Int): Int =
    value.coerceIn(NRF24_MIN_PAYLOAD_SIZE, NRF24_MAX_PAYLOAD_SIZE)

fun sanitizeNrf24Channel(value: Int): Int =
    value.coerceIn(NRF24_MIN_CHANNEL, NRF24_MAX_CHANNEL)

fun nrf24FeatureAdvertised(features: Set<String>): Boolean = "nrf24" in features

/**
 * External adapter cards stay visible before a device is connected so users
 * can discover the hardware requirement. Once a firmware is connected, the
 * card is hidden unless that firmware explicitly advertises NRF24 support.
 */
fun shouldShowNrf24Card(isDeviceConnected: Boolean, features: Set<String>): Boolean =
    !isDeviceConnected || nrf24FeatureAdvertised(features)

fun parseNrf24Packet(event: org.json.JSONObject, receivedAtMs: Long = System.currentTimeMillis()): Nrf24Packet {
    val data = event.optString("data")
        .filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
        .uppercase()
        .take(NRF24_MAX_PAYLOAD_SIZE * 2)
    return Nrf24Packet(
        counter = event.optLong("counter", event.optLong("packet_count", 0L)),
        channel = event.optInt("channel", NRF24_DEFAULT_CHANNEL),
        pipe = event.optInt("pipe", 0),
        length = event.optInt("len", data.length / 2).coerceIn(0, NRF24_MAX_PAYLOAD_SIZE),
        dataHex = data,
        rpd = event.optBoolean("rpd", false),
        receivedAtMs = receivedAtMs,
        firmwareTimestampMs = event.optLong(
            "timestamp_ms",
            event.optLong("uptime_ms", 0L),
        ).takeIf { it > 0L },
    )
}

fun parseNrf24MonitorBucket(
    event: org.json.JSONObject,
    receivedAtMs: Long = System.currentTimeMillis(),
): Nrf24MonitorBucket = Nrf24MonitorBucket(
    channel = event.optInt("channel", NRF24_DEFAULT_CHANNEL),
    bucket = event.optLong("bucket", 0L),
    bucketMs = event.optInt("bucket_ms", 0),
    elapsedMs = event.optLong("elapsed_ms", 0L),
    samples = event.optLong("samples", 0L),
    rpdHits = event.optLong("rpd_hits", 0L),
    carrierHits = event.optLong("carrier_hits", 0L),
    rpdPercent = event.optDouble("rpd_percent", 0.0),
    receivedAtMs = receivedAtMs,
)

fun parseNrf24MonitorComplete(event: org.json.JSONObject): Nrf24MonitorComplete =
    Nrf24MonitorComplete(
        channel = event.optInt("channel", NRF24_DEFAULT_CHANNEL),
        durationMs = event.optLong("duration_ms", 0L),
        sampleIntervalMs = event.optInt("sample_interval_ms", 0),
        rxWindowUs = event.optInt("rx_window_us", 0),
        bucketMs = event.optInt("bucket_ms", 0),
        samples = event.optLong("samples", 0L),
        rpdHits = event.optLong("rpd_hits", 0L),
        carrierHits = event.optLong("carrier_hits", 0L),
        firmwareUptimeMs = event.optLong("uptime_ms", 0L).takeIf { it > 0L },
    )

fun parseNrf24ScanChannels(event: org.json.JSONObject): List<Nrf24ScanChannel> {
    val rpd = event.optJSONArray("rpd_hits")
    val carrier = event.optJSONArray("carrier_hits")
    val size = maxOf(rpd?.length() ?: 0, carrier?.length() ?: 0).coerceAtMost(126)
    if (size == 0) return emptyList()
    return (0 until size).map { channel ->
        val rpdHits = (rpd?.optInt(channel, 0) ?: 0).coerceAtLeast(0)
        val carrierHits = (carrier?.optInt(channel, 0) ?: 0).coerceAtLeast(0)
        Nrf24ScanChannel(
            channel = channel,
            rpdHits = rpdHits,
            carrierHits = carrierHits,
            score = rpdHits * 2 + carrierHits,
        )
    }
}

fun parseNrf24TopChannels(event: org.json.JSONObject): List<Nrf24ScanChannel> {
    val array = event.optJSONArray("top_channels") ?: return emptyList()
    return buildList {
        for (index in 0 until array.length().coerceAtMost(16)) {
            val item = array.optJSONObject(index) ?: continue
            add(
                Nrf24ScanChannel(
                    channel = item.optInt("channel", -1),
                    rpdHits = item.optInt("rpd_hits", 0),
                    carrierHits = item.optInt("carrier_hits", 0),
                    score = item.optInt("score", 0),
                ),
            )
        }
    }
}

fun parseNrf24ScanResult(
    event: org.json.JSONObject,
    receivedAtMs: Long = System.currentTimeMillis(),
): Nrf24ScanResult {
    val channels = parseNrf24ScanChannels(event)
    return Nrf24ScanResult(
        channelsScanned = event.optInt("channels_scanned", channels.size),
        passes = event.optInt("passes", 1),
        dwellMs = event.optInt("dwell_ms", 0),
        sampleIntervalMs = event.optInt("sample_interval_ms", 0),
        activeChannels = event.optInt("active_channels", channels.count { it.score > 0 }),
        activeSamples = event.optLong("active_samples", 0L),
        includeCarrier = event.optBoolean("include_carrier", false),
        topChannels = parseNrf24TopChannels(event),
        channels = channels,
        receivedAtMs = receivedAtMs,
        firmwareUptimeMs = event.optLong("uptime_ms", 0L).takeIf { it > 0L },
    )
}

fun parseNrf24Pins(json: org.json.JSONObject?): Nrf24Pins? {
    if (json == null) return null
    val pins = Nrf24Pins(
        csn = json.optInt("csn", -1).takeIf { it >= 0 },
        ce = json.optInt("ce", -1).takeIf { it >= 0 },
        sck = json.optInt("sck", -1).takeIf { it >= 0 },
        miso = json.optInt("miso", -1).takeIf { it >= 0 },
        mosi = json.optInt("mosi", -1).takeIf { it >= 0 },
    )
    return pins.takeIf { it.configured }
}

fun parseNrf24SpectrumFrame(
    event: org.json.JSONObject,
    receivedAtMs: Long = System.currentTimeMillis(),
): Nrf24SpectrumFrame {
    val source = event.optJSONArray("levels")
    val levels = buildList {
        for (channel in 0 until NRF24_LIVE_CHANNEL_LIMIT) {
            val level = source?.optInt(channel, 0) ?: 0
            add(level.coerceIn(0, 100))
        }
    }
    return Nrf24SpectrumFrame(
        sequence = event.optLong("seq", 0L),
        uptimeMs = event.optLong("uptime_ms", 0L),
        activeChannels = event.optInt("active_channels", levels.count { it > 0 }),
        peakChannel = event.optInt("peak_channel", -1),
        levels = levels,
        receivedAtMs = receivedAtMs,
    )
}

fun appendBoundedNrf24SpectrumFrame(
    existing: List<Nrf24SpectrumFrame>,
    frame: Nrf24SpectrumFrame,
    limit: Int = NRF24_SPECTRUM_FRAME_LIMIT,
): List<Nrf24SpectrumFrame> = (existing + frame).takeLast(limit)

fun parseNrf24GpioOptions(event: org.json.JSONObject): List<Int> {
    val array = event.optJSONArray("nrf24_gpios")
        ?: event.optJSONArray("gpio_options")
        ?: return emptyList()
    return buildList {
        for (index in 0 until array.length().coerceAtMost(64)) {
            val gpio = array.optInt(index, -1)
            if (gpio >= 0 && gpio !in this) add(gpio)
        }
    }.sorted()
}

fun prependBoundedNrf24Packet(
    existing: List<Nrf24Packet>,
    packet: Nrf24Packet,
    limit: Int = NRF24_PACKET_BUFFER_LIMIT,
): List<Nrf24Packet> = (listOf(packet) + existing).take(limit)

fun appendBoundedNrf24MonitorBucket(
    existing: List<Nrf24MonitorBucket>,
    bucket: Nrf24MonitorBucket,
    limit: Int = NRF24_MONITOR_BUCKET_LIMIT,
): List<Nrf24MonitorBucket> = (existing + bucket).takeLast(limit)
