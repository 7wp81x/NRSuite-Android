package com.swp81x.nrsuite.core.lanscan

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Bounded JSON persistence for recent LAN scans. */
class LanScanHistoryStore(
    private val file: File,
    private val maxEntries: Int = 20,
) {
    fun load(): List<LanScanResult> = runCatching {
        if (!file.isFile) return emptyList()
        val root = JSONArray(file.readText())
        buildList {
            for (index in 0 until root.length()) {
                root.optJSONObject(index)?.let { json ->
                    parseResult(json)?.let(::add)
                }
            }
        }.take(maxEntries)
    }.getOrDefault(emptyList())

    fun clear() {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText("[]")
        }
    }

    fun save(result: LanScanResult): List<LanScanResult> {
        val updated = (listOf(result) + load().filterNot { it.id == result.id })
            .take(maxEntries)
        runCatching {
            file.parentFile?.mkdirs()
            val payload = JSONArray()
            updated.forEach { payload.put(resultToJson(it)) }
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(payload.toString(2))
            if (!temp.renameTo(file)) {
                file.writeText(payload.toString(2))
                temp.delete()
            }
        }
        return updated
    }

    private fun resultToJson(result: LanScanResult): JSONObject = JSONObject().apply {
        put("id", result.id)
        put("subnet_cidr", result.subnetCidr)
        put("phone_ip", result.phoneIp)
        put("gateway_ip", result.gatewayIp)
        put("started_at_ms", result.startedAtMs)
        put("finished_at_ms", result.finishedAtMs)
        put("total_hosts", result.totalHosts)
        put("total_probes", result.totalProbes)
        put("completed_probes", result.completedProbes)
        put("cancelled", result.cancelled)
        put("error", result.error)
        val hosts = JSONArray()
        result.hosts.forEach { host ->
            hosts.put(
                JSONObject().apply {
                    put("ip", host.ip)
                    put("role", host.role.name)
                    put("is_gateway", host.isGateway)
                    put("hostname", host.hostname)
                    put("latency_ms", host.latencyMs ?: JSONObject.NULL)
                    put("open_ports", JSONArray(host.openPorts))
                },
            )
        }
        put("hosts", hosts)
    }

    private fun parseResult(json: JSONObject): LanScanResult? = runCatching {
        val hosts = mutableListOf<LanHostResult>()
        json.optJSONArray("hosts")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val ports = mutableListOf<Int>()
                item.optJSONArray("open_ports")?.let { portArray ->
                    for (portIndex in 0 until portArray.length()) {
                        portArray.optInt(portIndex, 0).takeIf { it in 1..65535 }?.let(ports::add)
                    }
                }
                hosts += LanHostResult(
                    ip = item.optString("ip", ""),
                    role = runCatching {
                        LanHostRole.valueOf(item.optString("role", LanHostRole.UNKNOWN.name))
                    }.getOrDefault(LanHostRole.UNKNOWN),
                    isGateway = item.optBoolean("is_gateway", false),
                    hostname = item.optString("hostname", ""),
                    openPorts = ports,
                    latencyMs = if (item.isNull("latency_ms")) {
                        null
                    } else {
                        item.optLong("latency_ms", 0L)
                    },
                )
            }
        }
        LanScanResult(
            id = json.optString("id", "").ifBlank { return@runCatching null },
            subnetCidr = json.optString("subnet_cidr", ""),
            phoneIp = json.optString("phone_ip", ""),
            gatewayIp = json.optString("gateway_ip", ""),
            startedAtMs = json.optLong("started_at_ms", 0L),
            finishedAtMs = json.optLong("finished_at_ms", 0L),
            totalHosts = json.optInt("total_hosts", 0),
            totalProbes = json.optInt("total_probes", 0),
            completedProbes = json.optInt("completed_probes", 0),
            hosts = hosts,
            cancelled = json.optBoolean("cancelled", false),
            error = json.optString("error", ""),
        )
    }.getOrNull()
}
