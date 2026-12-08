package com.sayyanaty.app.data

import java.util.Calendar

/**
 * حساب ميعاد التغيير الجاي. دوال نقية من غير أندرويد، عشان تتست من غير جهاز.
 *
 * القاعدة: العميل بيسجل إنه غيّر القطعة عند كيلومتر X وتاريخ D،
 * فالميعاد الجاي بالكيلومتر = X + فترة القطعة، وبالشهور = D + شهور القطعة،
 * واللي يجي الأول هو الميعاد. والعدّاد بيرجع ينقص من قراءة العداد الحالية.
 *
 * ألوان الحالة:
 *  - FAR   أخضر: لسه بدري
 *  - MID   أصفر: وسط
 *  - NEAR  أحمر: قرّب الميعاد
 *  - PASSED أسود: عدّى الكيلومتر المسموح
 *  - CHECK أزرق: قطعة بتتفحص (ملهاش كيلومتر ثابت)
 */
object Due {

    const val FAR = "far"
    const val MID = "mid"
    const val NEAR = "near"
    const val PASSED = "passed"
    const val CHECK = "check"

    /** حدود الألوان: نسبة المتبقي من الفترة، أو حدود مطلقة. */
    const val NEAR_PCT = 10
    const val NEAR_KM = 1000
    const val NEAR_DAYS = 30L
    const val MID_PCT = 40
    const val MID_DAYS = 90L

    data class Status(
        val partId: String,
        val usedPct: Int?,
        val kmPct: Int?,
        val daysPct: Int?,
        val dueKm: Int?,
        val remainingKm: Int?,
        val remainingPct: Int?,
        val dueDate: String?,
        val remainingDays: Long?,
        val state: String,
        val baseOdometer: Int,
        val baseDate: String,
        val hasHistory: Boolean,
        val checkEveryKm: Int?,
        val intervalKm: Int?,
        val confidence: String,
        val notes: String,
        val sourceId: String
    )

    fun nextDueKm(baseOdometer: Int, intervalKm: Int?): Int? =
        intervalKm?.takeIf { it > 0 }?.let { baseOdometer + it }

    /** ترتيب العرض: الأسود ثم الأحمر ثم الأصفر ثم الأخضر، والأزرق (للفحص) في الآخر. */
    fun rank(state: String): Int = when (state) {
        PASSED -> 0
        NEAR -> 1
        MID -> 2
        FAR -> 3
        else -> 4
    }

    fun compute(
        plan: PlanItem,
        odometer: Int,
        todayIso: String,
        lastOdometer: Int?,
        lastDate: String?
    ): Status {
        val hasHistory = lastOdometer != null
        val baseKm = lastOdometer ?: odometer
        val baseDate = lastDate?.takeIf { it.isNotBlank() } ?: todayIso

        val dueKm = nextDueKm(baseKm, plan.intervalKm)
        val dueDate = plan.intervalMonths?.takeIf { it > 0 }?.let { addMonths(baseDate, it) }
        val remKm = dueKm?.minus(odometer)
        val remDays = dueDate?.let { daysUntil(todayIso, it) }
        val checkRem = plan.checkEveryKm?.takeIf { it > 0 }?.let { it - (odometer - baseKm) }
        val remainingKm = remKm ?: checkRem
        val ref = plan.intervalKm ?: plan.checkEveryKm
        val pct = if (remainingKm != null && ref != null && ref > 0) remainingKm * 100 / ref else null

        // نسبة الاستهلاك: الأعلى بين (الماشي ÷ فترة الكيلومترات) و(الأيام ÷ فترة الأيام)
        // النسبة بتحسب على فترة التغيير بس. القطع اللي بتتفحص بس (من غير فترة تغيير) تفضل «للفحص».
        val kmRef = plan.intervalKm?.takeIf { it > 0 }
        val kmPct = if (kmRef != null) (odometer - baseKm) * 100.0 / kmRef else null
        val daysRef = if (dueDate != null) daysUntil(baseDate, dueDate) else null
        val daysUsed = daysUntil(baseDate, todayIso)
        val daysPct = if (daysRef != null && daysRef > 0 && daysUsed != null) daysUsed * 100.0 / daysRef else null
        val rawPct = listOfNotNull(kmPct, daysPct).maxOrNull()
        val usedPct: Int? = rawPct?.let { Math.round(it).toInt().coerceAtLeast(0) }
        val kmPctInt: Int? = kmPct?.let { Math.round(it).toInt().coerceAtLeast(0) }
        val daysPctInt: Int? = daysPct?.let { Math.round(it).toInt().coerceAtLeast(0) }

        // الحالة العامة = الأسوأ بين الكيلومترات والأيام، والشريط بيعرض الكيلومترات بس.
        val state = listOfNotNull(stateOf(kmPctInt), stateOf(daysPctInt)).minByOrNull { rank(it) } ?: CHECK

        return Status(
            partId = plan.partId,
            usedPct = usedPct,
            kmPct = kmPctInt,
            daysPct = daysPctInt,
            dueKm = dueKm,
            remainingKm = remainingKm,
            remainingPct = pct,
            dueDate = dueDate,
            remainingDays = remDays,
            state = state,
            baseOdometer = baseKm,
            baseDate = baseDate,
            hasHistory = hasHistory,
            checkEveryKm = plan.checkEveryKm,
            intervalKm = plan.intervalKm,
            confidence = plan.confidence,
            notes = plan.notes,
            sourceId = plan.sourceId
        )
    }

