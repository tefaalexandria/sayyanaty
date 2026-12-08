package com.sayyanaty.app

import com.sayyanaty.app.data.Backup
import com.sayyanaty.app.data.Car
import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.ImportMatch
import com.sayyanaty.app.data.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * بيحوّل شيت أحمد اليدوي («جدول الصيانات» + «تفاصيل العربية») لملف استيراد بصيغة صياناتي.
 * العربية: شيفروليه لانوس 2016 (مش نيسان صني — دي عربية تانية عنده في البرنامج).
 * القراءة والكتابة بنفس كود التطبيق (Xlsx.readSheets / Backup.carSheet / Backup.parse).
 */
class ConvertAhmedScheduleTest {

    private val src = File("src/test/resources/ahmed-schedule.xlsx")
    private val planFile = File("src/test/resources/lanos-plan.txt")
    private val outFile = File("/downloads/sayyanaty/sayyanaty-import-lanos-2016.xlsx")

    private val carCode = "CHEVROLET-LANOS-2005-1500"
    private val carLabel = "شيفروليه لانوس"

    /** أرقام عربية-هندية أو فارسية → لاتينية. */
    private fun norm(s: String): String {
        val sb = StringBuilder()
        for (ch in s) {
            sb.append(
                when (ch) {
                    in '\u0660'..'\u0669' -> ('0' + (ch - '\u0660'))
                    in '\u06F0'..'\u06F9' -> ('0' + (ch - '\u06F0'))
                    '\u066B' -> '.'
                    '\u066C' -> ','
                    else -> ch
                }
            )
        }
        return sb.toString().trim()
    }

    private fun num(s: String): Int? = norm(s).toDoubleOrNull()?.toInt()

    /** خلية التاريخ في إكسل رقم سيريال (45377.0) — بنحوّله لتاريخ ISO. */
    private fun date(s: String): String? {
        val v = norm(s)
        if (v.isEmpty()) return null
        val serial = v.toDoubleOrNull()
        if (serial != null) {
            if (serial < 20000 || serial > 80000) return null
            return LocalDate.of(1899, 12, 30).plusDays(serial.toLong()).toString()
        }
        return if (Due.parse(v) != null) v else null
    }

    /** أسماء أحمد → أكواد قطع كتالوج شيفروليه لانوس. */
    private val catalogByName = mapOf(
        "سير التقسيمة" to "TIMING_BELT",
        "تيل امامي" to "BRAKE_PADS_FRONT",
        "مياة موبيل" to "COOLANT",
        "زيت فيتيس" to "GEAR_OIL_MT",
        "فلتر بنزين" to "FUEL_FILTER",
        "زيت" to "OIL_ENGINE",
        "بوجيهات" to "SPARK_PLUGS"
    )

