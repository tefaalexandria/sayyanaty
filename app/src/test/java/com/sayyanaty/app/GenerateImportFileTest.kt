package com.sayyanaty.app

import com.sayyanaty.app.data.Backup
import com.sayyanaty.app.data.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * بيولّد ملف الاستيراد بنفس كود التصدير اللي في التطبيق (Backup + Xlsx)،
 * وبعدين يقراه تاني ويتأكد من الأرقام. مفيش سكربت منفصل.
 */
class GenerateImportFileTest {

    @Test
    fun regenerateSunnyFileFromExportCode() {
        val src = File("src/test/resources/sunny-v2.xlsx")
        assertTrue("ملف الاختبار مش موجود: ${src.absolutePath}", src.exists())

        // 1) قراءة الملف اللي اترفض بنفس كود الاستيراد
        val parsed = src.inputStream().use { Xlsx.readSheets(it) }.let { Backup.parse(it) }
        assertTrue("القراءة فشلت", parsed.isBackup)
        assertEquals(1, parsed.cars.size)
        val car = parsed.cars[0]
        assertEquals("NISSAN-SUNNY-2014-1500", car.catalogCarId)
        assertEquals(136000, car.odometer)
        assertEquals(16, car.parts.size)
        assertEquals(16, car.services.size)

        // 2) توليد الملف بنفس دوال التصدير
        val sheets = ArrayList<Pair<String, List<List<String>>>>()
        sheets.add(Backup.SETTINGS to Backup.settingsRows(parsed.settings))
        for (c in parsed.cars) sheets.add(Backup.carSheet(c))
        val bytes = Xlsx.writeBytes(sheets)

        val out = File(System.getProperty("sayyanaty.out") ?: "/downloads/sayyanaty/sayyanaty-import-sunny-v3.xlsx")
        out.parentFile?.mkdirs()
        out.writeBytes(bytes)
        println("WROTE ${out.absolutePath} (${bytes.size} bytes)")
        assertTrue("الملف مش مكتوب", out.length() > 2000)

        // 3) قراءة الملف المولَّد تاني بنفس كود الاستيراد
        val back = out.inputStream().use { Xlsx.readSheets(it) }
        assertEquals(listOf("SETTINGS", "نيسان صني 2014"), back.map { it.first })
        val again = Backup.parse(back)
        assertTrue("الملف المولَّد مش متعرف عليه", again.isBackup)
        assertEquals(1, again.cars.size)
        assertEquals(16, again.partCount)
        assertEquals(16, again.serviceCount)
        val c2 = again.cars[0]
        assertEquals("NISSAN-SUNNY-2014-1500", c2.catalogCarId)
        assertEquals(136000, c2.odometer)
        assertEquals("نيسان", c2.brandAr)
        assertEquals("صني", c2.modelAr)
        assertEquals(2014, c2.year)
        assertEquals(1500, c2.engineCc)
        // نفس أسماء القطع والفترات زي الأصل
        assertEquals(car.parts.map { it.partId to it.name }, c2.parts.map { it.partId to it.name })
        assertEquals(car.parts.map { it.intervalKm }, c2.parts.map { it.intervalKm })
        assertEquals(car.services.map { it.partId + it.date + it.odometer + it.costPiastres },
            c2.services.map { it.partId + it.date + it.odometer + it.costPiastres })
        // العداد محفوظ في صف CAR
        val carRow = back.first { it.first != "SETTINGS" }.second.first { it.getOrNull(0) == "CAR" }
        assertEquals("136000", carRow.getOrNull(6))
        println("OK sheets=" + back.map { it.first } + " parts=" + again.partCount + " services=" + again.serviceCount)
    }
}
