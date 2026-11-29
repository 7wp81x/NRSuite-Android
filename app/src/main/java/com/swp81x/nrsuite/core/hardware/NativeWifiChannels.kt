package com.swp81x.nrsuite.core.hardware

object NativeWifiChannels {
    fun available(table:String,band:String):List<Int> = table.lineSequence().mapNotNull { line ->
        val match=Regex("""\*\s+(\d+)\s+MHz\s+\[(\d+)](.*)""").find(line) ?: return@mapNotNull null
        if(match.groupValues[3].contains("disabled",ignoreCase=true)) return@mapNotNull null
        val frequency=match.groupValues[1].toInt();val channel=match.groupValues[2].toInt()
        val included=when(band) { "2g","2.4" -> frequency in 2400..2500;"5g","5" -> frequency in 4900..5900;else -> frequency in 2400..2500 || frequency in 4900..5900 }
        channel.takeIf { included && it in 1..196 }
    }.distinct().toList()
}
