package com.swp81x.nrsuite.core.hardware

/** USB HID usage codes, also used by Android's Bluetooth HID profile. US keyboard layout. */
object NativeHidKeys {
    data class Key(val modifier:Int=0,val usage:Int=0)
    private val names=mapOf("ENTER" to 40,"RETURN" to 40,"ESC" to 41,"ESCAPE" to 41,"BACKSPACE" to 42,
        "TAB" to 43,"SPACE" to 44,"CAPSLOCK" to 57,"PRINTSCREEN" to 70,"SCROLLLOCK" to 71,"PAUSE" to 72,
        "INSERT" to 73,"HOME" to 74,"PAGEUP" to 75,"DELETE" to 76,"END" to 77,"PAGEDOWN" to 78,
        "RIGHT" to 79,"RIGHTARROW" to 79,"LEFT" to 80,"LEFTARROW" to 80,"DOWN" to 81,"DOWNARROW" to 81,"UP" to 82,"UPARROW" to 82)
    fun character(c:Char):Key = when(c) {
        in 'a'..'z' -> Key(0,c-'a'+4)
        in 'A'..'Z' -> Key(2,c-'A'+4)
        in '1'..'9' -> Key(0,c-'1'+30)
        '0' -> Key(0,39)
        '\n','\r' -> Key(0,40)
        '\t' -> Key(0,43)
        ' ' -> Key(0,44)
        else -> {
            val plain="-=[]\\;\u0027`,./"
            val shift="_+{}|:\"~<>?"
            val position=plain.indexOf(c)
            val shifted=shift.indexOf(c)
            val codes=intArrayOf(45,46,47,48,49,51,52,53,54,55,56)
            when {
                position>=0 -> Key(0,codes[position])
                shifted>=0 -> Key(2,codes[shifted])
                c in "!@#$%^&*()" -> Key(2,if(c==')') 39 else "!@#$%^&*(".indexOf(c)+30)
                else -> error("Native HID uses a US keyboard layout; unsupported character U+${c.code.toString(16)}")
            }
        }
    }
    fun key(name:String):Key {
        val n=name.uppercase(java.util.Locale.ROOT)
        val modifier=when(n) { "CTRL","CONTROL" -> 1;"SHIFT" -> 2;"ALT" -> 4;"GUI","WINDOWS","COMMAND","META" -> 8;"RCTRL" -> 16;"RSHIFT" -> 32;"RALT","ALTGR" -> 64;"RGUI" -> 128;else -> 0 }
        if(modifier!=0) return Key(modifier)
        names[n]?.let { return Key(0,it) }
        if(n.startsWith("F")) n.drop(1).toIntOrNull()?.takeIf { it in 1..12 }?.let { return Key(0,57+it) }
        if(name.length==1) return character(name[0])
        error("Unknown HID key: $name")
    }
    fun chord(text:String):List<Key> = text.trim().split(Regex("[ +]+" )).map(::key).also { keys ->
        require(keys.count { it.usage!=0 }<=6) { "A HID chord can hold at most six ordinary keys" }
    }
}
