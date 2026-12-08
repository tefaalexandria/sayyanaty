package com.sayyanaty.app.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * الكتالوج: قاموس القطع + نسخ العربيات + فترات الصيانة + المصادر.
 * الأصل بيتجهّز في Excel، وبيتحوّل لملف catalog.json بيدخل جوه التطبيق،
 * وبيتستورد منه نسخة محدثة من غير ما ننزّل نسخة جديدة من التطبيق.
 */
data class Catalog(
    val version: Int,
    val updatedAt: String,
    val parts: List<Part>,
    val cars: List<CatalogCar>,
    val plans: List<PlanItem>,
    val sources: List<Source>,
    val generic: List<PlanItem>
) {
    // فهارس بتتبني مرة واحدة بدل بحث خطّي في كل نداء (الحالة بتتحسب لكل قطعة في كل بناء شاشة).
    private val partIndex by lazy(LazyThreadSafetyMode.NONE) { parts.associateBy { it.id } }
    private val carIndex by lazy(LazyThreadSafetyMode.NONE) { cars.associateBy { it.id } }
    private val sourceIndex by lazy(LazyThreadSafetyMode.NONE) { sources.associateBy { it.id } }
    private val plansByCar by lazy(LazyThreadSafetyMode.NONE) { plans.groupBy { it.carId } }

    fun part(id: String): Part? = partIndex[id]
    fun car(id: String): CatalogCar? = carIndex[id]
    fun source(id: String): Source? = sourceIndex[id]

    /** خطة العربية. لو العربية مش في الكتالوج بنستخدم الجدول العام التقديري. */
    fun planFor(catalogCarId: String): List<PlanItem> {
        val own = plansByCar[catalogCarId]
        return if (!own.isNullOrEmpty()) own else generic
    }

    fun hasOwnPlan(catalogCarId: String): Boolean = plans.any { it.carId == catalogCarId }

    fun brands(): List<String> = cars.map { it.brandAr }.distinct()
    fun models(brand: String): List<String> = cars.filter { it.brandAr == brand }.map { it.modelAr }.distinct()
    fun variants(brand: String, model: String): List<CatalogCar> =
        cars.filter { it.brandAr == brand && it.modelAr == model }
}

object CatalogStore {
    private const val FILE = "catalog.json"

    fun load(ctx: Context): Catalog {
        val custom = File(ctx.filesDir, FILE)
        if (custom.exists() && custom.length() > 0) {
            parse(custom.readText(Charsets.UTF_8))?.let { return it }
        }
        val bundled = ctx.assets.open(FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parse(bundled) ?: EMPTY
    }

    fun importFile(ctx: Context, uri: Uri): Catalog? = try {
        val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        val cat = text?.let { parse(it) }
        if (cat != null) File(ctx.filesDir, FILE).writeText(text, Charsets.UTF_8)
        cat
    } catch (e: Exception) {
        null
    }

    val EMPTY = Catalog(0, "", emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

    fun parse(text: String): Catalog? = try {
        val o = JSONObject(text)
        Catalog(
            version = o.optInt("version", 1),
            updatedAt = o.optString("updated_at", ""),
            parts = o.optJSONArray("parts").mapArr {
                Part(it.getString("id"), it.optString("group_ar"), it.optString("name_ar"), it.optString("name_en"))
            },
            cars = o.optJSONArray("cars").mapArr {
                CatalogCar(
                    id = it.getString("id"),
                    brandAr = it.optString("brand_ar"),
                    brandEn = it.optString("brand_en"),
                    modelAr = it.optString("model_ar"),
                    modelEn = it.optString("model_en"),
                    yearFrom = it.optInt("year_from"),
                    yearTo = it.optInt("year_to"),
                    engineCc = it.optInt("engine_cc"),
                    engineCode = it.optString("engine_code"),
                    transmission = it.optString("transmission")
                )
            },
            plans = o.optJSONArray("plans").mapArr { it.plan(null) },
            sources = o.optJSONArray("sources").mapArr {
                Source(it.getString("id"), it.optString("title"), it.optString("type"), it.optString("url"))
            },
            generic = o.optJSONArray("generic").mapArr { it.plan("GENERIC") }
        )
    } catch (e: Exception) {
        null
    }

    private fun JSONObject.plan(carId: String?): PlanItem = PlanItem(
        carId = carId ?: optString("car_id"),
        partId = optString("part_id"),
        intervalKm = nint("interval_km"),
        intervalMonths = nint("interval_months"),
        firstAtKm = nint("first_at_km"),
        checkEveryKm = nint("check_every_km"),
        notes = optString("notes_ar"),
        sourceId = optString("source_id"),
        confidence = optString("confidence", PlanItem.CONF_ESTIMATED)
    )

    private fun JSONObject.nint(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val v = optInt(key, 0)
        return if (v > 0) v else null
    }

    private inline fun <T> JSONArray?.mapArr(f: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>(length())
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            out.add(f(o))
        }
        return out
    }
}
