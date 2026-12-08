package com.sayyanaty.app

import com.sayyanaty.app.update.Update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** مقارنة النسخ: لازم تعرف إن 1.10 أحدث من 1.9، ومتقولش «فيه تحديث» وإحنا على آخر نسخة. */
class UpdateTest {

    @Test
    fun sameVersionIsNotNewer() {
        assertFalse(Update.isNewer("1.3.0", "v1.3.0"))
    }

    @Test
    fun biggerNumberIsNewer() {
        assertTrue(Update.isNewer("1.3.0", "v1.3.1"))
        assertTrue(Update.isNewer("1.3.0", "v1.4.0"))
        assertTrue(Update.isNewer("1.3.0", "v2.0.0"))
    }

    @Test
    fun numbersCompareAsNumbers() {
        assertTrue(Update.isNewer("1.9.0", "v1.10.0"))
        assertFalse(Update.isNewer("1.10.0", "v1.9.0"))
    }

    @Test
    fun olderVersionIsNotAnUpdate() {
        assertFalse(Update.isNewer("1.3.0", "v1.2.0"))
    }

    @Test
    fun extraLastNumberCounts() {
        assertTrue(Update.isNewer("1.3", "v1.3.1"))
        assertTrue(Update.isNewer("1.3.0", "v1.3.0.1"))
    }

    @Test
    fun stripsVAndSpaces() {
        assertEquals("1.4.0", Update.newerThanCurrent("1.3.0", " v1.4.0 "))
        assertNull(Update.newerThanCurrent("1.3.0", "v1.3.0"))
        assertNull(Update.newerThanCurrent("1.3.0", null))
        assertNull(Update.newerThanCurrent("1.3.0", ""))
    }
}
