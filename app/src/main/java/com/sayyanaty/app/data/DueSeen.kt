package com.sayyanaty.app.data

/**
 * متابعة آخر تنبيه اتبعت لكل قطعة، عشان الإشعار مايتكررش كل يوم بنفس الكلام.
 *
 * القاعدة: بننبّه أول مرة القطعة تدخل «قرّبت/عدّت»، وبنعيد التذكير في تلات حالات بس:
 *  ١) الحالة اتغيّرت (قرّبت ← عدّت).
 *  ٢) العداد زاد ١,٠٠٠ كم أو أكتر من آخر تنبيه.
 *  ٣) عدّى أسبوع على آخر تنبيه.
 * والقطعة اللي اتغيرت فعلًا (اتعملها صيانة) بتتشال من القايمة، فلو رجعت تاني تنبّه من الأول.
 *
 * دالة نقية (نصوص وأرقام) عشان تتست على JVM من غير أندرويد.
 */
object DueSeen {

    data class Item(val state: String, val atMillis: Long, val odometer: Int)

    const val RENUDGE_DAYS = 7L
    const val RENUDGE_KM = 1000

    /** سطر لكل قطعة: partId|state|millis|odometer */
    fun parse(raw: String?): Map<String, Item> {
        val out = HashMap<String, Item>()
        if (raw.isNullOrBlank()) return out
        for (line in raw.split('\n')) {
            val f = line.trim().split('|')
            if (f.size != 4) continue
            val at = f[2].toLongOrNull() ?: continue
            val odo = f[3].toIntOrNull() ?: continue
            if (f[0].isBlank()) continue
            out[f[0]] = Item(f[1], at, odo)
        }
        return out
    }

    fun format(map: Map<String, Item>): String =
        map.entries.joinToString("\n") { "${it.key}|${it.value.state}|${it.value.atMillis}|${it.value.odometer}" }

    fun shouldNotify(
        prev: Item?,
        state: String,
        nowMillis: Long,
        odometer: Int,
        renudgeDays: Long = RENUDGE_DAYS,
        renudgeKm: Int = RENUDGE_KM
    ): Boolean {
        if (prev == null) return true
        if (prev.state != state) return true
        if (odometer - prev.odometer >= renudgeKm) return true
        return (nowMillis - prev.atMillis) / 86_400_000L >= renudgeDays
    }
}
