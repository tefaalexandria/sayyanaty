package com.sayyanaty.app

import com.sayyanaty.app.data.CustomPart
import com.sayyanaty.app.data.Part
import com.sayyanaty.app.data.PlanItem
import com.sayyanaty.app.data.ServiceRecord
import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.Statuses
import com.sayyanaty.app.data.Thresholds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الإشعار لازم يحسب بنفس أرقام الشاشات بالحرف:
 * فترة المستخدم، والقطع المخفية، والأسماء المعدّلة، والقطع المضافة يدويًا.
 */
class StatusesTest {

    private val today = "2026-12-15"

    private fun oilPart() = Part(id = "OIL_ENGINE", group = "زيوت", nameAr = "زيت المحرك", nameEn = "Engine oil")

    private fun oilPlan(months: Int?) =
        PlanItem(carId = "C", partId = "OIL_ENGINE", intervalKm = 10000, intervalMonths = months)

    private fun lastOil(date: String = "2026-09-15", odo: Int = 130000) =
        ServiceRecord(carId = 1, partId = "OIL_ENGINE", date = date, odometer = odo)

    private fun build(
        plan: List<PlanItem> = listOf(oilPlan(6)),
        hidden: Set<String> = emptySet(),
        aliases: Map<String, String> = emptyMap(),
        overrides: Map<String, Pair<Int?, Int?>> = emptyMap(),
        last: Map<String, ServiceRecord> = mapOf("OIL_ENGINE" to lastOil()),
        custom: List<CustomPart> = emptyList(),
        odometer: Int = 132500
    ) = Statuses.build(plan, { oilPart() }, hidden, aliases, overrides, last, custom, odometer, today)

    @Test
    fun defaultMonthsUseTheCalendar() {
        val s = build()
        assertEquals(1, s.size)
        assertEquals(7500, s[0].second.remainingKm)
        assertEquals(90L, s[0].second.remainingDays)
    }

    @Test
    fun userOverrideBeatsTheDefaultMonths() {
        // العميل ظبط 3 شهور بدل 6: آخر تغيير 15 سبتمبر يبقى ميعاده 15 ديسمبر = النهاردة
        val s = build(overrides = mapOf("OIL_ENGINE" to (null to 3)))
        assertEquals(1, s.size)
        assertEquals(0L, s[0].second.remainingDays)
        assertEquals(7500, s[0].second.remainingKm)
    }

    @Test
    fun userOverrideOnKmIsApplied() {
        val s = build(overrides = mapOf("OIL_ENGINE" to (6000 to 6)))
        assertEquals(3500, s[0].second.remainingKm)
    }

    @Test
    fun thresholdsFromSettingsAreApplied() {
        // آخر تغيير 1 سبتمبر + 6 شهور = 1 مارس 2027، يعني فاضل 76 يوم من 15 ديسمبر
        val last = mapOf("OIL_ENGINE" to lastOil(date = "2026-09-01", odo = 130000))
        val normal = Statuses.build(listOf(oilPlan(6)), { oilPart() }, emptySet(), emptyMap(), emptyMap(), last, emptyList(), 130500, today)
        assertTrue(normal[0].second.state != Due.NEAR)
        val wide = Statuses.build(listOf(oilPlan(6)), { oilPart() }, emptySet(), emptyMap(), emptyMap(), last, emptyList(), 130500, today, Thresholds(nearDays = 90))
        assertEquals(Due.NEAR, wide[0].second.state)
    }

    @Test
    fun hiddenPartIsSkipped() {
        assertEquals(0, build(hidden = setOf("OIL_ENGINE")).size)
    }

    @Test
    fun renamedPartShowsTheUserAlias() {
        val s = build(aliases = mapOf("OIL_ENGINE" to "زيت 5W-30"))
        assertEquals("زيت 5W-30", s[0].first.nameAr)
    }

    @Test
    fun customPartIsIncludedWithItsOwnInterval() {
        val s = build(last = emptyMap(), custom = listOf(CustomPart(id = 7, carId = 1, name = "قلب طرمبة", intervalKm = 60000)))
        assertEquals(2, s.size)
        val custom = s.first { it.first.id == "CUSTOM:7" }
        assertEquals("قلب طرمبة", custom.first.nameAr)
        assertEquals(60000, custom.second.remainingKm)
        assertTrue(custom.second.remainingDays == null)
    }
}
