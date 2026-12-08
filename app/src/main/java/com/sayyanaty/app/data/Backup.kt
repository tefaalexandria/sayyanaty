package com.sayyanaty.app.data

/**
 * صيغة النسخة الاحتياطية: بناء وقراءة، من غير أي حاجة من أندرويد، عشان تتست على JVM.
 * نفس الدوال دي هي اللي التطبيق بيصدّر بيها وبيقرا بيها، فالاختبار بيختبر نفس المسار.
 */
object Backup {

    const val MAGIC = "SAYYANATY-BACKUP-2"
    const val SETTINGS = "SETTINGS"

    data class PartRow(
        val partId: String,
        val name: String,
        val intervalKm: Int?,
        val intervalMonths: Int?,
        val lastDate: String,
        val lastOdometer: Int?,
        val pct: Int?,
        val remainingKm: Int?,
        val remainingDays: Long?,
        val confidence: String,
        val notes: String
    )

    data class ServiceRow(
        val partId: String,
        val name: String,
        val date: String,
        val odometer: Int,
        val costPiastres: Long,
        val notes: String
    )

    data class CarSheet(
        val catalogCarId: String,
        val brandAr: String,
        val modelAr: String,
        val year: Int,
        val engineCc: Int,
        val odometer: Int,
        val label: String,
        val parts: List<PartRow>,
        val hidden: List<String>,
        val services: List<ServiceRow>
    )

    data class Parsed(val cars: List<CarSheet>, val settings: Map<String, String>) {
        val isBackup: Boolean get() = cars.isNotEmpty()
        val partCount: Int get() = cars.sumOf { it.parts.size }
        val serviceCount: Int get() = cars.sumOf { it.services.size }
    }

    /** ورقة العربية كاملة (الاسم + الصفوف) بنفس الترتيب اللي التطبيق بيصدّر بيه. */
    fun carSheet(car: CarSheet): Pair<String, List<List<String>>> =
        sheetName(car.label.ifBlank { car.brandAr + " " + car.modelAr }, car.year) to carRows(car)

    const val TEMPLATE_SHEET = "نموذج"
    const val GUIDE_SHEET = "تعليمات"

    /**
     * نموذج فاضي بنفس schema الاستيراد بالحرف: ورقة «تعليمات» + ورقة «نموذج» فيها صف مثال واحد
     * في قسم PART وواحد في قسم SERVICE. النموذج نفسه بيعدّي نفس مسار الاستيراد.
     */
    fun templateSheets(): List<Pair<String, List<List<String>>>> {
        val guide = ArrayList<List<String>>()
        guide.add(listOf("نموذج صياناتي — طريقة الاستخدام"))
        guide.add(listOf("١) املا ورقة «نموذج» وبعدين ابعت الملف لنفسك واستورده من التطبيق: الإعدادات ← استيراد بيانات."))
        guide.add(listOf("٢) صف CAR = بيانات العربية. العمود الأول بعد CAR هو كود العربية زي ما هو في التطبيق، وبعده الماركة والموديل والسنة وسعة الموتور وقراءة العداد واسم العربية اللي يظهر في التطبيق."))
        guide.add(listOf("٣) كل صف تحت عنوان PART = قطعة: كود القطعة، اسمها، كل كام كيلومتر بتتغير (فترة كم)، كل كام شهر (فترة شهر)، آخر تاريخ تغيير، وعداد آخر تغيير."))
        guide.add(listOf("٤) كل صف تحت عنوان SERVICE = صيانة اتعملت: كود القطعة، اسمها، التاريخ، العداد وقتها، والتكلفة بالجنيه."))
        guide.add(listOf("٥) التاريخ يتكتب كده: 2026-06-25 (سنة-شهر-يوم). الأرقام من غير فواصل: 136000."))
        guide.add(listOf("٦) سيب الخانة فاضية لو مش عارفها. القطعة اللي مش في التطبيق اكتب كودها CUSTOM:1 و CUSTOM:2 وهكذا واكتب اسمها."))
        guide.add(listOf("٧) صفوف المثال معلّمة بكلمة «مثال» في عمود الملاحظات — امسحها أو عدّلها قبل ما تبعت الملف."))
        guide.add(listOf("٨) متغيّرش أسماء الشيتات ولا ترتيب الأعمدة ولا تحذف صفوف العناوين (PART / SERVICE)."))

        val car = ArrayList<List<String>>()
        car.add(listOf(MAGIC))
        car.add(listOf("CAR", "NISSAN-SUNNY-2014-1500", "نيسان", "صني", "2014", "1500", "136000", "نيسان صني"))
        car.add(emptyList())
        car.add(
            listOf(
                "PART", "part_id", "القطعة", "فترة كم", "فترة شهر", "آخر تغيير", "عداد آخر تغيير",
                "النسبة", "فاضل كم", "فاضل يوم", "الثقة", "ملاحظات"
            )
        )
        car.add(listOf("PART", "OIL_ENGINE", "زيت الموتور", "10000", "6", "", "", "", "", "", "owner", "مثال — امسحه أو عدّله"))
        car.add(emptyList())
        car.add(listOf("SERVICE", "part_id", "القطعة", "التاريخ", "العداد", "التكلفة", "ملاحظات"))
        car.add(listOf("SERVICE", "OIL_ENGINE", "زيت الموتور", "2026-06-25", "133500", "1300", "مثال — امسحه أو عدّله"))
        return listOf(GUIDE_SHEET to guide, TEMPLATE_SHEET to car)
    }

    fun sheetName(label: String, year: Int): String = Xlsx.safeName(label.ifBlank { "عربية" } + " " + year)

