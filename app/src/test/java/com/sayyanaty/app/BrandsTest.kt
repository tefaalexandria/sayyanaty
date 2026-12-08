package com.sayyanaty.app

import com.sayyanaty.app.data.Brands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandsTest {

    @Test
    fun egyptBrandsPlusOtherLast() {
        assertEquals(48, Brands.all.size)
        assertEquals(48, Brands.all.distinct().size)
        assertEquals(Brands.OTHER, Brands.picker.last())
        assertEquals(49, Brands.picker.size)
        // ماركات أحمد اللي ذكرها بالاسم
        for (b in listOf("مرسيدس", "بي إم دبليو", "فولكس فاجن", "أودي", "أوبل", "بيجو", "سيتروين",
            "فيات", "سيات", "سكودا", "رينو", "هوندا", "مازدا", "سوزوكي", "سوبارو", "لاند روفر",
            "جاكوار", "فولفو", "ميني", "بورش", "لكزس", "إنفينيتي", "جيب", "دودج", "فورد",
            "كاديلاك", "جي إم سي", "تيسلا", "جيلي", "هافال", "تشانجان", "جاك", "دونغ فينج",
            "فوتون", "كينج لونج", "جولدن دراجون", "ساوايست", "إم جي", "شيري", "جيتور",
            "بي واي دي", "نيسان", "تويوتا", "هيونداي", "كيا", "ميتسوبيشي", "شيفروليه", "رام")) {
            assertTrue("ناقصة: $b", Brands.all.contains(b))
        }
        // ترتيب أبجدي (بعد توحيد الألف)
        fun k(x: String) = x.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
        assertEquals(Brands.all.sortedBy { k(it) }, Brands.all)
    }
}
