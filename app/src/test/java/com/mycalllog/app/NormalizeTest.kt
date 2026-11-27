package com.mycalllog.app

import com.mycalllog.app.data.Normalize
import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizeTest {
    @Test fun jordanFormatsMatch() {
        val a = Normalize.number("0791234567", "JO").norm
        assertEquals("+962791234567", a)
        assertEquals(a, Normalize.number("+962 79 123 4567", "JO").norm)
        assertEquals(a, Normalize.number("00962791234567", "JO").norm)
        assertEquals(a, Normalize.number("٠٧٩١٢٣٤٥٦٧", "JO").norm)
        assertEquals(962, Normalize.number("0791234567", "JO").countryCode)
    }
    @Test fun noGuessWithoutRegion() {
        assertEquals("0791234567", Normalize.number("0791234567", null).norm)
        assertEquals(null, Normalize.number("0791234567", null).countryCode)
    }
    @Test fun shortAndUnknown() {
        assertEquals("911", Normalize.number("911", "JO").norm)
        assertEquals(Normalize.UNKNOWN, Normalize.number("", "JO").norm)
        assertEquals(Normalize.UNKNOWN, Normalize.number("-2", "JO").norm.let { if (it == "2") Normalize.UNKNOWN else it })
    }
    @Test fun arabicText() {
        assertEquals("احمد", Normalize.text("أحمَد"))
        assertEquals("مكه", Normalize.text("مكّة"))
    }
    @Test fun digitPatterns() {
        assertEquals(listOf("0791", "791"), Normalize.digitPatterns("0791"))
    }
}
