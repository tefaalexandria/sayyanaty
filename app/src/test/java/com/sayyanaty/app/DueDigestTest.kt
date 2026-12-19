package com.sayyanaty.app

import com.sayyanaty.app.data.Due
import com.sayyanaty.app.notify.DueDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** نص الإشعار: العنوان لازم يطابق المحتوى، والترتيب بالأقرب، والفصل بين العربيات. */
class DueDigestTest {

    private fun st(state: String, used: Int, remKm: Int?, remDays: Long?) = Due.Status(
        partId = "P", usedPct = used, kmPct = used, daysPct = null, dueKm = null,
        remainingKm = remKm, remainingPct = null, dueDate = null, remainingDays = remDays,
        state = state, baseOdometer = 133200, baseDate = "2024-03-26", hasHistory = true,
        checkEveryKm = null, intervalKm = 8000, confidence = "estimated", notes = "", sourceId = ""
    )

    @Test
    fun allNearSaysNearNotPassed() {
        val d = DueDigest.build(
            listOf(
                DueDigest.Entry("نيسان صني", "زيت المحرك", st(Due.NEAR, 94, 7500, null)),
                DueDigest.Entry("نيسان صني", "فلتر الهوا", st(Due.NEAR, 91, 14500, null))
            )
        )!!
        assertEquals("قطع قرّبت تتغير", d.title)
        assertFalse(d.body.contains("عدّت"))
        assertTrue(d.body.contains("زيت المحرك: فاضل 7,500 كم"))
    }

    @Test
    fun passedOnlySaysPassed() {
        val d = DueDigest.build(
            listOf(DueDigest.Entry("نيسان صني", "سير الكاتينة", st(Due.PASSED, 130, -24000, null)))
        )!!
        assertEquals("فيه صيانة عدّت ميعادها", d.title)
        assertTrue(d.body.contains("متأخر 24,000 كم"))
    }

    @Test
    fun mixedSplitsSectionsAndOrdersByUrgency() {
        val d = DueDigest.build(
            listOf(
                DueDigest.Entry("نيسان صني", "فلتر الهوا", st(Due.NEAR, 91, 14500, null)),
                DueDigest.Entry("نيسان صني", "زيت المحرك", st(Due.NEAR, 97, 7500, null)),
                DueDigest.Entry("نيسان صني", "تيل الفرامل", st(Due.PASSED, 140, -4000, null))
            )
        )!!
        assertEquals("فيه صيانة عدّت ميعادها", d.title)
        val iPassed = d.lines.indexOf("عدّى ميعاده:")
        val iNear = d.lines.indexOf("قرّب يتغير:")
        assertTrue("لازم قسم عدّى الأول", iPassed in 0 until iNear)
        assertTrue(d.lines[iPassed + 1].contains("تيل الفرامل"))
        // الأقرب فوق: الزيت (97%) قبل فلتر الهوا (91%)
        val iOil = d.lines.indexOfFirst { it.contains("زيت المحرك") }
        val iAir = d.lines.indexOfFirst { it.contains("فلتر الهوا") }
        assertTrue("الأقرب ميعادًا لازم يطلع فوق", iOil in 0 until iAir)
    }

    @Test
    fun twoCarsGetClearSeparator() {
        val d = DueDigest.build(
            listOf(
                DueDigest.Entry("نيسان صني", "زيت المحرك", st(Due.NEAR, 97, 7500, null)),
                DueDigest.Entry("شيفروليه لانوس", "سير الكاتينة", st(Due.PASSED, 120, -12000, null))
            )
        )!!
        val joined = d.lines.joinToString("\n")
        assertTrue("اسم العربية لازم يبان مع القطعة", joined.contains("نيسان صني — زيت المحرك"))
        assertTrue(joined.contains("شيفروليه لانوس — سير الكاتينة"))
    }

    @Test
    fun reminderSaysItIsAReminderAndWhenItComesBack() {
        val items = listOf(DueDigest.Entry("نيسان صني", "زيت المحرك", st(Due.NEAR, 94, 300, 10)))
        val first = DueDigest.build(items)!!
        assertEquals("قطع قرّبت تتغير", first.title)
        assertFalse(first.lines.any { it.contains("تذكير") })

        val again = DueDigest.build(items, reminder = true)!!
        assertEquals("تذكير: قطع قرّبت تتغير", again.title)
        assertTrue(again.lines.any { it.contains("كل أسبوع") })
        // الجسم المختصر مابيتلوثش بسطر التذكير
        assertFalse(again.body.contains("كل أسبوع"))
    }

    @Test
    fun nothingDueMeansNoNotification() {
        assertNull(DueDigest.build(listOf(DueDigest.Entry("نيسان صني", "زيت", st(Due.FAR, 20, 40000, null)))))
        assertNull(DueDigest.build(emptyList()))
    }

    @Test
    fun daysOverdueIsShownEvenWhenKmLooksFine() {
        val d = DueDigest.build(
            listOf(DueDigest.Entry("نيسان صني", "مياه التبريد", st(Due.PASSED, 112, 7500, -40)))
        )!!
        assertEquals("فيه صيانة عدّت ميعادها", d.title)
        assertTrue("لازم يبان إن المتأخر أيام", d.body.contains("متأخر 40 يوم"))
        assertTrue(d.body.contains("فاضل 7,500 كم"))
    }
}
