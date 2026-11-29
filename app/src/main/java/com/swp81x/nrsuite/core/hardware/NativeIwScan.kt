package com.swp81x.nrsuite.core.hardware

/** Parse bounded iw scan output without retaining identifiers beyond the session. */
object NativeIwScan {
    fun parse(output:String):List<NativeWifiRow> {
        val blocks=Regex("(?m)^BSS ([0-9a-fA-F:]{17})[^\\n]*").findAll(output).toList()
        return blocks.indices.mapNotNull { i ->
            val text=output.substring(blocks[i].range.last+1,blocks.getOrNull(i+1)?.range?.first ?: output.length)
            fun value(key:String)=Regex("(?m)^\\s*"+Regex.escape(key)+": ?(.*)$").find(text)?.groupValues?.get(1)?.trimEnd()
            val frequency=value("freq")?.toIntOrNull() ?: return@mapNotNull null
            val signal=value("signal")?.substringBefore(' ')?.toDoubleOrNull()?.toInt() ?: return@mapNotNull null
            fun authentication(section:String):String? {
                val lines=text.lines()
                val start=lines.indexOfFirst { it.trimStart().startsWith("$section:") }
                if(start<0) return null
                val indentation=lines[start].takeWhile { it.isWhitespace() }.length
                for(line in lines.drop(start+1)) {
                    if(line.isNotBlank() && line.takeWhile { it.isWhitespace() }.length<=indentation) break
                    val trimmed=line.trim().removePrefix("* ")
                    if(trimmed.startsWith("Authentication suites:")) return trimmed.substringAfter(':').trim()
                }
                return null
            }
            val security=NativeWifiSecurity.iwLabel(authentication("RSN"),authentication("WPA"),
                value("RSN")!=null,value("WPA")!=null,value("capability")?.contains("Privacy")==true)
            val flags=buildString {
                if(value("RSN")!=null) append("[RSN]")
                if(value("WPA")!=null) append("[WPA]")
                if(value("WPS")!=null) append("[WPS]")
                append("[$security]")
            }
            NativeWifiRow(blocks[i].groupValues[1],value("SSID") ?: "",frequency,signal,0.0,flags)
        }.distinctBy { it.bssid.lowercase() }
    }
}