    fun settingsRows(values: Map<String, String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        rows.add(listOf(SETTINGS))
        rows.add(listOf("KEY", "VALUE"))
        for ((k, v) in values) rows.add(listOf(k, v))
        return rows
    }

    fun carRows(car: CarSheet): List<List<String>> {
        val rows = ArrayList<List<String>>()
        rows.add(listOf(MAGIC))
        rows.add(
            listOf(
                "CAR", car.catalogCarId, car.brandAr, car.modelAr,
                car.year.toString(), car.engineCc.toString(), car.odometer.toString(), car.label
            )
        )
        rows.add(emptyList())
        rows.add(
            listOf(
                "PART", "part_id", "القطعة", "فترة كم", "فترة شهر", "آخر تغيير", "عداد آخر تغيير",
                "النسبة", "فاضل كم", "فاضل يوم", "الثقة", "ملاحظات"
            )
        )
        for (p in car.parts) {
            rows.add(
                listOf(
                    "PART", p.partId, p.name,
                    p.intervalKm?.toString() ?: "", p.intervalMonths?.toString() ?: "",
                    p.lastDate, p.lastOdometer?.toString() ?: "",
                    p.pct?.toString() ?: "", p.remainingKm?.toString() ?: "", p.remainingDays?.toString() ?: "",
                    p.confidence, p.notes
                )
            )
        }
        if (car.hidden.isNotEmpty()) {
            rows.add(emptyList())
            rows.add(listOf("HIDDEN", "part_id"))
            for (h in car.hidden) rows.add(listOf("HIDDEN", h))
        }
        rows.add(emptyList())
        rows.add(listOf("SERVICE", "part_id", "القطعة", "التاريخ", "العداد", "التكلفة", "ملاحظات"))
        for (s in car.services) {
            rows.add(
                listOf(
                    "SERVICE", s.partId, s.name, s.date, s.odometer.toString(),
                    String.format(java.util.Locale.US, "%.2f", s.costPiastres / 100.0),
                    s.notes
                )
            )
        }
        return rows
    }

    private fun int(row: List<String>, i: Int): Int? = row.getOrNull(i)?.trim()?.toIntOrNull()
    private fun long(row: List<String>, i: Int): Long? = row.getOrNull(i)?.trim()?.toLongOrNull()

    fun parse(sheets: List<Pair<String, List<List<String>>>>): Parsed {
        val cars = ArrayList<CarSheet>()
        val settings = LinkedHashMap<String, String>()
        for ((_, rows) in sheets) {
            val first = rows.firstOrNull()?.getOrNull(0)?.trim() ?: continue
            if (first == SETTINGS) {
                for (row in rows.drop(1)) {
                    val k = row.getOrNull(0)?.trim() ?: continue
                    val v = row.getOrNull(1)?.trim() ?: continue
                    if (k == "KEY" || k.isBlank()) continue
                    settings[k] = v
                }
                continue
            }
            if (first != MAGIC) continue
            val carRow = rows.firstOrNull { it.getOrNull(0) == "CAR" } ?: continue
            val parts = ArrayList<PartRow>()
            val hidden = ArrayList<String>()
            val services = ArrayList<ServiceRow>()
            for (row in rows) {
                when (row.getOrNull(0)) {
                    "PART" -> {
                        val pid = row.getOrNull(1)?.trim().orEmpty()
                        if (pid.isBlank() || pid == "part_id") continue
                        parts.add(
                            PartRow(
                                partId = pid,
                                name = row.getOrNull(2)?.trim().orEmpty(),
                                intervalKm = int(row, 3),
                                intervalMonths = int(row, 4),
                                lastDate = row.getOrNull(5)?.trim().orEmpty(),
                                lastOdometer = int(row, 6),
                                pct = int(row, 7),
                                remainingKm = int(row, 8),
                                remainingDays = long(row, 9),
                                confidence = row.getOrNull(10)?.trim().orEmpty(),
                                notes = row.getOrNull(11)?.trim().orEmpty()
                            )
                        )
                    }
                    "HIDDEN" -> {
                        val pid = row.getOrNull(1)?.trim().orEmpty()
                        if (pid.isNotBlank() && pid != "part_id") hidden.add(pid)
                    }
                    "SERVICE" -> {
                        val pid = row.getOrNull(1)?.trim().orEmpty()
                        if (pid.isBlank() || pid == "part_id") continue
                        val date = row.getOrNull(3)?.trim().orEmpty()
                        if (Due.parse(date) == null) continue
                        services.add(
                            ServiceRow(
                                partId = pid,
                                name = row.getOrNull(2)?.trim().orEmpty(),
                                date = date,
                                odometer = int(row, 4) ?: 0,
                                costPiastres = ((row.getOrNull(5)?.trim()?.toDoubleOrNull() ?: 0.0) * 100).toLong(),
                                notes = row.getOrNull(6).orEmpty()
                            )
                        )
                    }
                }
            }
            cars.add(
                CarSheet(
                    catalogCarId = carRow.getOrNull(1)?.trim().orEmpty(),
                    brandAr = carRow.getOrNull(2)?.trim().orEmpty(),
                    modelAr = carRow.getOrNull(3)?.trim().orEmpty(),
                    year = int(carRow, 4) ?: 0,
                    engineCc = int(carRow, 5) ?: 0,
                    odometer = int(carRow, 6) ?: 0,
                    label = carRow.getOrNull(7)?.trim().orEmpty(),
                    parts = parts,
                    hidden = hidden,
                    services = services
                )
            )
        }
        return Parsed(cars, settings)
    }
}
