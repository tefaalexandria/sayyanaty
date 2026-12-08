package com.sayyanaty.app

import com.sayyanaty.app.data.Backup
import com.sayyanaty.app.data.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** النموذج الفاضي لازم يعدّي نفس مسار الاستيراد اللي التطبيق بيستخدمه. */
class TemplateTest {

    @Test
    fun templatePassesImport() {
        val sheets = Backup.templateSheets()
        val parsed = Backup.parse(sheets)
        assertTrue("النموذج مش متعرف عليه كنسخة احتياطية", parsed.isBackup)
        assertEquals(1, parsed.cars.size)
        val car = parsed.cars[0]
        assertEquals("NISSAN-SUNNY-2014-1500", car.catalogCarId)
        assertEquals(136000, car.odometer)
        assertEquals(1, car.parts.size)
        assertEquals(1, car.services.size)
        assertEquals("2026-06-25", car.services[0].date)

        // نفس الملف بعد الكتابة والقراءة (المسار الحقيقي: ملف على الجهاز)
        val bytes = Xlsx.writeBytes(sheets)
        val out = File(System.getProperty("sayyanaty.template.out") ?: "/downloads/sayyanaty/sayyanaty-template-empty.xlsx")
        out.parentFile?.mkdirs()
        out.writeBytes(bytes)
        println("TEMPLATE " + out.absolutePath + " " + bytes.size + " bytes")

        val back = out.inputStream().use { Xlsx.readSheets(it) }
        assertEquals(listOf("تعليمات", "نموذج"), back.map { it.first })
        val again = Backup.parse(back)
        assertTrue("النموذج المولَّد مش متعرف عليه", again.isBackup)
        assertEquals(1, again.cars.size)
        assertEquals(1, again.partCount)
        assertEquals(1, again.serviceCount)
        assertEquals(136000, again.cars[0].odometer)
        assertEquals("مثال — امسحه أو عدّله", again.cars[0].parts[0].notes)

        // نسخة النموذج اللي المستخدم بيملاها: بدون صفوف المثال، بقطعة وصيانة حقيقية
        val filled = ArrayList<List<String>>()
        filled.add(listOf(Backup.MAGIC))
        filled.add(listOf("CAR", "NISSAN-SUNNY-2014-1500", "نيسان", "صني", "2014", "1500", "141000", "نيسان صني"))
        filled.add(emptyList())
        filled.add(listOf("PART", "part_id", "القطعة", "فترة كم", "فترة شهر", "آخر تغيير", "عداد آخر تغيير", "النسبة", "فاضل كم", "فاضل يوم", "الثقة", "ملاحظات"))
        filled.add(listOf("PART", "OIL_ENGINE", "زيت الموتور", "10000", "6", "2026-11-01", "139000", "", "", "", "owner", ""))
        filled.add(emptyList())
        filled.add(listOf("SERVICE", "part_id", "القطعة", "التاريخ", "العداد", "التكلفة", "ملاحظات"))
        filled.add(listOf("SERVICE", "OIL_ENGINE", "زيت الموتور", "2026-11-01", "139000", "1450", "موبيل"))
        val f2 = Backup.parse(listOf("تعليمات" to Backup.templateSheets()[0].second, "نموذج" to filled))
        assertTrue(f2.isBackup)
        assertEquals(1, f2.cars.size)
        assertEquals(141000, f2.cars[0].odometer)
        assertEquals(1, f2.partCount)
        assertEquals(1, f2.serviceCount)
        assertEquals(145000L, f2.cars[0].services[0].costPiastres)
    }
}
