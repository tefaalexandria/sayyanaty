package com.sayyanaty.app

import com.sayyanaty.app.notify.OdoSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** تذكير العداد: الافتراضي جمعة 12 الظهر، والميعاد الجاي بيفضل جمعة 12 مهما كانت المدة. */
class OdoScheduleTest {

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        Calendar.getInstance().apply {
            set(y, m, d, h, min, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }

    @Test
    fun defaultsAreFridayNoon() {
        assertEquals(Calendar.FRIDAY, OdoSchedule.DEFAULT_WEEKDAY)
        assertEquals(12, OdoSchedule.DEFAULT_HOUR)
        assertEquals(7, OdoSchedule.DEFAULT_DAYS)
    }

    @Test
    fun nextFromWednesdayIsFridayNoon() {
        val from = at(2026, Calendar.DECEMBER, 9, 15, 30)
        val r = cal(OdoSchedule.firstAtOrAfter(Calendar.FRIDAY, 12, from))
        assertEquals(Calendar.FRIDAY, r.get(Calendar.DAY_OF_WEEK))
        assertEquals(12, r.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, r.get(Calendar.MINUTE))
        assertEquals(11, r.get(Calendar.DAY_OF_MONTH))
        assertTrue(r.timeInMillis > from)
    }

    @Test
    fun fridayBeforeNoonFiresSameDay() {
        val from = at(2026, Calendar.DECEMBER, 11, 9, 0)
        val r = cal(OdoSchedule.firstAtOrAfter(Calendar.FRIDAY, 12, from))
        assertEquals(11, r.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, r.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun fridayAfterNoonGoesToNextWeek() {
        val from = at(2026, Calendar.DECEMBER, 11, 12, 1)
        val r = cal(OdoSchedule.firstAtOrAfter(Calendar.FRIDAY, 12, from))
        assertEquals(18, r.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.FRIDAY, r.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun nextAfterKeepsFridayNoonForEveryPeriod() {
        val prev = OdoSchedule.firstAtOrAfter(Calendar.FRIDAY, 12, at(2026, Calendar.DECEMBER, 9, 8, 0))
        for (days in listOf(7, 14, 30)) {
            val r = cal(OdoSchedule.nextAfter(Calendar.FRIDAY, 12, days, prev))
            assertEquals("يوم غلط للمدة $days", Calendar.FRIDAY, r.get(Calendar.DAY_OF_WEEK))
            assertEquals("ساعة غلط للمدة $days", 12, r.get(Calendar.HOUR_OF_DAY))
            assertTrue("الميعاد لازم يبعد قد المدة على الأقل", r.timeInMillis >= prev + days * 86_400_000L)
        }
        assertEquals(prev + 7 * 86_400_000L, OdoSchedule.nextAfter(Calendar.FRIDAY, 12, 7, prev))
        assertEquals(prev + 14 * 86_400_000L, OdoSchedule.nextAfter(Calendar.FRIDAY, 12, 14, prev))
    }

    @Test
    fun periodChoicesRoundTrip() {
        assertEquals(7, OdoSchedule.intervalDays(OdoSchedule.WEEK))
        assertEquals(14, OdoSchedule.intervalDays(OdoSchedule.TWO_WEEKS))
        assertEquals(30, OdoSchedule.intervalDays(OdoSchedule.MONTH))
        assertEquals(OdoSchedule.WEEK, OdoSchedule.choiceOf(7))
        assertEquals(OdoSchedule.TWO_WEEKS, OdoSchedule.choiceOf(14))
        assertEquals(OdoSchedule.MONTH, OdoSchedule.choiceOf(30))
        assertEquals("الجمعة", OdoSchedule.weekdayName(Calendar.FRIDAY))
        assertEquals(7, OdoSchedule.weekdays.size)
    }
}
