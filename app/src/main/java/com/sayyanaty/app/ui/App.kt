package com.sayyanaty.app.ui

import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.sayyanaty.app.update.Release
import com.sayyanaty.app.update.Update
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import com.sayyanaty.app.data.Brands
import com.sayyanaty.app.data.Car
import com.sayyanaty.app.data.Catalog
import com.sayyanaty.app.data.CatalogCar
import com.sayyanaty.app.data.CatalogStore
import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.Statuses
import com.sayyanaty.app.data.ImportMatch
import com.sayyanaty.app.data.Part
import com.sayyanaty.app.data.PlanItem
import com.sayyanaty.app.data.Repo
import com.sayyanaty.app.data.ServiceRecord
import com.sayyanaty.app.data.Thresholds
import com.sayyanaty.app.data.Backup
import com.sayyanaty.app.data.Xlsx
import com.sayyanaty.app.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

enum class Screen { GARAGE, CAR, ADD, HISTORY, SETTINGS, ABOUT }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(app)

    var catalog: Catalog by mutableStateOf(CatalogStore.load(app))
        private set
    var cars: List<Car> by mutableStateOf(repo.cars())
        private set
    var screen: Screen by mutableStateOf(Screen.GARAGE)
        private set
    var currentCarId: Long by mutableStateOf(0L)
        private set
    var lastPartName: String by mutableStateOf("")
    // مفيش رسالة متخزنة: كل رسالة بتظهر كـToast لحظة حدوثها وخلاص، فمش بتنط لشاشة تانية.

    /** نسخة أحدث متاحة على جيت هاب (لو فيه) — بيظهر شريط تحديث في أعلى الشاشة. */
    var updateRelease: Release? by mutableStateOf(null)
        private set
    var updateBusy: Boolean by mutableStateOf(false)
        private set
    var updateNote: String by mutableStateOf("")
        private set

    fun appVersionName(): String = try {
        val app = getApplication<Application>()
        app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: ""
    } catch (e: Throwable) {
        ""
    }

    private fun online(): Boolean = try {
        val cm = getApplication<Application>()
            .getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val n = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(n) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Throwable) {
        true
    }

    /**
     * فحص التحديث من GitHub Releases.
     * التلقائي: مرة كل نص ساعة بالكتير، على ثريد لوحده، وبس لو فيه نت، وبيسكت تمامًا لو فشل.
     * اليدوي (من صفحة عن التطبيق) بيتخطى المدة ويقول النتيجة.
     */
    fun checkUpdate(manual: Boolean = false) {
        val now = System.currentTimeMillis()
        val last = repo.meta("update_checked_at")?.toLongOrNull() ?: 0L
        if (!manual && now - last < Update.MIN_GAP_MS) return
        if (!online()) {
            if (manual) say("مفيش نت دلوقتي")
            return
        }
        repo.setMeta("update_checked_at", now.toString())
        val current = appVersionName()
        Thread {
            val rel = Update.fetchLatest()
            val newer = if (rel != null && Update.isNewer(current, rel.tag)) rel else null
            Handler(Looper.getMainLooper()).post {
                updateRelease = newer
                if (manual) say(
                    when {
                        newer != null -> "فيه نسخة جديدة ${newer.version}"
                        rel == null -> "مش قادر أوصل لجيت هاب، جرّب تاني بعدين"
                        else -> "إنت على آخر نسخة ($current)"
                    }
                )
            }
        }.apply { isDaemon = true }.start()
    }

    fun dismissUpdate() {
        updateRelease = null
    }

    /** بينزّل الـAPK، بيتحقق من الـsha256، وبعدها بيفتح مثبّت أندرويد. */
    fun startUpdate() {
        val rel = updateRelease ?: return
        if (updateBusy) return
        val app = getApplication<Application>()
        updateBusy = true
        updateNote = "بنزّل النسخة ${rel.version}…"
        Thread {
            val dir = java.io.File(app.cacheDir, "exports").apply { mkdirs() }
            val f = java.io.File(dir, "sayyanaty-${rel.version}.apk")
            var failure: String? = null
            try {
                if (f.exists()) f.delete()
                val n = Update.download(rel.apkUrl, f)
                if (n <= 0L) {
                    failure = "التنزيل فشل"
                } else if (rel.sha256 != null && !Update.sha256Hex(f).equals(rel.sha256, ignoreCase = true)) {
                    failure = "الملف اللي نزل مش مطابق للبصمة"
                }
            } catch (e: Throwable) {
                failure = "التنزيل فشل"
            }
            Handler(Looper.getMainLooper()).post {
                updateBusy = false
                updateNote = ""
                val bad = failure
                if (bad != null) {
                    try {
                        f.delete()
                    } catch (e: Throwable) {
                        // مفيش حاجة تتعمل
                    }
                    say("$bad — جرّب تاني بعدين")
                } else {
                    installApk(app, f)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun installApk(app: Application, f: java.io.File) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".fileprovider", f)
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(i)
        } catch (e: Throwable) {
            say("مش قادر أفتح المثبّت. جرّب تحدّث من صفحة التحديثات.")
        }
    }

    /** كل كتابة في القاعدة بتزوّد الرقم ده، والشاشات بتقرأ بيه فبتبني نفسها من جديد. */
    init {
        // العربيات اللي اتضافت قبل 1.1.0 مش هنسألها عن اختيار القطع تاني.
        for (c in repo.cars()) {
            if (repo.meta("parts_ok_${c.id}") == null) repo.setMeta("parts_ok_${c.id}", "1")
        }
        // فحص التحديثات في الخلفية عند فتح التطبيق؛ لو مفيش شبكة بيسكت خالص.
        checkUpdate(false)
    }

    var dbRev: Int by mutableStateOf(0)
        private set

    private fun fail(what: String, e: Throwable) {
        val text = "فشل $what: ${e.message ?: e.javaClass.simpleName}"
        android.util.Log.e("Sayyanaty", text, e)
        android.widget.Toast.makeText(getApplication(), text, android.widget.Toast.LENGTH_LONG).show()
    }

    fun car(): Car? = cars.firstOrNull { it.id == currentCarId }

    fun open(id: Long) {
        currentCarId = id
        screen = Screen.CAR
    }

    fun go(s: Screen) {
        screen = s
    }

    fun back() {
        screen = when (screen) {
            Screen.CAR, Screen.ADD, Screen.SETTINGS -> Screen.GARAGE
            Screen.ABOUT -> Screen.SETTINGS
            Screen.HISTORY -> Screen.CAR
            Screen.GARAGE -> Screen.GARAGE
        }
    }

    /** رسالة مؤقتة: بتظهر في نفس الشاشة اللي حصل فيها الحدث ومبتتخزنش. */
    fun templateSheets(): List<Pair<String, List<List<String>>>> = Backup.templateSheets()

    fun say(text: String) {
        if (text.isBlank()) return
        android.widget.Toast.makeText(getApplication(), text, android.widget.Toast.LENGTH_LONG).show()
    }

    fun refresh() {
        cars = repo.cars()
        dbRev++
    }

    fun addCar(v: CatalogCar, odometer: Int, label: String) {
        val now = System.currentTimeMillis()
        val id = repo.addCar(
            Car(
                catalogCarId = v.id,
                label = label,
                brandAr = v.brandAr,
                modelAr = v.modelAr,
                year = v.yearFrom,
                engineCc = v.engineCc,
                odometer = odometer,
                odometerAt = now,
                createdAt = now
            )
        )
        refresh()
        open(id)
        com.sayyanaty.app.notify.Reminders.scheduleOdometer(getApplication(), id)
    }

    fun addCustomCar(brandAr: String, modelAr: String, odometer: Int): Boolean {
        val brand = brandAr.trim()
        val model = modelAr.trim()
        if (brand.isBlank() || model.isBlank()) {
            fail("إضافة عربية", IllegalArgumentException("اكتب الماركة والموديل"))
            return false
        }
        val now = System.currentTimeMillis()
        val id = repo.addCar(
            Car(
                catalogCarId = "CUSTOM:" + (brand + "-" + model).replace(" ", "-"),
                label = "$brand $model",
                brandAr = brand,
                modelAr = model,
                year = 0,
                engineCc = 0,
                odometer = odometer,
                odometerAt = now,
                createdAt = now
            )
        )
        if (id <= 0L) {
            fail("إضافة عربية", IllegalStateException("القاعدة ما حفظتش العربية"))
            return false
        }
        refresh()
        open(id)
        com.sayyanaty.app.notify.Reminders.scheduleOdometer(getApplication(), id)
        return true
    }

    /** تعديل آخر تغيير مسجل على القطعة (نفس السجل، مش سجل جديد). */
    fun updateService(rec: ServiceRecord, date: String, odometer: Int, costPiastres: Long, notes: String): Boolean {
        if (Due.parse(date) == null) {
            fail("حفظ آخر تغيير", IllegalArgumentException("اختار التاريخ"))
            return false
        }
        return try {
            if (repo.updateService(rec.id, date, odometer, costPiastres, notes)) {
                refresh()
                say("اتحفظ")
                true
            } else {
                fail("حفظ آخر تغيير", IllegalStateException("القاعدة ما حفظتش التعديل"))
                false
            }
        } catch (e: Throwable) {
            fail("حفظ آخر تغيير", e)
            false
        }
    }

    /** أول مرة تفتح العربية: لسه ماختارش قطعها. */
    fun needsPartChoice(carId: Long): Boolean = repo.meta("parts_ok_$carId") == null

    fun setPartSelection(car: Car, keep: Set<String>) {
        for (p in catalog.planFor(car.catalogCarId)) {
            if (keep.contains(p.partId)) repo.showPart(car.id, p.partId) else repo.hidePart(car.id, p.partId)
        }
        repo.setMeta("parts_ok_${car.id}", "1")
        refresh()
    }

    var historyPartId: String? by mutableStateOf(null)
        private set

    fun openHistory(partId: String?) {
        historyPartId = partId
        screen = Screen.HISTORY
    }

    fun deleteCar(id: Long) {
        com.sayyanaty.app.notify.Reminders.cancelOdometer(getApplication(), id)
        repo.deleteCar(id)
        refresh()
        screen = Screen.GARAGE
    }

    fun setOdometer(id: Long, km: Int) {
        repo.setOdometer(id, km)
        refresh()
        // العداد اتغير: بنعيد ضبط الفحص اليومي وتذكير العداد عشان يتحسب على القراءة الجديدة.
        com.sayyanaty.app.notify.Reminders.schedule(getApplication())
        com.sayyanaty.app.notify.Reminders.scheduleOdometer(getApplication(), id)
    }

    fun recordService(car: Car, partId: String, odometer: Int, date: String, costPiastres: Long, notes: String): Boolean {
        if (Due.parse(date) == null) {
            fail("حفظ الصيانة", IllegalArgumentException("التاريخ مش مظبوط"))
            return false
        }
        return try {
            val id = repo.addService(
                ServiceRecord(
                    carId = car.id,
                    partId = partId,
                    date = date,
                    odometer = odometer,
                    costPiastres = costPiastres,
                    notes = notes,
                    createdAt = System.currentTimeMillis()
                )
            )
            val saved = if (id > 0L) repo.lastService(car.id, partId) else null
            if (id <= 0L || saved == null) {
                fail("حفظ الصيانة", IllegalStateException("القاعدة ما حفظتش الصف (id=$id)"))
                false
            } else {
                if (odometer > car.odometer) {
                    repo.setOdometer(car.id, odometer)
                    com.sayyanaty.app.notify.Reminders.scheduleOdometer(getApplication(), car.id)
                }
                refresh()
                say("اتحفظت الصيانة: ${Due.num(saved.odometer)} كم بتاريخ ${saved.date}")
                true
            }
        } catch (e: Throwable) {
            fail("حفظ الصيانة", e)
            false
        }
    }

    var odoRequest by mutableStateOf(false)
        private set

    /** العربية اللي التنبيه جاي عليها (0 = مش محدد). */
    var odoRequestCarId by mutableStateOf(0L)
        private set

    fun requestOdometer(carId: Long = 0L) {
        odoRequestCarId = carId
        odoRequest = true
    }

    fun takeOdoRequest(): Boolean {
        val v = odoRequest
        odoRequest = false
        return v
    }

    /** تذكير العداد لكل عربية: (يوم الأسبوع، الساعة، المدة بالأيام). الافتراضي جمعة 12 الظهر. */
    fun odoSettings(carId: Long): Triple<Int, Int, Int> {
        val ctx = getApplication<Application>()
        return Triple(
            com.sayyanaty.app.notify.Reminders.odoWeekday(ctx, carId),
            com.sayyanaty.app.notify.Reminders.odoHour(ctx, carId),
            com.sayyanaty.app.notify.Reminders.odoDays(ctx, carId)
        )
    }

    fun odoSettingsText(carId: Long): String {
        val (wd, hour, days) = odoSettings(carId)
        return "كل ${com.sayyanaty.app.notify.OdoSchedule.periodText(days)} — " +
            "${com.sayyanaty.app.notify.OdoSchedule.weekdayName(wd)} $hour:00"
    }

    fun setOdoSettings(carId: Long, weekday: Int, hour: Int, days: Int) {
        com.sayyanaty.app.notify.Reminders.setOdoSettings(getApplication(), carId, weekday, hour, days)
        say("اتحفظ تذكير العداد")
    }

    fun hidePart(car: Car, partId: String, name: String) {
        repo.hidePart(car.id, partId)
        refresh()
    }

    data class HiddenPart(val carId: Long, val carTitle: String, val partId: String, val name: String)

    fun hiddenList(): List<HiddenPart> {
        val out = ArrayList<HiddenPart>()
        for (car in repo.cars()) {
            val hidden = repo.hiddenParts(car.id)
            if (hidden.isEmpty()) continue
            val aliases = repo.partNames(car.id)
            val customs = repo.customParts(car.id)
            for (pid in hidden) {
                val name = if (pid.startsWith("CUSTOM:")) {
                    val id = pid.removePrefix("CUSTOM:").toLongOrNull()
                    customs.firstOrNull { it.id == id }?.name ?: "قطعة مضافة"
                } else {
                    catalog.part(pid)?.nameAr ?: pid
                }
                out.add(HiddenPart(car.id, car.title(), pid, aliases[pid] ?: name))
            }
        }
        return out
    }

    fun restorePart(carId: Long, partId: String) {
        repo.showPart(carId, partId)
        refresh()
    }

    fun renamePart(car: Car, partId: String, name: String) {
        if (name.isBlank()) return
        repo.setPartName(car.id, partId, name.trim())
        refresh()
    }

    fun brandEn(car: Car): String = catalog.car(car.catalogCarId)?.brandEn ?: ""

    fun partName(carId: Long, partId: String): String = partNames(carId)[partId] ?: partId

    fun addCustomPart(car: Car, name: String, intervalKm: Int?, intervalMonths: Int?) {
        if (name.isBlank()) return
        repo.addCustomPart(car.id, name.trim(), intervalKm, intervalMonths)
        refresh()
    }

    fun setBaseline(car: Car, partId: String, odometer: Int, date: String): Boolean {
        if (Due.parse(date) == null) {
            fail("حفظ آخر تغيير", IllegalArgumentException("اختار تاريخ آخر تغيير"))
            return false
        }
        if (odometer <= 0) {
            fail("حفظ آخر تغيير", IllegalArgumentException("اكتب قراءة العداد وقت آخر تغيير"))
            return false
        }
        if (odometer > car.odometer) {
            fail(
                "حفظ آخر تغيير",
                IllegalArgumentException(
                    "قراءة آخر تغيير (${Due.num(odometer)} كم) أكبر من قراءة العداد الحالية (${Due.num(car.odometer)} كم)"
                )
            )
            return false
        }
        return try {
            val id = repo.addService(
                ServiceRecord(
                    carId = car.id,
                    partId = partId,
                    date = date,
                    odometer = odometer,
                    costPiastres = 0,
                    notes = "آخر تغيير — إدخال العميل",
                    createdAt = System.currentTimeMillis()
                )
            )
            val saved = if (id > 0L) repo.lastService(car.id, partId) else null
            if (id <= 0L || saved == null) {
                fail("حفظ آخر تغيير", IllegalStateException("القاعدة ما حفظتش الصف (id=$id)"))
                false
            } else {
                refresh()
                say("اتحفظ آخر تغيير: ${Due.num(saved.odometer)} كم بتاريخ ${saved.date}")
                true
            }
        } catch (e: Throwable) {
            fail("حفظ آخر تغيير", e)
            false
        }
    }

    fun intervalFor(car: Car, partId: String): Pair<Int?, Int?> {
        repo.partIntervals(car.id)[partId]?.let { return it }
        val plan = catalog.planFor(car.catalogCarId).firstOrNull { it.partId == partId }
        if (plan != null) return plan.intervalKm to plan.intervalMonths
        if (partId.startsWith("CUSTOM:")) {
            val id = partId.removePrefix("CUSTOM:").toLongOrNull()
            repo.customParts(car.id).firstOrNull { it.id == id }?.let { return it.intervalKm to it.intervalMonths }
        }
        return null to null
    }

    fun thresholds(): Thresholds = repo.thresholds()

    fun setNearDays(days: Int): Boolean {
        if (days <= 0) {
            fail("التنبيه", IllegalArgumentException("اكتب عدد أيام أكبر من صفر"))
            return false
        }
        repo.setThresholds(days, null)
        refresh()
        say("هنبهك قبل $days يوم")
        return true
    }

    fun setNearKm(km: Int): Boolean {
        if (km <= 0) {
            fail("التنبيه", IllegalArgumentException("اكتب عدد كيلومترات أكبر من صفر"))
            return false
        }
        repo.setThresholds(null, km)
        refresh()
        say("هنبهك قبل ${Due.num(km)} كم")
        return true
    }

    fun setPartInterval(car: Car, partId: String, km: Int?, months: Int?): Boolean {
        if ((km ?: 0) <= 0 && (months ?: 0) <= 0) {
            fail("تعديل الفترة", IllegalArgumentException("اكتب فترة بالكيلومتر أو بالشهور"))
            return false
        }
        return try {
            repo.setPartInterval(car.id, partId, km, months)
            refresh()
            say("اتحفظت الفترة")
            true
        } catch (e: Throwable) {
            fail("تعديل الفترة", e)
            false
        }
    }

    // ---------------- تصدير / استيراد Excel (نفس دوال Backup اللي بتتست على JVM) ----------------

    fun exportSheets(): List<Pair<String, List<List<String>>>> {
        val sheets = ArrayList<Pair<String, List<List<String>>>>()
        sheets.add(
            Backup.SETTINGS to Backup.settingsRows(
                mapOf("catalog_version" to catalog.version.toString())
            )
        )
        for (car in cars) {
            val parts = statuses(car).map { (part, st) ->
                val iv = intervalFor(car, part.id)
                Backup.PartRow(
                    partId = part.id,
                    name = part.nameAr,
                    intervalKm = iv.first,
                    intervalMonths = iv.second,
                    lastDate = if (st.hasHistory) st.baseDate else "",
                    lastOdometer = if (st.hasHistory) st.baseOdometer else null,
                    pct = st.kmPct,
                    remainingKm = st.remainingKm,
                    remainingDays = st.remainingDays,
                    confidence = st.confidence,
                    notes = st.notes
                )
            }
            val services = repo.services(car.id).map {
                Backup.ServiceRow(it.partId, partName(car.id, it.partId), it.date, it.odometer, it.costPiastres, it.notes)
            }
            val sheet = Backup.CarSheet(
                catalogCarId = car.catalogCarId,
                brandAr = car.brandAr,
                modelAr = car.modelAr,
                year = car.year,
                engineCc = car.engineCc,
                odometer = car.odometer,
                label = car.label,
                parts = parts,
                hidden = repo.hiddenParts(car.id).toList(),
                services = services
            )
            sheets.add(Backup.carSheet(sheet))
        }
        return sheets
    }

    data class ImportCheck(
        val ok: Boolean,
        val message: String,
        val cars: Int,
        val parts: Int,
        val services: Int,
        val replace: Int
    )

    fun checkImport(sheets: List<Pair<String, List<List<String>>>>): ImportCheck {
        val parsed = Backup.parse(sheets)
        if (!parsed.isBackup) {
            return ImportCheck(false, "الملف مش نسخة احتياطية من صياناتي (مفيش فيه ورقة بيانات عربية)", 0, 0, 0, 0)
        }
        val replace = parsed.cars.count { c -> ImportMatch.indexToReplace(cars, c.catalogCarId, c.label) >= 0 }
        val msg = if (replace > 0) {
            "فيه $replace عربية موجودة عندك بالفعل وهتتبدل بياناتها باللي في الملف."
        } else {
            "مفيش تعارض — البيانات هتتضاف جديدة."
        }
        return ImportCheck(true, msg, parsed.cars.size, parsed.partCount, parsed.serviceCount, replace)
    }

    fun applyImport(sheets: List<Pair<String, List<List<String>>>>): Boolean {
        val parsed = Backup.parse(sheets)
        if (!parsed.isBackup) {
            fail("استيراد البيانات", IllegalArgumentException("الملف مش نسخة احتياطية من صياناتي"))
            return false
        }
        return try {
            var firstCarId = 0L
            var servicesIn = 0
            for (cs in parsed.cars) {
                // بيمسح بس عربية بنفس كود الكتالوج (وبنفس الاسم لو فيه أكتر من واحدة).
                // عربية بكود تاني بتتضاف جديدة — الاستيراد مش بيمسح الجراج.
                val existingIdx = ImportMatch.indexToReplace(cars, cs.catalogCarId, cs.label)
                if (existingIdx >= 0) repo.deleteCar(cars[existingIdx].id)
                val now = System.currentTimeMillis()
                val label = cs.label.ifBlank { cs.brandAr + " " + cs.modelAr }
                val newId = repo.addCar(
                    Car(
                        catalogCarId = cs.catalogCarId,
                        label = label,
                        brandAr = cs.brandAr,
                        modelAr = cs.modelAr,
                        year = cs.year,
                        engineCc = cs.engineCc,
                        odometer = cs.odometer,
                        odometerAt = now,
                        createdAt = now
                    )
                )
                if (newId <= 0L) {
                    fail("استيراد البيانات", IllegalStateException("ما قدرتش أضيف العربية"))
                    return false
                }
                if (firstCarId == 0L) firstCarId = newId
                com.sayyanaty.app.notify.Reminders.scheduleOdometer(getApplication(), newId)
                val pidMap = HashMap<String, String>()
                for (p in cs.parts) {
                    if (p.partId.startsWith("CUSTOM:")) {
                        val customId = repo.addCustomPart(newId, p.name.ifBlank { p.partId.removePrefix("CUSTOM:") }, p.intervalKm, p.intervalMonths)
                        if (customId > 0L) pidMap[p.partId] = "CUSTOM:" + customId
                    } else if (p.intervalKm != null || p.intervalMonths != null) {
                        repo.setPartInterval(newId, p.partId, p.intervalKm, p.intervalMonths)
                    }
                }
                for (h in cs.hidden) repo.hidePart(newId, pidMap[h] ?: h)
                for (s in cs.services) {
                    repo.addService(
                        ServiceRecord(
                            carId = newId,
                            partId = pidMap[s.partId] ?: s.partId,
                            date = s.date,
                            odometer = s.odometer,
                            costPiastres = s.costPiastres,
                            notes = s.notes,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    servicesIn++
                }
            }
            // تذكير العداد بقى إعداد لكل عربية، فمش بنستورد إعداد قديم عام.
            refresh()
            if (firstCarId != 0L) open(firstCarId)
            say("ات restoreت ${parsed.cars.size} عربية و$servicesIn صيانة")
            true
        } catch (e: Throwable) {
            fail("استيراد البيانات", e)
            false
        }
    }

    fun services(carId: Long): List<ServiceRecord> = repo.services(carId)

    fun lastService(carId: Long, partId: String): ServiceRecord? = repo.lastService(carId, partId)

    // الشاشات بتقرا الحالة في كل recomposition، وقراءة القاعدة على الـmain thread هي أغلى حاجة
    // في بناء الشاشة. الكاش بيتفضّى مع كل كتابة (dbRev)، فمفيش داتا قديمة.
    private var cacheRev = -1
    private val statusCache = HashMap<Long, List<Pair<Part, Due.Status>>>()
    private val nameCache = HashMap<Long, Map<String, String>>()

    private fun syncCache() {
        if (cacheRev != dbRev) {
            cacheRev = dbRev
            statusCache.clear()
            nameCache.clear()
        }
    }

    /** أسماء القطع لعربية واحدة: اسم الكتالوج + القطع المضافة. استعلام واحد ومرة واحدة. */
    fun partNames(carId: Long): Map<String, String> {
        syncCache()
        nameCache[carId]?.let { return it }
        val m = HashMap<String, String>(catalog.parts.size + 8)
        for (p in catalog.parts) m[p.id] = p.nameAr
        for (cp in repo.customParts(carId)) m["CUSTOM:" + cp.id] = cp.name
        nameCache[carId] = m
        return m
    }

    fun statuses(car: Car): List<Pair<Part, Due.Status>> {
        syncCache()
        statusCache[car.id]?.let { return it }
        val out = Statuses.build(
            plan = catalog.planFor(car.catalogCarId),
            catalogPart = { catalog.part(it) },
            hidden = repo.hiddenParts(car.id),
            aliases = repo.partNames(car.id),
            overrides = repo.partIntervals(car.id),
            lastByPart = repo.lastServices(car.id),
            customParts = repo.customParts(car.id),
            odometer = car.odometer,
            today = Due.today(),
            thresholds = repo.thresholds()
        )
        val sorted = out.sortedWith(
            compareBy(
                { Due.rank(it.second.state) },
                { -(it.second.kmPct ?: -1) },
                { it.first.id }
            )
        )
        statusCache[car.id] = sorted
        return sorted
    }

    fun importCatalog(uri: Uri): Boolean {
        val cat = CatalogStore.importFile(getApplication(), uri)
        return if (cat != null) {
            catalog = cat
            refresh()
            true
        } else {
            false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: AppViewModel) {
    BackHandler(enabled = vm.screen != Screen.GARAGE) { vm.back() }
    Column(Modifier.fillMaxSize()) {
        // شريط تحديث اختياري: بيظهر بس لما يكون فيه نسخة أحدث، والمستخدم هو اللي يقرر.
        vm.updateRelease?.let { rel ->
            Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (vm.updateBusy) vm.updateNote.ifBlank { "بنزّل النسخة الجديدة…" }
                        else "فيه نسخة جديدة ${rel.version} — دوس تحديث",
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (!vm.updateBusy) {
                        TextButton(onClick = { vm.startUpdate() }) { Text("تحديث") }
                        TextButton(onClick = { vm.dismissUpdate() }) { Text("لاحقًا") }
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            when (vm.screen) {
                Screen.GARAGE -> GarageScreen(vm)
                Screen.CAR -> CarScreen(vm)
                Screen.ADD -> AddCarScreen(vm)
                Screen.HISTORY -> HistoryScreen(vm)
                Screen.SETTINGS -> SettingsScreen(vm)
                Screen.ABOUT -> AboutScreen(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Bar(title: String, vm: AppViewModel, action: String? = null, onAction: () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold) },
        navigationIcon = {
            if (vm.screen != Screen.GARAGE) {
                TextButton(onClick = { vm.back() }) { Text("رجوع") }
            }
        },
        actions = {
            if (action != null) TextButton(onClick = onAction) { Text(action) }
            if (vm.screen != Screen.SETTINGS && vm.screen != Screen.ABOUT) {
                TextButton(onClick = { vm.go(Screen.SETTINGS) }) {
                    Text("⚙", fontSize = 22.sp, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimary
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(vm: AppViewModel) {
    val gCtx = androidx.compose.ui.platform.LocalContext.current
    var gPending by remember { mutableStateOf<List<Pair<String, List<List<String>>>>?>(null) }
    var gCheck by remember { mutableStateOf<AppViewModel.ImportCheck?>(null) }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val sheets = gCtx.contentResolver.openInputStream(uri)?.use { Xlsx.readSheets(it) } ?: emptyList()
                val c = vm.checkImport(sheets)
                if (c.ok) {
                    gPending = sheets
                    gCheck = c
                } else {
                    vm.say(c.message)
                }
            } catch (e: Throwable) {
                val msg = "فشل قراءة الملف: ${e.message ?: e.javaClass.simpleName}"
                vm.say(msg)
            }
        }
    }
    gCheck?.let { chk ->
        AlertDialog(
            onDismissRequest = { gCheck = null; gPending = null },
            title = { Text("استيراد نسخة قديمة") },
            text = {
                Column {
                    Text("العربيات: ${chk.cars}", fontSize = 14.sp)
                    Text("القطع: ${chk.parts}", fontSize = 14.sp)
                    Text("سجل الصيانات: ${chk.services}", fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(chk.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val s = gPending
                    gCheck = null
                    gPending = null
                    if (s != null) vm.applyImport(s)
                }) { Text("استورد") }
            },
            dismissButton = { TextButton(onClick = { gCheck = null; gPending = null }) { Text("إلغاء") } }
        )
    }
    Scaffold(
        topBar = { Bar("صياناتي", vm, "الإعدادات") { vm.go(Screen.SETTINGS) } },

    ) { pad ->
        androidx.compose.runtime.LaunchedEffect(vm.odoRequest) {
            if (vm.odoRequest) {
                val want = vm.odoRequestCarId
                val id = if (want != 0L && vm.cars.any { it.id == want }) want else vm.cars.firstOrNull()?.id
                if (id != null) vm.open(id)
            }
        }
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (vm.cars.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("مفيش عربية متسجلة", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        Spacer(Modifier.height(16.dp))
                        PrimaryButton("+ إضافة عربية") { vm.go(Screen.ADD) }
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("استورد جدول صيانات") { importPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*")) }
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { PrimaryButton("+ إضافة عربية") { vm.go(Screen.ADD) } }
                    items(vm.cars, key = { it.id }) { car -> CarCard(vm, car) }
                }
            }
        }
    }
}

@Composable
private fun CarCard(vm: AppViewModel, car: Car) {
    val statuses = remember(vm.dbRev, vm.catalog.version, car.id) { vm.statuses(car) }
    val urgent = statuses.filter { it.second.state != Due.FAR }.take(3)
    Card(
        Modifier.fillMaxWidth().clickable { vm.open(car.id) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(car.brandAr, vm.brandEn(car), 32.dp)
                Spacer(Modifier.width(10.dp))
                Text(car.title(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text("العداد: ${Due.num(car.odometer)} كم", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            if (urgent.isEmpty()) {
                Text("كل حاجة تمام", color = StateStyle.color(Due.FAR))
            } else {
                for ((part, st) in urgent) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(part.nameAr, Modifier.width(140.dp), fontSize = 14.sp)
                        Text(
                            Due.pctText(st),
                            color = StateStyle.color(st.state),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarScreen(vm: AppViewModel) {
    val car = vm.car()
    if (car == null) {
        vm.go(Screen.GARAGE)
        return
    }
    var editOdo by remember { mutableStateOf(vm.takeOdoRequest()) }
    var recordPart by remember { mutableStateOf<Part?>(null) }
    var dataPart by remember { mutableStateOf<Part?>(null) }
    var addPart by remember { mutableStateOf(false) }
    var confirmDeleteCar by remember { mutableStateOf(false) }
    var renamePart by remember { mutableStateOf<Part?>(null) }
    var deletePart by remember { mutableStateOf<Part?>(null) }
    var intervalPart by remember { mutableStateOf<Part?>(null) }
    var chooseParts by remember(car.id, vm.dbRev) { mutableStateOf(vm.needsPartChoice(car.id)) }
    val statuses = remember(vm.dbRev, vm.catalog.version, car.id) { vm.statuses(car) }

    val scrollBehavior = androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        rememberTopAppBarState()
    )

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(car.title(), fontWeight = FontWeight.Bold)
                        Text("${Due.num(car.odometer)} كم", fontSize = 13.sp)
                    }
                },
                navigationIcon = {
                    TextButton(onClick = { vm.back() }) { Text("رجوع") }
                },
                actions = {
                    TextButton(onClick = { vm.openHistory(null) }) { Text("السجل") }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { menu = true }) { Text("⋮", fontSize = 20.sp) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("تعديل العداد") },
                                onClick = { menu = false; editOdo = true }
                            )
                            DropdownMenuItem(
                                text = { Text("حذف العربية", color = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmDeleteCar = true }
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                // لازم scrolledContainerColor كمان: من غيرها Material3 بتحوّل لون البار لسطح فاتح
                // أول ما تسكرول والنص بيفضل أبيض، فيطلع باهت ومش مقروء. البار هنا صريح في الحالتين.
                colors = androidx.compose.material3.TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    scrolledContainerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text("إضافة قطعة") },
                icon = { Text("+", fontSize = 20.sp) },
                onClick = { addPart = true }
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(statuses, key = { it.first.id }) { (part, st) ->
                PartRow(
                    part = part,
                    st = st,
                    onOpen = { dataPart = part },
                    onRecord = { vm.lastPartName = part.nameAr; recordPart = part },
                    onRename = { renamePart = part },
                    onInterval = { intervalPart = part },
                    onDelete = { deletePart = part }
                )
            }
        }
    }

    if (chooseParts) {
        PartChooserDialog(vm, car) { chooseParts = false }
    }

    if (editOdo) {
        NumberDialog(
            title = "قراءة العداد",
            label = "الكيلومترات",
            initial = car.odometer.toString(),
            onDismiss = { editOdo = false },
            onSave = { km ->
                vm.setOdometer(car.id, km)
                editOdo = false
            }
        )
    }

    recordPart?.let { part ->
        RecordDialog(vm = vm, car = car, part = part, onDismiss = { recordPart = null })
    }

    dataPart?.let { part ->
        PartDataDialog(vm = vm, car = car, part = part, onDismiss = { dataPart = null })
    }

    if (addPart) {
        AddPartDialog(vm, car, onDismiss = { addPart = false })
    }

    if (confirmDeleteCar) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCar = false },
            title = { Text("حذف العربية؟") },
            text = { Text("هتتشال «${car.title()}» وكل سجلها. مفيش رجوع.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteCar = false
                    vm.deleteCar(car.id)
                }) { Text("احذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteCar = false }) { Text("إلغاء") } }
        )
    }

    deletePart?.let { part ->
        AlertDialog(
            onDismissRequest = { deletePart = null },
            title = { Text("حذف ${part.nameAr}؟") },
            text = { Text("هتتشال من القايمة. مفيش رجوع.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.hidePart(car, part.id, part.nameAr)
                    deletePart = null
                }) { Text("احذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletePart = null }) { Text("إلغاء") } }
        )
    }

    intervalPart?.let { part ->
        val cur = vm.intervalFor(car, part.id)
        IntervalDialog(
            title = "فترة ${part.nameAr}",
            km0 = cur.first?.toString() ?: "",
            months0 = cur.second?.toString() ?: "",
            onDismiss = { intervalPart = null },
            onSave = { km, months ->
                if (vm.setPartInterval(car, part.id, km, months)) intervalPart = null
            }
        )
    }

    renamePart?.let { part ->
        TextDialog(
            title = "اسم القطعة",
            label = "الاسم",
            initial = part.nameAr,
            onDismiss = { renamePart = null },
            onSave = { name ->
                vm.renamePart(car, part.id, name)
                renamePart = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartRow(
    part: Part,
    st: Due.Status,
    onOpen: () -> Unit,
    onRecord: () -> Unit,
    onRename: () -> Unit,
    onInterval: () -> Unit,
    onDelete: () -> Unit
) {
    // الشريط والنسبة بلون الكيلومترات، والأيام ليها لونها لوحدها (قاعدة العميل: الشريط كيلومترات بس).
    val kmColor = StateStyle.color(st.kmState ?: st.state)
    val daysColor = when (st.daysState) {
        Due.PASSED -> StateStyle.color(Due.PASSED)
        Due.NEAR -> StateStyle.color(Due.NEAR)
        Due.MID -> StateStyle.color(Due.MID)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(Modifier.padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(part.nameAr, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Box(
                    Modifier
                        .background(kmColor.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    // القطعة اللي مش متسجل لها تغيير ماتبانش كأنها لسه متغيرة.
                    Text(
                        if (st.hasHistory) Due.pctText(st) else "مش متسجل",
                        color = if (st.hasHistory) kmColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            val frac = ((st.kmPct ?: 0).coerceIn(0, 100)) / 100f
            LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = kmColor,
                trackColor = kmColor.copy(alpha = 0.15f)
            )
            Spacer(Modifier.height(14.dp))
            if (st.hasHistory) {
                Text("آخر تغيير: ${Due.num(st.baseOdometer)} كم — ${Due.dmy(st.baseDate)}", fontSize = 14.sp)
            } else {
                Text("آخر تغيير مش متسجل", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            st.dueKm?.let {
                Spacer(Modifier.height(4.dp))
                Text("تتغير عند ${Due.num(it)} كم", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val kmText = Due.kmLine(st)
            val daysText = Due.daysLine(st)
            if (kmText.isNotBlank() || daysText.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (kmText.isNotBlank()) {
                        Text(kmText, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = kmColor)
                    }
                    if (kmText.isNotBlank() && daysText.isNotBlank()) {
                        Text(" · ", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    if (daysText.isNotBlank()) {
                        Text(daysText, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = daysColor)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("آخر تغيير", Modifier.weight(1f)) { onOpen() }
                PrimaryButton("سجل صيانة", true, Modifier.weight(1f)) { onRecord() }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onInterval) { Text("الفترة", fontSize = 13.sp) }
                TextButton(onClick = onRename) { Text("الاسم", fontSize = 13.sp) }
                TextButton(onClick = onDelete) {
                    Text("حذف", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun NumberDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { ch -> ch.isDigit() } },
                label = { Text(label) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                PrimaryButton("حفظ", enabled = text.toIntOrNull() != null) {
                    text.toIntOrNull()?.let { onSave(it) }
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("إلغاء") { onDismiss() }
            }
        },
        dismissButton = {}
    )
}

@Composable
private fun PartDataDialog(vm: AppViewModel, car: Car, part: Part, onDismiss: () -> Unit) {
    val rec = remember(vm.dbRev, part.id) { vm.lastService(car.id, part.id) }
    var km by remember { mutableStateOf(rec?.odometer?.toString() ?: "") }
    var date by remember { mutableStateOf(rec?.date ?: "") }
    var cost by remember {
        mutableStateOf(
            if ((rec?.costPiastres ?: 0L) > 0L) {
                val g = rec!!.costPiastres / 100.0
                if (g % 1.0 == 0.0) g.toLong().toString() else String.format(java.util.Locale.US, "%.2f", g)
            } else ""
        )
    }
    var notes by remember { mutableStateOf(rec?.notes ?: "") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val canSave = km.toIntOrNull() != null && Due.parse(date) != null

    fun openCalendar() {
        val d = Due.parse(date) ?: Due.parse(Due.today())!!
        android.app.DatePickerDialog(
            ctx,
            { _, y, m, dd -> date = String.format("%04d-%02d-%02d", y, m + 1, dd) },
            d[0], d[1] - 1, d[2]
        ).show()
    }

    fun save() {
        val k = km.toIntOrNull() ?: return
        if (Due.parse(date) == null) return
        val cents = ((cost.toDoubleOrNull() ?: 0.0) * 100).toLong()
        val ok = if (rec != null) vm.updateService(rec, date, k, cents, notes)
        else vm.recordService(car, part.id, k, date, cents, notes)
        if (ok) onDismiss()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(part.nameAr, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                }
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
                ) {
                    OutlinedTextField(
                        value = km,
                        onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                        label = { Text("قراءة العداد") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("التاريخ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    androidx.compose.material3.OutlinedCard(
                        onClick = { openCalendar() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (date.isBlank()) "اختار التاريخ" else date,
                                Modifier.weight(1f),
                                fontSize = 16.sp,
                                color = if (date.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                            Text("📅", fontSize = 18.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { cost = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("التكلفة (جنيه)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("ملاحظات") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton("حفظ", enabled = canSave) { save() }
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("سجل القطعة") {
                        onDismiss()
                        vm.openHistory(part.id)
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun IntervalDialog(
    title: String,
    km0: String,
    months0: String,
    onDismiss: () -> Unit,
    onSave: (Int?, Int?) -> Unit
) {
    var km by remember { mutableStateOf(km0) }
    var months by remember { mutableStateOf(months0) }
    val canSave = (km.toIntOrNull() ?: 0) > 0 || (months.toIntOrNull() ?: 0) > 0
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text("الفترة اللي بتتغير بعدها القطعة. تقدر تحدد بالكيلومتر أو بالشهور أو الاتنين.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = km,
                        onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                        label = { Text("الفترة بالكيلومتر") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = months,
                        onValueChange = { months = it.filter { ch -> ch.isDigit() } },
                        label = { Text("الفترة بالشهور") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("حفظ", enabled = canSave) {
                        onSave(km.toIntOrNull(), months.toIntOrNull())
                    }
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("إلغاء") { onDismiss() }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TextDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                PrimaryButton("حفظ", enabled = text.isNotBlank()) { onSave(text) }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("إلغاء") { onDismiss() }
            }
        },
        dismissButton = {}
    )
}

@Composable
private fun RecordDialog(vm: AppViewModel, car: Car, part: Part, onDismiss: () -> Unit) {
    var km by remember { mutableStateOf(car.odometer.toString()) }
    var date by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val plan = vm.catalog.planFor(car.catalogCarId).firstOrNull { it.partId == part.id }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val canSave = km.toIntOrNull() != null && Due.parse(date) != null

    fun save() {
        val k = km.toIntOrNull() ?: return
        if (Due.parse(date) == null) return
        val cents = ((cost.toDoubleOrNull() ?: 0.0) * 100).toLong()
        if (vm.recordService(car, part.id, k, date, cents, notes)) onDismiss()
    }

    fun openCalendar() {
        val d = Due.parse(date) ?: Due.parse(Due.today())!!
        android.app.DatePickerDialog(
            ctx,
            { _, y, m, dd -> date = String.format("%04d-%02d-%02d", y, m + 1, dd) },
            d[0], d[1] - 1, d[2]
        ).show()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "سجّل صيانة: ${part.nameAr}",
                        Modifier.weight(1f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                    TextButton(onClick = { if (canSave) save() }, enabled = canSave) {
                        Text("حفظ", fontWeight = FontWeight.Bold, color = if (canSave) MaterialTheme.colorScheme.primary else Color.Gray)
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    OutlinedTextField(
                        value = km,
                        onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                        label = { Text("قراءة العداد عند التغيير") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.fillMaxWidth()) {
                        Text("التاريخ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline).let { bs ->
                            androidx.compose.material3.OutlinedCard(
                                onClick = { openCalendar() },
                                shape = RoundedCornerShape(4.dp),
                                border = bs,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (date.isBlank()) "اختار التاريخ" else date,
                                        Modifier.weight(1f),
                                        fontSize = 16.sp,
                                        color = if (date.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text("📅", fontSize = 18.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { cost = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("التكلفة (اختياري)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("ملاحظات (اختياري)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    val preview = if (Due.parse(date) == null) null else plan?.let {
                        val st = Due.compute(it, km.toIntOrNull() ?: car.odometer, date, km.toIntOrNull() ?: car.odometer, date)
                        "الميعاد الجاي: ${st.dueKm?.let { k -> Due.num(k) + " كم" } ?: ""} ${st.dueDate ?: ""}"
                    }
                    if (preview != null) {
                        Text(preview, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("حفظ الصيانة", enabled = canSave) { save() }
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("إلغاء") { onDismiss() }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCarScreen(vm: AppViewModel) {
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var variant by remember { mutableStateOf<CatalogCar?>(null) }
    var typedModel by remember { mutableStateOf("") }
    var typedBrand by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf(false) }

    val catalogModels = remember(brand) { if (brand.isBlank()) emptyList() else vm.catalog.models(brand) }
    val showTyped = custom || brand == Brands.OTHER || (brand.isNotBlank() && catalogModels.isEmpty())

    Scaffold(topBar = { Bar("ضيف عربيتك", vm) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            when {
                brand.isBlank() -> {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("دوّر على الماركة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    val list = if (query.isBlank()) Brands.picker
                    else Brands.picker.filter { it.contains(query.trim()) } + if (query.isNotBlank() && Brands.OTHER.contains(query.trim())) listOf(Brands.OTHER) else emptyList()
                    for (b in list.distinct()) {
                        PickRow(b) {
                            brand = b
                            custom = b == Brands.OTHER
                        }
                    }
                }

                showTyped -> {
                    Text(if (brand == Brands.OTHER) "عربيتك" else brand, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(14.dp))
                    if (brand == Brands.OTHER) {
                        OutlinedTextField(
                            value = typedBrand,
                            onValueChange = { typedBrand = it },
                            label = { Text("الماركة") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    OutlinedTextField(
                        value = typedModel,
                        onValueChange = { typedModel = it },
                        label = { Text("الموديل") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = km,
                        onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                        label = { Text("قراءة العداد (كم)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(20.dp))
                    val b = if (brand == Brands.OTHER) typedBrand.trim() else brand
                    val m = typedModel.trim()
                    PrimaryButton("تم — ضيف العربية", enabled = b.isNotBlank() && m.isNotBlank() && km.toIntOrNull() != null) {
                        val k = km.toIntOrNull()
                        if (k != null) vm.addCustomCar(b, m, k)
                    }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("رجوع") {
                        brand = ""
                        custom = false
                        typedBrand = ""
                        typedModel = ""
                    }
                }

                variant == null && model.isBlank() -> {
                    Text("الماركة: $brand", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(14.dp))
                    for (m in catalogModels) {
                        PickRow(m) { model = m }
                    }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("عربيتي مش في القايمة") { custom = true }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { brand = "" }) { Text("غيّر الماركة") }
                }

                variant == null -> {
                    Text("$brand $model", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(14.dp))
                    for (v in vm.catalog.variants(brand, model)) {
                        PickRow(v.sub()) { variant = v }
                    }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { model = "" }) { Text("غيّر الموديل") }
                }

                else -> {
                    val v = variant!!
                    Text("${v.title()} — ${v.sub()}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = km,
                        onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                        label = { Text("قراءة العداد (كم)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(20.dp))
                    PrimaryButton("تم — ضيف العربية", enabled = km.toIntOrNull() != null) {
                        val k = km.toIntOrNull()
                        if (k != null) vm.addCar(v, k, "")
                    }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("رجوع") { variant = null }
                }
            }
        }
    }
}

private fun brandDrawable(en: String): Int = when (en.lowercase()) {
    "nissan" -> R.drawable.logo_nissan
    "hyundai" -> R.drawable.logo_hyundai
    "chevrolet" -> R.drawable.logo_chevrolet
    "mg" -> R.drawable.logo_mg
    "kia" -> R.drawable.logo_kia
    "toyota" -> R.drawable.logo_toyota
    "mitsubishi" -> R.drawable.logo_mitsubishi
    "skoda" -> R.drawable.logo_skoda
    "renault" -> R.drawable.logo_renault
    else -> 0
}

private fun brandColor(en: String): Color = when (en.lowercase()) {
    "chery" -> Color(0xFFB0122B)
    "soueast" -> Color(0xFF1B4F9C)
    "jetour" -> Color(0xFF123B6D)
    "byd" -> Color(0xFF0B3D91)
    else -> Color(0xFF0F3D3E)
}

@Composable
fun BrandLogo(brandAr: String, brandEn: String, size: Dp = 30.dp) {
    val id = brandDrawable(brandEn)
    if (id != 0) {
        Image(
            painter = painterResource(id),
            contentDescription = "لوجو $brandAr",
            modifier = Modifier.size(size)
        )
    } else {
        Box(
            Modifier.size(size).clip(CircleShape).background(brandColor(brandEn)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                brandEn.take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.45f).sp
            )
        }
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth().height(52.dp)
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth().height(52.dp)
    ) { Text(text, fontSize = 16.sp) }
}

@Composable
private fun PickRow(text: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClick = onClick)) {
        Text(text, Modifier.padding(14.dp), fontSize = 16.sp)
    }
}

@Composable
private fun AddPartDialog(vm: AppViewModel, car: Car, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة قطعة") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم القطعة") },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = km,
                    onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                    label = { Text("الفترة بالكيلومتر (اختياري)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = months,
                    onValueChange = { months = it.filter { ch -> ch.isDigit() } },
                    label = { Text("الفترة بالشهور (اختياري)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                PrimaryButton(
                    "أضف القطعة",
                    enabled = name.isNotBlank() && (km.toIntOrNull() != null || months.toIntOrNull() != null)
                ) {
                    vm.addCustomPart(car, name, km.toIntOrNull(), months.toIntOrNull())
                    onDismiss()
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("إلغاء") { onDismiss() }
            }
        },
        dismissButton = {}
    )
}

/**
 * بيانات التواصل. فاضية لحد ما أحمد يأكدها بنفسه، والشاشة بتقول إنها مستنية التأكيد
 * بدل ما تحط بيانات من عندنا.
 */
object Contact {
    const val SITE = "https://tawfikoffice.pages.dev"
    const val REPO = "https://github.com/tefaalexandria/sayyanaty"
    const val NAME = "أحمد توفيق"
    const val EMAIL = "ebnalex@gmail.com"
    const val PHONE = "01270180195"
    const val PHONE_INTL = "+201270180195"
}

/** بيفتح لينك برّه التطبيق؛ بيرجع false لو مفيش تطبيق يفتحه. */
internal fun openUrl(ctx: android.content.Context, url: String): Boolean = try {
    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    true
} catch (e: Throwable) {
    false
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val versionName = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    } catch (e: Throwable) {
        ""
    }

    fun open(url: String) {
        if (!openUrl(ctx, url)) vm.say("مفيش تطبيق بيفتح اللينك ده")
    }

    Scaffold(topBar = { Bar("عن التطبيق", vm) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)
        ) {
            // اللوجو وفوقه/تحته اسم التطبيق ورقم الإصدار
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // اللوجو بيتقرا كصورة نقطية، مش painterResource على أيقونة التطبيق:
                    // الأيقونة التكيّفية (adaptive-icon XML) بتكسر painterResource على أندرويد 8+
                    // وده كان سبب كراش شاشة «عن التطبيق» في 1.6.0.
                    val logo: android.graphics.Bitmap? = remember {
                        runCatching {
                            android.graphics.BitmapFactory.decodeResource(
                                ctx.resources,
                                com.sayyanaty.app.R.mipmap.ic_launcher_foreground
                            )
                        }.getOrNull()
                    }
                    if (logo != null) {
                        androidx.compose.foundation.Image(
                            bitmap = logo.asImageBitmap(),
                            contentDescription = "صياناتي",
                            modifier = Modifier.size(110.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("صياناتي", fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "الإصدار $versionName",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    AboutRow("تصميم", "المحاسب القانوني أحمد توفيق")
                    AboutSeparator()
                    AboutRow("المكان", "الإسكندرية")
                    AboutSeparator()
                    AboutRow("موبايل", Contact.PHONE)
                    AboutSeparator()
                    AboutRow("الإيميل", Contact.EMAIL)
                    AboutSeparator()
                    AboutRow("GitHub", "tefaalexandria/sayyanaty") { open(Contact.REPO) }
                }
            }

            Spacer(Modifier.height(12.dp))

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("التحديث", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "التطبيق بيتأكد من التحديثات لوحده مرة كل نص ساعة، ومش بيعمل أي حاجة تانية على الإنترنت. باقي الشاشات بتشتغل من غير نت.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("ابحث عن تحديث") { vm.checkUpdate(manual = true) }
                    Spacer(Modifier.height(8.dp))
                    val rel = vm.updateRelease
                    Text(
                        when {
                            vm.updateBusy -> vm.updateNote.ifBlank { "بنزّل النسخة الجديدة…" }
                            rel != null -> "فيه نسخة جديدة ${rel.version} — دوس تحديث في الشريط اللي فوق"
                            else -> "إنت على آخر إصدار."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "فترات الصيانة تقديرية.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier
        )
    }
}

@Composable
private fun AboutSeparator() {
    Box(
        Modifier.fillMaxWidth().height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: AppViewModel) {
    val car = vm.car()
    val partId = vm.historyPartId
    val title = if (partId != null && car != null) vm.partName(car.id, partId) else "سجل الصيانة"
    Scaffold(topBar = { Bar(title, vm) }) { pad ->
        val list = remember(vm.dbRev, car?.id, partId) {
            (car?.let { vm.services(it.id) } ?: emptyList()).filter { partId == null || it.partId == partId }
        }
        // خريطة الأسماء بتتبني مرة واحدة؛ قبل كده كل صف كان بيسأل القاعدة عن اسم القطعة.
        val names = remember(vm.dbRev, car?.id) { car?.let { vm.partNames(it.id) } ?: emptyMap() }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("مفيش صيانات مسجلة")
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(list, key = { it.id }) { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(names[s.partId] ?: s.partId, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("${Due.dmy(s.date)} · ${Due.num(s.odometer)} كم", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.costPiastres > 0) Text("${Due.num((s.costPiastres / 100).toInt())} جنيه", fontSize = 14.sp)
                        if (s.notes.isNotBlank()) Text(s.notes, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PartChooserDialog(vm: AppViewModel, car: Car, onDone: () -> Unit) {
    val plan = remember(car.catalogCarId, vm.catalog.version) { vm.catalog.planFor(car.catalogCarId) }
    val planNames = remember(plan) { plan.associate { it.partId to (vm.catalog.part(it.partId)?.nameAr ?: it.partId) } }
    var selected by remember { mutableStateOf(plan.map { it.partId }.toSet()) }
    Dialog(onDismissRequest = {}) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("قطع ${car.title()}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("الكل", Modifier.weight(1f)) { selected = plan.map { it.partId }.toSet() }
                    SecondaryButton("مفيش", Modifier.weight(1f)) { selected = emptySet() }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(plan, key = { it.partId }) { p ->
                        val name = planNames[p.partId] ?: p.partId
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    selected = if (selected.contains(p.partId)) selected - p.partId else selected + p.partId
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = selected.contains(p.partId),
                                onCheckedChange = { on ->
                                    selected = if (on) selected + p.partId else selected - p.partId
                                }
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(name, fontSize = 15.sp)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton("تمام") {
                    vm.setPartSelection(car, selected)
                    onDone()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    var pickCarForExport by remember { mutableStateOf(false) }
    var odoEdit by remember { mutableStateOf<Car?>(null) }
    var delCar by remember { mutableStateOf<Car?>(null) }
    var pendingImport by remember { mutableStateOf<List<Pair<String, List<List<String>>>>?>(null) }
    var importCheck by remember { mutableStateOf<AppViewModel.ImportCheck?>(null) }
    var odoEditCar by remember { mutableStateOf<Car?>(null) }
    var nearDaysEdit by remember { mutableStateOf(false) }
    var nearKmEdit by remember { mutableStateOf(false) }

    fun shareXlsx(fileName: String, sheets: List<Pair<String, List<List<String>>>>, subject: String, done: String) {
        try {
            val bytes = Xlsx.writeBytes(sheets)
            val dir = java.io.File(appCtx.cacheDir, "exports").apply { mkdirs() }
            val file = java.io.File(dir, fileName)
            file.writeBytes(bytes)
            val uri = androidx.core.content.FileProvider.getUriForFile(appCtx, appCtx.packageName + ".fileprovider", file)
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appCtx.startActivity(android.content.Intent.createChooser(intent, "ابعت الملف"))
            vm.say(done)
        } catch (e: Throwable) {
            vm.say("فشل التصدير: ${e.message ?: e.javaClass.simpleName}")
            android.util.Log.e("Sayyanaty", "export failed", e)
        }
    }

    fun doExport(car: Car?) {
        shareXlsx(
            "sayyanaty-backup-${Due.today()}.xlsx",
            vm.exportSheets(),
            "نسخة بيانات صياناتي",
            "جهزت ملف Excel فيه ${vm.cars.size} عربية"
        )
    }

    fun doExportTemplate() {
        shareXlsx(
            "sayyanaty-template.xlsx",
            vm.templateSheets(),
            "نموذج صياناتي الفاضي",
            "جهزت النموذج الفاضي"
        )
    }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val sheets = appCtx.contentResolver.openInputStream(uri)?.use { Xlsx.readSheets(it) } ?: emptyList()
                val c = vm.checkImport(sheets)
                if (c.ok) {
                    pendingImport = sheets
                    importCheck = c
                } else {
                    vm.say(c.message)
                }
            } catch (e: Throwable) {
                val msg = "فشل قراءة الملف: ${e.message ?: e.javaClass.simpleName}"
                vm.say(msg)
                android.util.Log.e("Sayyanaty", "import read failed", e)
            }
        }
    }
    Scaffold(topBar = { Bar("الإعدادات", vm) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("الكتالوج", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text("النسخة: ${vm.catalog.version}", fontSize = 14.sp)
            Text("آخر تحديث: ${vm.catalog.updatedAt}", fontSize = 14.sp)
            Text("عدد العربيات: ${vm.catalog.cars.size}", fontSize = 14.sp)
            Text("عدد القطع: ${vm.catalog.parts.size}", fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.height(20.dp))
            Text("التنبيه", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "«نبّهني قبل»: القطعة تتحول لأحمر قبل الميعاد بالمدة دي.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            val th = vm.thresholds()
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("قبل ${th.nearDays} يوم", Modifier.weight(1f), fontSize = 15.sp)
                TextButton(onClick = { nearDaysEdit = true }) { Text("تغيير") }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("قبل ${Due.num(th.nearKm)} كم", Modifier.weight(1f), fontSize = 15.sp)
                TextButton(onClick = { nearKmEdit = true }) { Text("تغيير") }
            }
            if (nearDaysEdit) {
                NumberDialog(
                    title = "نبّهني قبل كام يوم",
                    label = "أيام",
                    initial = th.nearDays.toString(),
                    onDismiss = { nearDaysEdit = false },
                    onSave = { days ->
                        if (vm.setNearDays(days)) nearDaysEdit = false
                    }
                )
            }
            if (nearKmEdit) {
                NumberDialog(
                    title = "نبّهني قبل كام كيلومتر",
                    label = "كيلومترات",
                    initial = th.nearKm.toString(),
                    onDismiss = { nearKmEdit = false },
                    onSave = { km ->
                        if (vm.setNearKm(km)) nearKmEdit = false
                    }
                )
            }
            Spacer(Modifier.height(20.dp))
            Text("تذكير قراءة العداد", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "لكل عربية: اليوم والوقت وكل قد إيه. الافتراضي كل جمعة 12 الظهر.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            val ctx = androidx.compose.ui.platform.LocalContext.current
            for (car in vm.cars) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(car.title(), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            vm.odoSettingsText(car.id),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { odoEditCar = car }) { Text("تغيير") }
                }
            }
            odoEditCar?.let { car ->
                OdoReminderDialog(vm, car) { odoEditCar = null }
            }
            if (!com.sayyanaty.app.notify.Reminders.canExact(ctx)) {
                TextButton(onClick = { com.sayyanaty.app.notify.Reminders.requestExact(ctx) }) {
                    Text("اسمح بالتنبيهات الدقيقة")
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("العربيات", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            if (vm.cars.isEmpty()) {
                Text("مفيش عربية مضافة لسه.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            for (c in vm.cars) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.title(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("العداد: ${Due.num(c.odometer)} كم", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { odoEdit = c }) { Text("تعديل العداد", fontSize = 12.sp) }
                    TextButton(onClick = { delCar = c }) {
                        Text("حذف", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton("+ إضافة عربية") { vm.go(Screen.ADD) }

            odoEdit?.let { c ->
                NumberDialog(
                    title = "قراءة العداد الحالية",
                    label = "الكيلومترات",
                    initial = c.odometer.toString(),
                    onDismiss = { odoEdit = null },
                    onSave = { km ->
                        vm.setOdometer(c.id, km)
                        odoEdit = null
                    }
                )
            }

            delCar?.let { c ->
                AlertDialog(
                    onDismissRequest = { delCar = null },
                    title = { Text("حذف العربية؟") },
                    text = { Text("هتتشال «${c.title()}» وكل سجلها.") },
                    confirmButton = {
                        TextButton(onClick = {
                            delCar = null
                            vm.deleteCar(c.id)
                        }) { Text("احذف", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { delCar = null }) { Text("إلغاء") } }
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("النسخة الاحتياطية", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))

            Spacer(Modifier.height(10.dp))
            PrimaryButton("تصدير البيانات") {
                if (vm.cars.isEmpty()) vm.say("مفيش عربية تتصدّر") else doExport(null)
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton("استورد جدول صيانات") { importPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*")) }
            Spacer(Modifier.height(14.dp))
            SecondaryButton("نزّل نموذج فاضي") { doExportTemplate() }
            Spacer(Modifier.height(6.dp))

            if (pickCarForExport) {
                AlertDialog(
                    onDismissRequest = { pickCarForExport = false },
                    title = { Text("تصدير أنهي عربية؟") },
                    text = {
                        Column {
                            for (c in vm.cars) {
                                TextButton(onClick = {
                                    pickCarForExport = false
                                    doExport(c)
                                }) { Text(c.title()) }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { pickCarForExport = false }) { Text("إلغاء") } }
                )
            }

            importCheck?.let { chk ->
                AlertDialog(
                    onDismissRequest = { importCheck = null; pendingImport = null },
                    title = { Text("استرجاع بيانات") },
                    text = {
                        Column {
                            Text("العربيات: ${chk.cars}", fontSize = 14.sp)
                            Text("القطع: ${chk.parts}", fontSize = 14.sp)
                            Text("سجل الصيانات: ${chk.services}", fontSize = 14.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(chk.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Text("مفيش حاجة هتتكتب قبل ما توافق.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val rows = pendingImport
                            importCheck = null
                            pendingImport = null
                            if (rows != null) vm.applyImport(rows)
                        }) { Text("استرجع") }
                    },
                    dismissButton = { TextButton(onClick = { importCheck = null; pendingImport = null }) { Text("إلغاء") } }
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("عن التطبيق", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            SecondaryButton("عن المطور والتطبيق") { vm.go(Screen.ABOUT) }
            Spacer(Modifier.height(6.dp))

        }
    }
}

/** اختيار تذكير العداد لعربية: اليوم + الساعة + المدة. */
@Composable
private fun OdoReminderDialog(vm: AppViewModel, car: Car, onDismiss: () -> Unit) {
    val cur = remember(car.id) { vm.odoSettings(car.id) }
    var wd by remember { mutableStateOf(cur.first) }
    var hour by remember { mutableStateOf(cur.second) }
    var days by remember { mutableStateOf(cur.third) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp)) {
                Text("تذكير عداد ${car.title()}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(14.dp))

                Text("كل قد إيه", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (d in listOf(7, 14, 30)) {
                        PickChip(
                            text = com.sayyanaty.app.notify.OdoSchedule.periodText(d),
                            selected = days == d,
                            modifier = Modifier.weight(1f)
                        ) { days = d }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("اليوم", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                for (row in com.sayyanaty.app.notify.OdoSchedule.weekdays.chunked(4)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (w in row) {
                            PickChip(
                                text = com.sayyanaty.app.notify.OdoSchedule.weekdayName(w),
                                selected = wd == w,
                                modifier = Modifier.weight(1f)
                            ) { wd = w }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                Spacer(Modifier.height(8.dp))
                Text("الساعة", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                for (row in (6..21).toList().chunked(6)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (h in row) {
                            PickChip(
                                text = "$h:00",
                                selected = hour == h,
                                modifier = Modifier.weight(1f),
                                small = true
                            ) { hour = h }
                        }
                        repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                Spacer(Modifier.height(14.dp))
                PrimaryButton("احفظ") {
                    vm.setOdoSettings(car.id, wd, hour, days)
                    onDismiss()
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("إلغاء") { onDismiss() }
            }
        }
    }
}

@Composable
private fun PickChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
        ),
        modifier = modifier.background(
            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
            RoundedCornerShape(10.dp)
        )
    ) {
        Text(text, fontSize = if (small) 12.sp else 13.sp, maxLines = 1)
    }
}
