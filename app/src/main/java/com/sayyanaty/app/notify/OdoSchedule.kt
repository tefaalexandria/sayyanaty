package com.sayyanaty.app.notify

import java.util.Calendar

/**
 * حساب مواعيد تذكير قراءة العداد. الافتراضي: كل جمعة 12 الظهر.
 * دوال نقية (Calendar بس) عشان تتست على JVM.
 */
object OdoSchedule {

    const val DEFAULT_DAYS = 7
    const val DEFAULT_WEEKDAY = Calendar.FRIDAY
    const val DEFAULT_HOUR = 12

    const val WEEK = "week"
    const val TWO_WEEKS = "2weeks"
    const val MONTH = "month"

    fun intervalDays(choice: String): Int = when (choice) {
        TWO_WEEKS -> 14
        MONTH -> 30
        else -> DEFAULT_DAYS
    }

    fun choiceOf(days: Int): String = when (days) {
        14 -> TWO_WEEKS
        30 -> MONTH
        else -> WEEK
    }

    fun periodText(days: Int): String = when (days) {
        14 -> "أسبوعين"
        30 -> "شهر"
        else -> "أسبوع"
    }

    fun weekdayName(weekday: Int): String = when (weekday) {
        Calendar.SATURDAY -> "السبت"
        Calendar.SUNDAY -> "الأحد"
        Calendar.MONDAY -> "الاتنين"
        Calendar.TUESDAY -> "التلات"
        Calendar.WEDNESDAY -> "الأربع"
        Calendar.THURSDAY -> "الخميس"
        else -> "الجمعة"
    }

    /** أيام الأسبوع بالترتيب المصري: السبت أول. */
    val weekdays: List<Int> = listOf(
        Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
        Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
    )

    /** أول (يوم الأسبوع + الساعة) في نفس اللحظة أو بعدها. */
    fun firstAtOrAfter(weekday: Int, hour: Int, from: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = from
        c.set(Calendar.HOUR_OF_DAY, hour)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        var guard = 0
        while (c.get(Calendar.DAY_OF_WEEK) != weekday && guard < 8) {
            c.add(Calendar.DAY_OF_YEAR, 1)
            guard++
        }
        if (c.timeInMillis < from) c.add(Calendar.DAY_OF_YEAR, 7)
        return c.timeInMillis
    }

    /**
     * الميعاد اللي بعد ما التذكير يضرب: بنمشي قدّام بمدة الدورية وبعدين نسنّد على نفس
     * اليوم والوقت — فالجمعة 12 تفضل جمعة 12 مهما كانت المدة.
     */
    fun nextAfter(weekday: Int, hour: Int, intervalDays: Int, previous: Long): Long {
        val base = previous + intervalDays.toLong() * 24L * 60L * 60L * 1000L
        val at = firstAtOrAfter(weekday, hour, base)
        return if (at <= previous) firstAtOrAfter(weekday, hour, previous + 7L * 24L * 60L * 60L * 1000L) else at
    }
}
