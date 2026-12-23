package io.github.janhurn9400.liquidy.ui.notifications

/**
 * The clock's numeral systems (the globe in Font & Colour, iOS 27). Ids are Unicode's numbering-system names; "latn"
 * leaves the time as the region writes it. The other digits come from Android's own fallback fonts.
 */
object Numerals {
    class System(val id: String, val label: String, /** code point of this system's zero */ val zero: Int)

    const val DEFAULT = "latn"
    val all = listOf(
        System(DEFAULT, "Default", '0'.code), System("arab", "Arabic Indic", 0x0660), System("arabext", "Urdu", 0x06F0),
        System("beng", "Bangla", 0x09E6), System("deva", "Devanagari", 0x0966), System("gujr", "Gujarati", 0x0AE6),
        System("guru", "Gurmukhi", 0x0A66), System("knda", "Kannada", 0x0CE6), System("khmr", "Khmer", 0x17E0),
        System("mlym", "Malayalam", 0x0D66), System("mymr", "Myanmar", 0x1040), System("orya", "Odia", 0x0B66),
        System("tamldec", "Tamil", 0x0BE6), System("telu", "Telugu", 0x0C66), System("thai", "Thai", 0x0E50),
    )

    fun of(id: String) = all.firstOrNull { it.id == id } ?: all[0]

    /** [text] with every decimal digit (of any script) rewritten in [id]'s digits. */
    fun convert(text: String, id: String): String {
        val s = of(id)
        if (s.id == DEFAULT) return text
        return String(CharArray(text.length) { i ->
            val d = Character.digit(text[i], 10)
            if (d < 0) text[i] else (s.zero + d).toChar()
        })
    }

    /** Rails is drawn from our own Latin digit skeleton, so other digits take the Sans face there. */
    fun faceFor(face: Int, id: String) = if (face == ClockFaces.RAILS && of(id).id != DEFAULT) ClockFaces.SANS else face
}
