package com.sayyanaty.app

import com.sayyanaty.app.data.Backup
import com.sayyanaty.app.data.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BackupTest {

    @Test
    fun parsesDeliveredFile() {
        val f = File("src/test/resources/sunny-v2.xlsx")
        assertTrue("ملف الاختبار مش موجود: ${f.absolutePath}", f.exists())
        val sheets = f.inputStream().use { Xlsx.readSheets(it) }
        val parsed = Backup.parse(sheets)
        assertTrue("الملف مش متعرف عليه كنسخة احتياطية", parsed.isBackup)
        assertEquals(1, parsed.cars.size)
        val car = parsed.cars[0]
        assertEquals("NISSAN-SUNNY-2014-1500", car.catalogCarId)
        assertEquals(136000, car.odometer)
        assertEquals(16, car.parts.size)
        assertEquals(16, car.services.size)
        assertEquals("1", parsed.settings["odo_value"])
        assertEquals("months", parsed.settings["odo_unit"])
    }

    @Test
    fun roundTripThroughExportCode() {
        val parts = (1..16).map {
            Backup.PartRow(
                partId = if (it == 1) "OIL_ENGINE" else "CUSTOM:$it",
                name = "قطعة $it",
                intervalKm = if (it == 1) 8000 else null,
                intervalMonths = null,
                lastDate = "2026-06-25",
                lastOdometer = 133500,
                pct = 25,
                remainingKm = 2500,
                remainingDays = 30,
                confidence = "owner",
                notes = "ملاحظة $it"
            )
        }
        val services = (1..16).map {
            Backup.ServiceRow("OIL_ENGINE", "زيت الموتور", "2026-06-25", 133500, 130000, "موبيل 5W30")
        }
        val car = Backup.CarSheet(
            catalogCarId = "NISSAN-SUNNY-2014-1500",
            brandAr = "نيسان",
            modelAr = "صني",
            year = 2014,
            engineCc = 1500,
            odometer = 136000,
            label = "نيسان صني",
            parts = parts,
            hidden = listOf("AC_FILTER"),
            services = services
        )
        val sheets = listOf(
            Backup.SETTINGS to Backup.settingsRows(mapOf("odo_value" to "1", "odo_unit" to "months")),
            Backup.sheetName(car.label, car.year) to Backup.carRows(car)
        )
        val bytes = Xlsx.writeBytes(sheets)
        val back = Backup.parse(Xlsx.readSheets(bytes.inputStream()))
        assertTrue(back.isBackup)
        assertEquals(1, back.cars.size)
        assertEquals(16, back.cars[0].parts.size)
        assertEquals(16, back.cars[0].services.size)
        assertEquals(listOf("AC_FILTER"), back.cars[0].hidden)
        assertEquals(8000, back.cars[0].parts[0].intervalKm)
        assertEquals(130000L, back.cars[0].services[0].costPiastres)
        assertEquals("months", back.settings["odo_unit"])
    }

    @Test
    fun rejectsForeignFile() {
        val sheets = listOf("Sheet1" to listOf(listOf("اسم", "سعر"), listOf("طنابير", "2200")))
        assertTrue(!Backup.parse(sheets).isBackup)
    }
}
