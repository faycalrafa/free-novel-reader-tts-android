package com.novelarrow.reader.util

/** Whether the first letter with a direction of its own reads from right to left. */
fun isRtl(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val c = text.codePointAt(i)
        when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
        }
        i += Character.charCount(c)
    }
    return false
}

/** Whether more than half of the letters are Arabic. */
fun mostlyArabic(text: String): Boolean {
    var letters = 0
    var arabic = 0
    var i = 0
    while (i < text.length) {
        val c = text.codePointAt(i)
        if (Character.isLetter(c)) {
            letters++
            if (Character.UnicodeScript.of(c) == Character.UnicodeScript.ARABIC) arabic++
        }
        i += Character.charCount(c)
    }
    return arabic * 2 > letters
}
