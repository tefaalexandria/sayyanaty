package com.sayyanaty.app

import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.PlanItem
import com.sayyanaty.app.data.Thresholds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DueTest {

    private val oil = PlanItem(carId = "X", partId = "OIL_ENGINE", intervalKm = 10000, intervalMonths = 6)

    @Test
    fun nextDueIsBasePlusInterval() {
        val st = Due.compute(oil, odometer = 137500, todayIso = "2026-12-08", lastOdometer = 130000, lastDate = "2026-10-01")
        assertEquals(140000, st.dueKm)
        assertEquals(2500, st.remainingKm)
        assertEquals("2027-04-01", st.dueDate)
        assertEquals(Due.MID, st.state)
    }

    @Test
    fun overdueWhenPastDueKm() {
        val st = Due.compute(oil, odometer = 141000, todayIso = "2026-12-08", lastOdometer = 130000, lastDate = "2026-10-01")
        assertEquals(-1000, st.remainingKm)
        assertEquals(Due.PASSED, st.state)
        assertEquals("متأخر 1,000 كم", Due.kmLine(st))
    }

    @Test
    fun soonWithinThreshold() {
        val st = Due.compute(oil, odometer = 139500, todayIso = "2026-12-08", lastOdometer = 130000, lastDate = "2026-10-01")
        assertEquals(Due.NEAR, st.state)
    }

    @Test
    fun noHistoryStartsFromCurrentOdometer() {
        val st = Due.compute(oil, odometer = 136000, todayIso = "2026-12-08", lastOdometer = null, lastDate = null)
        assertEquals(146000, st.dueKm)
        assertEquals(10000, st.remainingKm)
        assertEquals(false, st.hasHistory)
    }

    /**
     * حالة أحمد الحقيقية: تيل بفترة 50,000 كم / 36 شهر، آخر تغيير 9 مارس 2024 عند 100,800،
     * النهاردة 19 ديسمبر 2026 والعداد 136,300 → فاضل 14,500 كم و80 يوم.
     * قبل الإصلاح كانت بتطلع «قرّبت» بسبب نسبة الـ90%، والصح إنها لسه «وسط».
     */
    @Test
    fun longMonthIntervalIsNotNearJustBecauseOfThePercentage() {
        val pads = PlanItem(carId = "X", partId = "BRAKE_PADS_FRONT", intervalKm = 50000, intervalMonths = 36)
        val st = Due.compute(pads, odometer = 136300, todayIso = "2026-12-19", lastOdometer = 100800, lastDate = "2024-03-09")
        assertEquals(14500, st.remainingKm)
        assertEquals(80L, st.remainingDays)
        assertEquals(Due.MID, st.state)
        assertEquals(Due.FAR, st.kmState)
        assertEquals(Due.MID, st.daysState)
    }

    @Test
    fun nearWhenDaysReachTheSetting() {
        val p = PlanItem(carId = "X", partId = "OIL_ENGINE", intervalMonths = 2)
        val st = Due.compute(p, odometer = 136300, todayIso = "2026-12-19", lastOdometer = 136300, lastDate = "2026-11-01")
        assertEquals(13L, st.remainingDays)
        assertEquals(Due.NEAR, st.state)
    }

    @Test
    fun nearWhenKmReachTheSetting() {
        val st = Due.compute(oil, odometer = 139600, todayIso = "2026-12-08", lastOdometer = 130000, lastDate = "2026-10-01")
        assertEquals(400, st.remainingKm)
        assertEquals(Due.NEAR, st.state)
    }

    @Test
    fun settingChangesTheThreshold() {
        val strict = Due.compute(oil, odometer = 137500, todayIso = "2026-12-08", lastOdometer = 130000, lastDate = "2026-10-01", th = Thresholds(nearDays = 200, nearKm = 3000))
        assertEquals(Due.NEAR, strict.state)
    }

    @Test
    fun daysAreExactAcrossDst() {
        // الفترة بتعدي على تغيير الساعة في مصر (أبريل/أكتوبر) ولازم تفضل 245 يوم بالظبط
        assertEquals(245L, Due.daysUntil("2026-03-01", "2026-11-01"))
        assertEquals(80L, Due.daysUntil("2026-12-19", "2027-03-09"))
    }

    @Test
    fun inspectOnlyPartIsCheckState() {
        val pads = PlanItem(carId = "X", partId = "BRAKE_PADS_FRONT", checkEveryKm = 10000)
        val st = Due.compute(pads, odometer = 143000, todayIso = "2026-12-08", lastOdometer = 138000, lastDate = "2026-09-01")
        assertEquals(Due.CHECK, st.state)
        assertEquals(5000, st.remainingKm)
        assertNull(st.dueKm)
    }

    @Test
    fun monthsCountToo() {
        val st = Due.compute(oil, odometer = 130100, todayIso = "2026-12-08", lastOdometer = 130000, lastDate = "2026-08-01")
        assertEquals(Due.MID, st.state)
        assertEquals(2027, Due.parse(st.dueDate!!)!![0])
    }

    @Test
    fun addMonthsHandlesYearEnd() {
        assertEquals("2027-02-15", Due.addMonths("2026-11-15", 3))
    }

    @Test
    fun nextDailyAlarmIsNineAmTodayOrTomorrow() {
        fun cal(y: Int, m: Int, d: Int, h: Int): Long =
            java.util.Calendar.getInstance().apply {
                clear(); set(y, m - 1, d, h, 0, 0)
            }.timeInMillis
        fun parts(ms: Long): Triple<Int, Int, Int> =
            java.util.Calendar.getInstance().apply { timeInMillis = ms }.let {
                Triple(it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH))
            }
        // الساعة 8 الصبح -> نفس اليوم 9
        val a = Due.nextNineAmMillis(cal(2026, 12, 8, 8))
        assertEquals(Triple(2026, 12, 8), parts(a))
        // الساعة 10 الصبح -> بكرة 9
        val b = Due.nextNineAmMillis(cal(2026, 12, 8, 10))
        assertEquals(Triple(2026, 12, 9), parts(b))
        // آخر يوم في الشهر
        val c = Due.nextNineAmMillis(cal(2026, 12, 31, 23))
        assertEquals(Triple(2027, 1, 1), parts(c))
    }

    @Test
    fun displayDateFormatIsDayMonthYear() {
        assertEquals("28-11-2023", Due.dmy("2023-11-28"))
        assertEquals("05-01-2027", Due.dmy("2027-01-05"))
        assertEquals("مش تاريخ", Due.dmy("مش تاريخ"))
    }

    @Test
    fun numberFormatting() {
        assertEquals("10,000", Due.num(10000))
        assertEquals("999", Due.num(999))
    }
}
