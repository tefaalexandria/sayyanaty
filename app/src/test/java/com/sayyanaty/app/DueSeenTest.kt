package com.sayyanaty.app

import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.DueSeen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** الإشعار مايتكررش كل يوم: أول مرة بس، وبعدها تذكير في الحالات المتفق عليها. */
class DueSeenTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    @Test
    fun firstTimeAlwaysNotifies() {
        assertTrue(DueSeen.shouldNotify(null, Due.NEAR, now, 136_300))
    }

    @Test
    fun sameStateNextMorningIsSilent() {
        val prev = DueSeen.Item(Due.NEAR, now, 136_300)
        assertFalse(DueSeen.shouldNotify(prev, Due.NEAR, now + day, 136_300))
        assertFalse(DueSeen.shouldNotify(prev, Due.NEAR, now + 6 * day, 136_500))
    }

    @Test
    fun afterAWeekItReminds() {
        val prev = DueSeen.Item(Due.NEAR, now, 136_300)
        assertTrue(DueSeen.shouldNotify(prev, Due.NEAR, now + 7 * day, 136_300))
    }

    @Test
    fun stateGettingWorseNotifiesAtOnce() {
        val prev = DueSeen.Item(Due.NEAR, now, 136_300)
        assertTrue(DueSeen.shouldNotify(prev, Due.PASSED, now + day, 136_300))
    }

    @Test
    fun aThousandKilometresNotifiesAtOnce() {
        val prev = DueSeen.Item(Due.NEAR, now, 136_300)
        assertTrue(DueSeen.shouldNotify(prev, Due.NEAR, now + day, 137_300))
        assertFalse(DueSeen.shouldNotify(prev, Due.NEAR, now + day, 136_900))
    }

    @Test
    fun roundTripThroughMeta() {
        val map = linkedMapOf(
            "BRAKE_PADS_FRONT" to DueSeen.Item(Due.NEAR, now, 136_300),
            "CUSTOM:11" to DueSeen.Item(Due.PASSED, now + 5, 136_400)
        )
        val back = DueSeen.parse(DueSeen.format(map))
        assertEquals(map, back)
        assertEquals(emptyMap<String, DueSeen.Item>(), DueSeen.parse(null))
        assertEquals(emptyMap<String, DueSeen.Item>(), DueSeen.parse("خربان"))
    }
}
