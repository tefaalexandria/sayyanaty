package com.sayyanaty.app.data

/**
 * حساب حالات كل قطع العربية في مكان واحد.
 *
 * الشاشات والإشعار لازم يستخدموا الدالة دي، عشان الأرقام تطابق بعض بالحرف:
 * فترات المستخدم (partIntervals) والقطع المخفية والأسماء المعدّلة والقطع المضافة يدويًا
 * كلها بتتطبّق هنا. قبل كده مسار الإشعار كان بيحسب على خطة الكتالوج الخام،
 * فكان بيطلع أيام على المدة الافتراضية بدل المدة اللي العميل ظبطها.
 *
 * الدالة نقية (بتاخد البيانات جاهزة) عشان تتست على JVM من غير أندرويد.
 */
object Statuses {

    fun build(
        plan: List<PlanItem>,
        catalogPart: (String) -> Part?,
        hidden: Set<String>,
        aliases: Map<String, String>,
        overrides: Map<String, Pair<Int?, Int?>>,
        lastByPart: Map<String, ServiceRecord>,
        customParts: List<CustomPart>,
        odometer: Int,
        today: String,
        thresholds: Thresholds = Thresholds.DEFAULT
    ): List<Pair<Part, Due.Status>> {
        val out = ArrayList<Pair<Part, Due.Status>>()

        for (p in plan) {
            if (hidden.contains(p.partId)) continue
            val base = catalogPart(p.partId) ?: continue
            val part = aliases[p.partId]?.let { base.copy(nameAr = it) } ?: base
            val last = lastByPart[p.partId]
            val ov = overrides[p.partId]
            val plan2 = if (ov != null) {
                p.copy(intervalKm = ov.first ?: p.intervalKm, intervalMonths = ov.second ?: p.intervalMonths)
            } else {
                p
            }
            out.add(part to Due.compute(plan2, odometer, today, last?.odometer, last?.date, thresholds))
        }

        for (cp in customParts) {
            val cid = "CUSTOM:" + cp.id
            if (hidden.contains(cid)) continue
            val part = Part(id = cid, group = "قطع مضافة", nameAr = aliases[cid] ?: cp.name, nameEn = "")
            val plan = PlanItem(
                carId = "CUSTOM",
                partId = part.id,
                intervalKm = cp.intervalKm,
                intervalMonths = cp.intervalMonths,
                notes = "قطعة أضافها العميل",
                confidence = PlanItem.CONF_ESTIMATED
            )
            val last = lastByPart[part.id]
            val ov = overrides[part.id]
            val plan2 = if (ov != null) {
                plan.copy(intervalKm = ov.first ?: plan.intervalKm, intervalMonths = ov.second ?: plan.intervalMonths)
            } else {
                plan
            }
            out.add(part to Due.compute(plan2, odometer, today, last?.odometer, last?.date, thresholds))
        }

        return out
    }
}