    fun addMonths(dateIso: String, months: Int): String? {
        val d = parse(dateIso) ?: return null
        val c = Calendar.getInstance()
        c.clear()
        c.set(d[0], d[1] - 1, d[2])
        c.add(Calendar.MONTH, months)
        return format(c)
    }

    fun daysUntil(fromIso: String, toIso: String): Long? {
        val a = parse(fromIso) ?: return null
        val b = parse(toIso) ?: return null
        val ca = Calendar.getInstance().apply { clear(); set(a[0], a[1] - 1, a[2]) }
        val cb = Calendar.getInstance().apply { clear(); set(b[0], b[1] - 1, b[2]) }
        return (cb.timeInMillis - ca.timeInMillis) / 86_400_000L
    }

    fun parse(s: String): IntArray? {
        if (s.length < 10) return null
        val y = s.substring(0, 4).toIntOrNull() ?: return null
        val m = s.substring(5, 7).toIntOrNull() ?: return null
        val d = s.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return intArrayOf(y, m, d)
    }

    fun format(c: Calendar): String = String.format(
        "%04d-%02d-%02d",
        c.get(Calendar.YEAR),
        c.get(Calendar.MONTH) + 1,
        c.get(Calendar.DAY_OF_MONTH)
    )

    /** صيغة العرض في كارت القطعة: يوم-شهر-سنة (28-11-2023). التخزين والحساب بيفضلوا yyyy-MM-dd. */
    fun dmy(iso: String): String {
        val a = parse(iso) ?: return iso
        val d = if (a[2] < 10) "0" + a[2] else a[2].toString()
        val m = if (a[1] < 10) "0" + a[1] else a[1].toString()
        return d + "-" + m + "-" + a[0]
    }

    fun today(): String = format(Calendar.getInstance())

    /** ميعاد التنبيه اليومي الجاي (9 الصبح) بعد اللحظة دي. */
    fun nextNineAmMillis(nowMillis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    fun num(n: Int): String {
        val neg = n < 0
        val s = Math.abs(n).toString()
        val sb = StringBuilder()
        for ((i, ch) in s.withIndex()) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
            sb.append(ch)
        }
        return if (neg) "-$sb" else sb.toString()
    }

    /** حالة النسبة لوحدها: أخضر/أصفر/أحمر/أسود. */
    fun stateOf(pct: Int?): String? = when {
        pct == null -> null
        pct > 100 -> PASSED
        pct >= 90 -> NEAR
        pct >= 40 -> MID
        else -> FAR
    }

    fun pctText(st: Status): String = st.kmPct?.let { "$it%" } ?: "للفحص"

    fun kmLine(st: Status): String {
        val km = st.remainingKm ?: return ""
        return when {
            km > 0 -> "فاضل ${num(km)} كم"
            km == 0 -> "مستحق النهاردة"
            else -> "متأخر ${num(-km)} كم"
        }
    }

    fun daysLine(st: Status): String {
        val d = st.remainingDays ?: return ""
        return when {
            d > 0 -> "فاضل $d يوم"
            d == 0L -> "مستحق النهاردة"
            else -> "متأخر ${-d} يوم"
        }
    }
}
