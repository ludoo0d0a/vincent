package fr.geoking.vincent.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EanCodesTest {

    @Test
    fun validEan13_lestageFixture() {
        // Château Lestage back-label barcode (GK-60 / fixtures).
        assertTrue(EanCodes.isValidEan13("3192371136871"))
        assertEquals("3192371136871", EanCodes.normalize("3192371136871"))
        assertEquals("3192371136871", EanCodes.normalize("3 192371 136871"))
    }

    @Test
    fun rejectsBadChecksum() {
        assertFalse(EanCodes.isValidEan13("3192371136870"))
        assertNull(EanCodes.normalize("3192371136870"))
        assertNull(EanCodes.normalize("123"))
        assertNull(EanCodes.normalize(null))
        assertNull(EanCodes.normalize(""))
    }

    @Test
    fun upcA_padsToEan13() {
        // UPC-A 036000291452 → EAN-13 0036000291452
        assertEquals("0036000291452", EanCodes.normalize("036000291452"))
        assertTrue(EanCodes.isValid("036000291452"))
    }

    @Test
    fun validEan8() {
        assertTrue(EanCodes.isValidEan8("96385074"))
        assertEquals("96385074", EanCodes.normalize("96385074"))
    }
}
