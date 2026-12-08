package com.sayyanaty.app.data

/** قطعة استهلاكية في القاموس الموحّد. */
data class Part(
    val id: String,
    val group: String,
    val nameAr: String,
    val nameEn: String
)

/** نسخة صيانة لعربية معيّنة من الكتالوج (ماركة/موديل/سنة/محرك). */
data class CatalogCar(
    val id: String,
    val brandAr: String,
    val brandEn: String,
    val modelAr: String,
    val modelEn: String,
    val yearFrom: Int,
    val yearTo: Int,
    val engineCc: Int,
    val engineCode: String,
    val transmission: String
) {
    fun title(): String = "$brandAr $modelAr".trim()
    fun sub(): String = buildList {
        add(if (yearTo > yearFrom) "$yearFrom–$yearTo" else "$yearFrom")
        if (engineCc > 0) add("$engineCc cc")
        if (transmission.isNotBlank()) add(transmission)
    }.joinToString(" · ")
}

/** فترة صيانة لقطعة داخل عربية. أي رقم فاضي = مش منطبق. */
data class PlanItem(
    val carId: String,
    val partId: String,
    val intervalKm: Int? = null,
    val intervalMonths: Int? = null,
    val firstAtKm: Int? = null,
    val checkEveryKm: Int? = null,
    val notes: String = "",
    val sourceId: String = "",
    val confidence: String = CONF_ESTIMATED
) {
    companion object {
        const val CONF_OFFICIAL = "official"
        const val CONF_DEALER = "dealer"
        const val CONF_ESTIMATED = "estimated"
    }
}

data class Source(
    val id: String,
    val title: String,
    val type: String,
    val url: String
)

/**
 * قرار الاستيراد: أي عربية موجودة الملف بيستبدلها.
 * القاعدة: نفس كود الكتالوج (وبنفس الاسم لو موجود) — عربية بكود مختلف بتتضاف جديدة
 * ومش بتلمس أي عربية تانية في الجراج.
 */
object ImportMatch {
    fun indexToReplace(existing: List<Car>, catalogCarId: String, label: String): Int {
        val sameCode = existing.withIndex().filter { it.value.catalogCarId == catalogCarId }
        if (sameCode.isEmpty()) return -1
        return (sameCode.firstOrNull { it.value.label == label } ?: sameCode.first()).index
    }
}

/** عربية في جراج العميل. */
data class Car(
    val id: Long = 0,
    val catalogCarId: String = "",
    val label: String = "",
    val brandAr: String = "",
    val modelAr: String = "",
    val year: Int = 0,
    val engineCc: Int = 0,
    val odometer: Int = 0,
    val odometerAt: Long = 0,
    val createdAt: Long = 0
) {
    fun title(): String = label.ifBlank { "$brandAr $modelAr".trim() }
}

/** قطعة أضافها العميل بنفسه لعربيته. */
data class CustomPart(
    val id: Long = 0,
    val carId: Long = 0,
    val name: String = "",
    val intervalKm: Int? = null,
    val intervalMonths: Int? = null
)

/**
 * آخر صيانة لكل قطعة من صفوف مرتّبة بنفس ترتيب استعلام lastService
 * (عداد DESC، تاريخ DESC، id DESC). الغرض: استعلام واحد بدل استعلام لكل قطعة.
 * الدالة نقية عشان تتست على JVM من غير أندرويد.
 */
object LastByPart {
    fun pick(rows: List<ServiceRecord>): Map<String, ServiceRecord> {
        val out = HashMap<String, ServiceRecord>()
        for (r in rows) if (!out.containsKey(r.partId)) out[r.partId] = r
        return out
    }
}

/** صف في سجل الصيانة: العميل عمل صيانة/تغيير قطعة عند كيلومتر معيّن. */
data class ServiceRecord(
    val id: Long = 0,
    val carId: Long = 0,
    val partId: String = "",
    val date: String = "",
    val odometer: Int = 0,
    val costPiastres: Long = 0,
    val notes: String = "",
    val createdAt: Long = 0
)
