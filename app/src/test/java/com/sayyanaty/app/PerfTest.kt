package com.sayyanaty.app

import com.sayyanaty.app.data.Catalog
import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.LastByPart
import com.sayyanaty.app.data.Part
import com.sayyanaty.app.data.PlanItem
import com.sayyanaty.app.data.ServiceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * أرقام الأداء اللي بتتقال في التقرير لازم تطلع من تشغيل، مش من الإحساس:
 *  - LastByPart: الاستعلام الواحد بيرجّع نفس نتيجة استعلام لكل قطعة؟
 *  - الحساب نفسه (Due.compute) بيكلّف كام على 20 قطعة؟
 *  - فهرسة الكتالوج بترجّع نفس النتايج؟
 */
class PerfTest {

    private fun svc(id: Long, part: String, date: String, odo: Int) =
        ServiceRecord(id = id, carId = 1, partId = part, date = date, odometer = odo)

    @Test
    fun lastByPartMatchesPerPartQuery() {
        // نفس الترتيب اللي SQL بيرجّعه: عداد DESC، تاريخ DESC، id DESC
        val rows = listOf(
            svc(9, "OIL_ENGINE", "2026-05-01", 142600),
            svc(4, "OIL_ENGINE", "2025-01-10", 120000),
            svc(7, "SPARK_PLUGS", "2025-03-19", 138600),
            svc(2, "SPARK_PLUGS", "2024-02-29", 100300),
            svc(5, "TIRES", "2023-11-28", 96000),
            svc(8, "CUSTOM:1", "2024-03-26", 133200)
        )
        val picked = LastByPart.pick(rows)
        assertEquals(4, picked.size)
        // نفس اللي ORDER BY ... LIMIT 1 لكل قطعة بيرجّعه
        for (pid in listOf("OIL_ENGINE", "SPARK_PLUGS", "TIRES", "CUSTOM:1")) {
            val expected = rows.filter { it.partId == pid }
                .sortedWith(compareByDescending<ServiceRecord> { it.odometer }
                    .thenByDescending { it.date }
                    .thenByDescending { it.id })
                .first()
            assertEquals("آخر صيانة غلط للقطعة $pid", expected, picked[pid])
        }
        assertEquals(9L, picked["OIL_ENGINE"]!!.id)
        assertEquals(7L, picked["SPARK_PLUGS"]!!.id)
    }

    @Test
    fun lastByPartOnEmptyIsEmpty() {
        assertTrue(LastByPart.pick(emptyList()).isEmpty())
    }

    @Test
    fun dueComputeCostForTwentyParts() {
        val plan = listOf(
            PlanItem("C", "OIL_ENGINE", intervalKm = 8000, intervalMonths = 6),
            PlanItem("C", "SPARK_PLUGS", intervalKm = 20000, intervalMonths = 60),
            PlanItem("C", "BRAKE_PADS_FRONT", checkEveryKm = 10000),
            PlanItem("C", "BATTERY", intervalMonths = 36, checkEveryKm = 10000)
        )
        val today = Due.today()
        val iterations = 2000
        // تسخين الـJIT
        repeat(200) { for (p in plan) Due.compute(p, 142845, today, 133200, "2024-03-26") }
        val t0 = System.nanoTime()
        var sink = 0
        repeat(iterations) {
            for (p in plan) sink += Due.compute(p, 142845, today, 133200, "2024-03-26").state.length
        }
        val ms = (System.nanoTime() - t0) / 1_000_000.0
        val per20 = ms / iterations * 5.0 // 20 قطعة = 5 أضعاف الـ4 في الخطة
        println("PERF due.compute: 20 قطعة = ${"%.4f".format(per20)} ms (sink=$sink, ${iterations} دورة)")
        assertTrue("الحساب نفسه بطيء بشكل غير متوقع: $per20 ms", per20 < 5.0)
    }

    @Test
    fun catalogIndexMatchesLinearSearch() {
        val parts = (1..21).map { Part("P$it", "g", "اسم $it", "name $it") }
        val plans = (1..21).map { PlanItem("CAR_A", "P$it", intervalKm = it * 1000) } +
            (1..21).map { PlanItem("CAR_B", "P$it", intervalKm = it * 2000) }
        val cat = Catalog(1, "", parts, emptyList(), plans, emptyList(), emptyList())
        assertEquals(parts[19], cat.part("P20"))
        assertEquals(null, cat.part("NOPE"))
        assertEquals(21, cat.planFor("CAR_A").size)
        assertEquals(1000, cat.planFor("CAR_A").first { it.partId == "P1" }.intervalKm)
        assertEquals(2000, cat.planFor("CAR_B").first { it.partId == "P1" }.intervalKm)
        assertTrue(cat.planFor("CAR_UNKNOWN").isEmpty())
    }
}
