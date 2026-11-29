package com.swp81x.nrsuite.core.hardware

/** Parse the supported DuckyScript commands completely before sending any HID input. */
object NativeHidScript {
    data class Step(val keys:List<NativeHidKeys.Key> = emptyList(),val delayMs:Int=0)
    fun parse(script:String):List<Step> {
        require(script.length<=4096) { "Native Bluetooth scripts are limited to 4096 characters per run" }
        val steps=mutableListOf<Step>();var previous=emptyList<Step>();var defaultDelay=0;var duration=0
        for((index,raw) in script.lineSequence().withIndex()) {
            val line=raw.trimStart();val cmd=line.substringBefore(' ').uppercase();val value=line.substringAfter(' ',"")
            if(line.isBlank() || cmd=="REM" || line.trimStart().startsWith('#')) continue
            val next=when(cmd) {
                "DEFAULT_DELAY","DEFAULTDELAY" -> { defaultDelay=value.trim().toInt();require(defaultDelay in 0..5000);continue }
                "DELAY" -> listOf(Step(delayMs=value.trim().toInt().also { require(it in 0..5000) }))
                "STRING","STRINGLN" -> value.map { Step(listOf(NativeHidKeys.character(it)),15) }+
                    if(cmd=="STRINGLN") listOf(Step(listOf(NativeHidKeys.key("ENTER")),15)) else emptyList()
                "REPEAT" -> {
                    val count=value.trim().toInt();require(count in 1..100 && previous.isNotEmpty()) { "Invalid REPEAT at line ${index+1}" }
                    List(count) { previous }.flatten()
                }
                else -> listOf(Step(NativeHidKeys.chord(line),15))
            } + if(defaultDelay>0 && cmd!="DELAY") listOf(Step(delayMs=defaultDelay)) else emptyList()
            duration+=next.sumOf { it.delayMs + if(it.keys.isEmpty()) 0 else 10 };require(duration<=7500 && steps.size+next.size<=4096) { "Split native Bluetooth scripts into runs of at most 7.5 seconds" }
            steps+=next;if(cmd!="REPEAT") previous=next
        }
        return steps
    }
}