    private fun lanosPlan(): Map<String, List<String>> {
        val out = HashMap<String, List<String>>()
        for (line in planFile.readLines(Charsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue
            val f = line.split("|")
            out[f[0]] = f
        }
        return out
    }

    @Test
    fun convertAhmedSchedule() {
        assertTrue("الملف الأصلي مش موجود", src.exists())
        assertTrue("خطة اللانوس مش موجودة", planFile.exists())
        val plan = lanosPlan()
        assertEquals("عدد قطع خطة اللانوس", 19, plan.size)

        // 1) الملف الأصلي زي ما هو: الاستيراد بيرفضه (مش نسخة احتياطية)
        val sheets = src.inputStream().use { Xlsx.readSheets(it) }
        assertEquals(listOf("جدول الصيانات", "تفاصيل العربية"), sheets.map { it.first })
        assertFalse("الملف الأصلي اتحسب نسخة احتياطية", Backup.parse(sheets).isBackup)

        val schedule = sheets.first { it.first == "جدول الصيانات" }.second
        val details = sheets.first { it.first == "تفاصيل العربية" }.second

        // 2) مقاس الكاوتش: أرقام عربية-هندية كنص — بتتقري نص ومش بتكسر القارئ
        assertEquals("مقاس الكاوتش", details[0][0])
        assertEquals("١٣/١٧٥/٧٠", details[0][1])
        assertEquals("13/175/70", norm(details[0][1]))

        // 3) العداد الحالي
        assertEquals("الكيلومترات الان", schedule[0][0])
        val odometer = num(schedule[0][4])
        assertNotNull("عداد العربية مش مقروء", odometer)
        assertEquals(142845, odometer)

        val headerIdx = schedule.indexOfFirst { it.getOrNull(1)?.trim() == "نوع الصيانة" }
        assertTrue("صف العناوين مش موجود", headerIdx >= 0)

        val parts = ArrayList<Backup.PartRow>()
        val services = ArrayList<Backup.ServiceRow>()
        val customNames = ArrayList<String>()
        val mapped = ArrayList<String>()
        for (row in schedule.drop(headerIdx + 1)) {
            val name = norm(row.getOrNull(1) ?: "")
            if (name.isEmpty()) continue
            val d = date(row.getOrNull(2) ?: "")
            assertNotNull("تاريخ مش مفهوم: $name", d)
            val odo = num(row.getOrNull(3) ?: "")
            assertNotNull("عداد مش مفهوم: $name", odo)
            val km = num(row.getOrNull(4) ?: "")
            val mappedId = catalogByName[name]
            if (mappedId != null) {
                // أي قطعة بنربطها بكتالوج لازم تكون موجودة في خطة اللانوس،
                // وإلا هتختفي من الشاشة (الحالة بتتحسب من الخطة بس).
                assertTrue("القطعة $mappedId مش في خطة اللانوس", plan.containsKey(mappedId))
                mapped.add(mappedId)
            }
            val pid = mappedId ?: run {
                customNames.add(name)
                "CUSTOM:" + customNames.size
            }
            parts.add(Backup.PartRow(pid, name, km, null, d!!, odo, null, null, null, "owner", ""))
            services.add(Backup.ServiceRow(pid, name, d, odo!!, 0L, ""))
        }
        assertEquals("عدد القطع", 20, parts.size)
        assertEquals("القطع المربوطة بالكتالوج", 7, mapped.size)
        assertEquals("القطع المضافة", 13, customNames.size)

        val car = Backup.CarSheet(
            catalogCarId = carCode,
            brandAr = "شيفروليه",
            modelAr = "لانوس",
            year = 2016,
            engineCc = 1500,
            odometer = odometer!!,
            label = carLabel,
            parts = parts,
            hidden = emptyList(),
            services = services
        )

        // 4) الكتابة بنفس دوال التصدير
        val bytes = Xlsx.writeBytes(listOf(Backup.carSheet(car)))
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(bytes)
        assertTrue("الملف الناتج صغير", outFile.length() > 2000)
        println("WROTE ${outFile.absolutePath} (${bytes.size} bytes)")

        // 5) القراءة بنفس قارئ الاستيراد
        val back = outFile.inputStream().use { Xlsx.readSheets(it) }
        assertEquals("شيتات الملف الناتج", listOf("شيفروليه لانوس 2016"), back.map { it.first })
        val parsed = Backup.parse(back)
        assertTrue("الملف الناتج مش متعرف عليه", parsed.isBackup)
        assertEquals("عدد العربيات", 1, parsed.cars.size)
        assertEquals("عدد القطع", 20, parsed.partCount)
        assertEquals("عدد الصيانات", 20, parsed.serviceCount)

        val c = parsed.cars[0]
        assertEquals(carCode, c.catalogCarId)
        assertEquals(142845, c.odometer)
        assertEquals(carLabel, c.label)
        assertEquals("شيفروليه", c.brandAr)
        assertEquals("لانوس", c.modelAr)
        assertEquals(2016, c.year)
        assertEquals(1500, c.engineCc)
        assertEquals(parts.map { it.partId }, c.parts.map { it.partId })
        assertEquals(parts.map { it.name }, c.parts.map { it.name })
        assertEquals(
            services.map { it.partId + "|" + it.date + "|" + it.odometer },
            c.services.map { it.partId + "|" + it.date + "|" + it.odometer }
        )
        for (s in c.services) assertNotNull("تاريخ مرفوض: ${s.partId} ${s.date}", Due.parse(s.date))
        for (s in c.services) assertTrue("عداد غريب: ${s.partId} ${s.odometer}", s.odometer in 100000..c.odometer)

        // 6) فتراته هو محفوظة، والباقي بيرجع لخطة اللانوس
        fun partRow(pid: String) = c.parts.first { it.partId == pid }
        assertEquals(8000, partRow("OIL_ENGINE").intervalKm ?: -1)
        assertEquals(20000, partRow("SPARK_PLUGS").intervalKm ?: -1)
        assertEquals(2, c.parts.count { it.intervalKm != null })
        assertEquals("60000", plan["TIMING_BELT"]!![1])
        assertEquals("60000", plan["WATER_PUMP"]!![1])
        assertEquals(null, partRow("TIMING_BELT").intervalKm) // بيسيب فترة الكتالوج 60,000

        // 7) عيّنات بالاسم
        fun svc(pid: String) = c.services.first { it.partId == pid }
        assertEquals("2026-05-01", svc("OIL_ENGINE").date)
        assertEquals(142600, svc("OIL_ENGINE").odometer)
        assertEquals("2025-03-19", svc("SPARK_PLUGS").date)
        assertEquals(138600, svc("SPARK_PLUGS").odometer)
        assertEquals("2024-03-26", svc("TIMING_BELT").date)
        assertEquals(133200, svc("TIMING_BELT").odometer)
        assertEquals("2025-03-19", svc("FUEL_FILTER").date)
        assertEquals("2024-03-26", svc("GEAR_OIL_MT").date)

        // 8) الاستيراد: بيضيف عربية جديدة ومش بيلمس الصني
        val sunny = Car(id = 1, catalogCarId = "NISSAN-SUNNY-2014-1500", label = "نيسان صني")
        val garage = listOf(sunny)
        assertEquals("ملف اللانوس لازم يضيف عربية جديدة", -1, ImportMatch.indexToReplace(garage, carCode, carLabel))
        assertEquals("نفس ملف الصني بيستبدلها", 0, ImportMatch.indexToReplace(garage, sunny.catalogCarId, "نيسان صني"))
        assertEquals(
            "لانوس تانية بنفس الكود والاسم بتستبدل اللانوس الموجودة (مش الصني)",
            1,
            ImportMatch.indexToReplace(listOf(sunny, Car(id = 2, catalogCarId = carCode, label = carLabel)), carCode, carLabel)
        )

        println(
            "OK car=$carLabel $carCode odo=${c.odometer} parts=${c.parts.size} services=${c.services.size} " +
                "catalog=${mapped.joinToString("/")} custom=${customNames.size}"
        )
    }
}
