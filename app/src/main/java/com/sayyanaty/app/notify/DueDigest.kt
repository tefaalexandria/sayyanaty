package com.sayyanaty.app.notify

import com.sayyanaty.app.data.Due

/**
 * نص إشعار الصيانة. القاعدة: العنوان لازم يطابق اللي تحته — لو مفيش حاجة عدّت
 * مينفعش نقول «عدّت ميعادها». والقطع الأقرب ميعادًا تطلع فوق.
 * دالة نقية من غير أندرويد عشان تتست على JVM.
 */
object DueDigest {

    data class Entry(val carLabel: String, val partName: String, val st: Due.Status)

    data class Text(val title: String, val body: String, val lines: List<String>)

    private const val MAX_ITEMS = 6

    /** سطر القطعة: بيقول الكيلومتر والأيام مع بعض، لأن الحالة ممكن تكون عدّت بالتاريخ بس. */
    private fun lineOf(e: Entry): String {
        val km = Due.kmLine(e.st)
        val days = Due.daysLine(e.st)
        val rest = when {
            km.isBlank() -> days
            days.isBlank() -> km
            else -> "$km · $days"
        }
        return e.partName + ": " + rest
    }

    /**
     * @param reminder true لما يكون ده تذكير مش تنبيه أول (القطعة كانت في إشعار قبل كده):
     *                 العنوان بيبدأ بـ«تذكير:» وفي آخر سطر بيقول امتى هيتكرر.
     */
    fun build(entries: List<Entry>, reminder: Boolean = false): Text? {
        val passed = entries.filter { it.st.state == Due.PASSED }
            .sortedWith(compareByDescending<Entry> { it.st.usedPct ?: 0 }.thenBy { it.carLabel })
        val near = entries.filter { it.st.state == Due.NEAR }
            .sortedWith(compareByDescending<Entry> { it.st.usedPct ?: 0 }.thenBy { it.carLabel })
        if (passed.isEmpty() && near.isEmpty()) return null

        val baseTitle = if (passed.isNotEmpty()) "فيه صيانة عدّت ميعادها" else "قطع قرّبت تتغير"
        val title = if (reminder) "تذكير: $baseTitle" else baseTitle
        val multiCar = entries.map { it.carLabel }.distinct().size > 1
        val lines = ArrayList<String>()
        var shown = 0

        fun section(header: String, items: List<Entry>) {
            if (items.isEmpty()) return
            lines.add(header)
            for (e in items) {
                if (shown >= MAX_ITEMS) break
                val text = lineOf(e)
                lines.add("• " + if (multiCar) "${e.carLabel} — $text" else text)
                shown++
            }
        }

        section("عدّى ميعاده:", passed)
        section("قرّب يتغير:", near)
        val extra = (passed.size + near.size) - shown
        if (extra > 0) lines.add("(+$extra قطعة كمان)")
        if (reminder) lines.add("هيفضل يذكّرك كل أسبوع لحد ما تتغير.")

        // نص مختصر للنسخة المطوية من الإشعار: القطع بس من غير عناوين الأقسام
        val flat = lines.filter { it.startsWith("• ") }.take(3).map { it.removePrefix("• ") }
        val body = if (flat.isEmpty()) lines.joinToString("\n") else flat.joinToString(" · ")
        return Text(title, body, lines)
    }
}
