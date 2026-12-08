package com.sayyanaty.app.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import com.sayyanaty.app.data.Car
import com.sayyanaty.app.data.Catalog
import com.sayyanaty.app.data.CatalogCar
import com.sayyanaty.app.data.CatalogStore
import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.Part
import com.sayyanaty.app.data.PlanItem
import com.sayyanaty.app.data.Repo
import com.sayyanaty.app.data.ServiceRecord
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

    /** كل كتابة في القاعدة بتزوّد الرقم ده، والشاشات بتقرأ بيه فبتبني نفسها من جديد. */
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
    }

    fun deleteCar(id: Long) {
        repo.deleteCar(id)
        refresh()
        screen = Screen.GARAGE
    }

    fun setOdometer(id: Long, km: Int) {
        repo.setOdometer(id, km)
        refresh()
        // العداد اتغير: بنعيد ضبط الفحص اليومي عشان التنبيه يتحسب على القراءة الجديدة.
        com.sayyanaty.app.notify.Reminders.schedule(getApplication())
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
                if (odometer > car.odometer) repo.setOdometer(car.id, odometer)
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

    fun requestOdometer() {
        odoRequest = true
    }

    fun takeOdoRequest(): Boolean {
        val v = odoRequest
        odoRequest = false
        return v
    }

    fun odoReminderValue(): Int = repo.meta("odo_value")?.toIntOrNull() ?: 1
    fun odoReminderUnit(): String = repo.meta("odo_unit") ?: "months"

    fun setOdoReminder(value: Int, unit: String) {
        repo.setMeta("odo_value", value.toString())
        repo.setMeta("odo_unit", unit)
    }

    var lastHidden by mutableStateOf<Triple<Long, String, String>?>(null)
        private set

    fun hidePart(car: Car, partId: String, name: String) {
        repo.hidePart(car.id, partId)
        lastHidden = Triple(car.id, partId, name)
        refresh()
    }

    fun undoHide() {
        lastHidden?.let { repo.showPart(it.first, it.second) }
        lastHidden = null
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

    fun partName(carId: Long, partId: String): String =
        catalog.part(partId)?.nameAr
            ?: repo.customParts(carId).firstOrNull { "CUSTOM:" + it.id == partId }?.name
            ?: partId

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
                mapOf(
                    "odo_value" to odoReminderValue().toString(),
                    "odo_unit" to odoReminderUnit(),
                    "catalog_version" to catalog.version.toString()
                )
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
        val replace = parsed.cars.count { c -> cars.any { it.catalogCarId == c.catalogCarId } }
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
                val existing = cars.firstOrNull { it.catalogCarId == cs.catalogCarId && it.label == cs.label }
                    ?: cars.firstOrNull { it.catalogCarId == cs.catalogCarId }
                if (existing != null) repo.deleteCar(existing.id)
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
            parsed.settings["odo_value"]?.toIntOrNull()?.let { repo.setMeta("odo_value", it.toString()) }
            parsed.settings["odo_unit"]?.takeIf { it.isNotBlank() }?.let { repo.setMeta("odo_unit", it) }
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

    fun statuses(car: Car): List<Pair<Part, Due.Status>> {
        val plan = catalog.planFor(car.catalogCarId)
        val today = Due.today()
        val hidden = repo.hiddenParts(car.id)
        val aliases = repo.partNames(car.id)
        val overrides = repo.partIntervals(car.id)
        val out = ArrayList<Pair<Part, Due.Status>>()
        for (p in plan) {
            if (hidden.contains(p.partId)) continue
            val base = catalog.part(p.partId) ?: continue
            val part = aliases[p.partId]?.let { base.copy(nameAr = it) } ?: base
            val last = repo.lastService(car.id, p.partId)
            val ov = overrides[p.partId]
            val plan2 = if (ov != null) p.copy(intervalKm = ov.first ?: p.intervalKm, intervalMonths = ov.second ?: p.intervalMonths) else p
            out.add(part to Due.compute(plan2, car.odometer, today, last?.odometer, last?.date))
        }
        for (cp in repo.customParts(car.id)) {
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
            val last = repo.lastService(car.id, part.id)
            val ov = overrides[part.id]
            val plan2 = if (ov != null) plan.copy(intervalKm = ov.first ?: plan.intervalKm, intervalMonths = ov.second ?: plan.intervalMonths) else plan
            out.add(part to Due.compute(plan2, car.odometer, today, last?.odometer, last?.date))
        }
        return out.sortedWith(
            compareBy(
                { Due.rank(Due.stateOf(it.second.kmPct) ?: Due.CHECK) },
                { -(it.second.kmPct ?: -1) },
                { it.first.id }
            )
        )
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
    when (vm.screen) {
        Screen.GARAGE -> GarageScreen(vm)
        Screen.CAR -> CarScreen(vm)
        Screen.ADD -> AddCarScreen(vm)
        Screen.HISTORY -> HistoryScreen(vm)
        Screen.SETTINGS -> SettingsScreen(vm)
        Screen.ABOUT -> AboutScreen(vm)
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
            if (vm.odoRequest && vm.cars.isNotEmpty()) vm.open(vm.cars.first().id)
        }
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (vm.cars.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("مفيش عربية متسجلة", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("اختار عربيتك من الكتالوج، وابدأ تدخل قراءة العداد.")
                        Spacer(Modifier.height(16.dp))
                        PrimaryButton("+ إضافة عربية") { vm.go(Screen.ADD) }
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("استورد جدول صيانات") { importPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*")) }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "لو عندك نسخة قديمة من التطبيق، استورد ملف البيانات اللي صدّرته وهترجع زي ما كانت. ومن الترس ⚙ فوق فيه الإعدادات.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { PrimaryButton("+ إضافة عربية") { vm.go(Screen.ADD) } }
                    if (vm.cars.size > 1) {
                        item {
                            Text(
                                "عندك ${vm.cars.size} عربيات — دوس على أي عربية تشوف قطعها وسجلها وعدادها لوحدها.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(vm.cars) { car -> CarCard(vm, car) }
                }
            }
        }
    }
}

@Composable
private fun CarCard(vm: AppViewModel, car: Car) {
    val statuses = remember(vm.dbRev, vm.catalog, car.id) { vm.statuses(car) }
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
    var baselinePart by remember { mutableStateOf<Part?>(null) }
    var addPart by remember { mutableStateOf(false) }
    var confirmDeleteCar by remember { mutableStateOf(false) }
    var renamePart by remember { mutableStateOf<Part?>(null) }
    var confirmHide by remember { mutableStateOf<Part?>(null) }
    var intervalPart by remember { mutableStateOf<Part?>(null) }
    val statuses = remember(vm.dbRev, vm.catalog, car.id) { vm.statuses(car) }
    val ownPlan = vm.catalog.hasOwnPlan(car.catalogCarId)

    Scaffold(
        topBar = { Bar(car.title(), vm, "السجل") { vm.go(Screen.HISTORY) } }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Card(Modifier.fillMaxWidth().padding(12.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandLogo(car.brandAr, vm.brandEn(car), 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(car.title(), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("قراءة العداد الحالية", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${Due.num(car.odometer)} كم", fontWeight = FontWeight.Bold, fontSize = 26.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { editOdo = true }) { Text("تعديل قراءة العداد") }
                    TextButton(onClick = { confirmDeleteCar = true }) {
                        Text("حذف العربية", color = MaterialTheme.colorScheme.error)
                    }
                    }
                    Text(
                        "اللون على حسب نسبة الاستهلاك: أخضر أقل من 40% · أصفر 40–90% · أحمر 90–100% · أسود عدّى 100%",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { addPart = true }) { Text("إضافة المزيد") }
                    if (!ownPlan) {
                        Text(
                            "الجدول المستخدم جدول عام تقديري (عربيتك لسه مش في الكتالوج). عدّله أو استنى كتالوجها.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                vm.lastHidden?.let { (carId, _, name) ->
                    if (carId == car.id) {
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("اتشالت: $name", Modifier.weight(1f), fontSize = 13.sp)
                                    TextButton(onClick = { vm.undoHide() }) { Text("تراجع") }
                                }
                            }
                        }
                    }
                }
                items(statuses) { (part, st) ->
                    PartRow(
                        part, st, car.odometer,
                        onClick = { vm.lastPartName = part.nameAr; recordPart = part },
                        onBaseline = { baselinePart = part },
                        onRename = { renamePart = part },
                        onHide = { confirmHide = part },
                        onInterval = { intervalPart = part }
                    )
                }
            }
        }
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
        RecordDialog(
            vm = vm,
            car = car,
            part = part,
            onDismiss = { recordPart = null }
        )
    }

    if (confirmDeleteCar) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCar = false },
            title = { Text("حذف العربية؟") },
            text = { Text("هتتشال العربية «${car.title()}» وكل سجل الصيانة بتاعها. مش هيبقى فيه رجوع بعد التأكيد.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteCar = false
                    vm.deleteCar(car.id)
                }) { Text("احذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteCar = false }) { Text("إلغاء") } }
        )
    }

    confirmHide?.let { part ->
        AlertDialog(
            onDismissRequest = { confirmHide = null },
            title = { Text("تشيل القطعة من القايمة؟") },
            text = { Text("«${part.nameAr}» هتختفي من قايمة عربيتك. تقدر ترجّعها بالتراجع أو من الإعدادات.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.hidePart(car, part.id, part.nameAr)
                    confirmHide = null
                }) { Text("شيلها", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmHide = null }) { Text("إلغاء") } }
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
            label = "الاسم اللي يظهر في التطبيق",
            initial = part.nameAr,
            onDismiss = { renamePart = null },
            onSave = { name ->
                vm.renamePart(car, part.id, name)
                renamePart = null
            }
        )
    }

    if (addPart) {
        AddPartDialog(vm, car, onDismiss = { addPart = false })
    }

    baselinePart?.let { part ->
        BaselineDialog(
            vm = vm,
            car = car,
            part = part,
            onDismiss = { baselinePart = null },
            onSave = { km, date ->
                if (vm.setBaseline(car, part.id, km, date)) baselinePart = null
            }
        )
    }
}

@Composable
private fun PartRow(
    part: Part,
    st: Due.Status,
    odometer: Int,
    onClick: () -> Unit,
    onBaseline: () -> Unit,
    onRename: () -> Unit,
    onHide: () -> Unit,
    onInterval: () -> Unit
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(part.nameAr, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Box(
                    Modifier
                        .background(StateStyle.color(Due.stateOf(st.kmPct) ?: st.state).copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        Due.pctText(st),
                        color = StateStyle.color(Due.stateOf(st.kmPct) ?: st.state),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val frac = ((st.kmPct ?: 0).coerceIn(0, 100)) / 100f
            LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = StateStyle.color(Due.stateOf(st.kmPct) ?: Due.FAR),
                trackColor = StateStyle.color(Due.stateOf(st.kmPct) ?: Due.FAR).copy(alpha = 0.15f)
            )
            Spacer(Modifier.height(6.dp))
            val age = Due.daysUntil(st.baseDate, Due.today())
            val sinceKm = odometer - st.baseOdometer
            if (st.hasHistory) {
                Text("آخر تغيير: ${Due.num(st.baseOdometer)} كم — ${Due.dmy(st.baseDate)}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "راكبة بقالها ${if (age != null && age >= 0) "$age يوم" else "—"} · مشيت بيها ${Due.num(sinceKm)} كم",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text("آخر تغيير مش متسجل", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            st.dueKm?.let {
                Text("تتغير عند ${Due.num(it)} كم", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            st.dueDate?.let { due ->
                val dateState = Due.stateOf(st.daysPct)
                val urgent = dateState == Due.NEAR || dateState == Due.PASSED
                Text(
                    "تاريخ التغيير: ${Due.dmy(due)}",
                    fontSize = 12.sp,
                    fontWeight = if (urgent) FontWeight.Bold else FontWeight.Normal,
                    color = if (urgent) StateStyle.color(Due.NEAR) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(2.dp))
            val rest = listOf(Due.kmLine(st), Due.daysLine(st)).filter { it.isNotBlank() }.joinToString(" · ")
            if (rest.isNotBlank()) Text(rest, fontSize = 13.sp)
            if (st.notes.isNotBlank() || st.confidence == "estimated") {
                var showNote by remember { mutableStateOf(false) }
                TextButton(
                    onClick = { showNote = !showNote },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text(if (showNote) "اقفل الملاحظة" else "ملاحظة", fontSize = 12.sp) }
                if (showNote) {
                    if (st.confidence == "estimated") {
                        Text("فترة تقديرية (مش رقم من الشركة)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (st.notes.isNotBlank()) {
                        Text(st.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton("سجّل صيانة", onClick = onClick)
            Spacer(Modifier.height(8.dp))
            SecondaryButton("آخر تغيير", onClick = onBaseline)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onInterval) { Text("تعديل الفترة", fontSize = 13.sp) }
                TextButton(onClick = onRename) { Text("تعديل الاسم", fontSize = 13.sp) }
                TextButton(onClick = onHide) {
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
private fun BaselineDialog(
    vm: AppViewModel,
    car: Car,
    part: Part,
    onDismiss: () -> Unit,
    onSave: (Int, String) -> Unit
) {
    var km by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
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

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("آخر تغيير: ${part.nameAr}", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(
                        "اكتب تاريخ آخر تغيير وقراءة العداد وقتها. من الاتنين دول التطبيق بيحسب الميعاد الجاي.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth()) {
                        Text("تاريخ آخر تغيير", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        androidx.compose.material3.OutlinedCard(
                            onClick = { openCalendar() },
                            shape = RoundedCornerShape(4.dp),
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
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = km,
                        onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                        label = { Text("قراءة العداد وقت آخر تغيير (كم)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "العداد الحالي: ${Due.num(car.odometer)} كم",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("حفظ", enabled = canSave) {
                        km.toIntOrNull()?.let { onSave(it, date) }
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
    var km by remember { mutableStateOf("") }

    Scaffold(topBar = { Bar("ضيف عربيتك", vm) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            if (vm.catalog.cars.isEmpty()) {
                Text("الكتالوج فاضي. استورد كتالوج من الإعدادات الأول.")
                return@Column
            }
            if (brand.isBlank()) {
                Text("اختار الماركة", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                for (b in vm.catalog.brands()) {
                    PickRow(b) { brand = b }
                }
            } else if (model.isBlank()) {
                Text("الماركة: $brand", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                for (m in vm.catalog.models(brand)) {
                    PickRow(m) { model = m }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { brand = "" }) { Text("غيّر الماركة") }
            } else if (variant == null) {
                Text("$brand $model", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                for (v in vm.catalog.variants(brand, model)) {
                    PickRow(v.sub()) { variant = v }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { model = "" }) { Text("غيّر الموديل") }
            } else {
                val v = variant!!
                Text("${v.title()} — ${v.sub()}", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = km,
                    onValueChange = { km = it.filter { ch -> ch.isDigit() } },
                    label = { Text("قراءة العداد الحالية (كم)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "لو عربيتك مش موجودة بالظبط، اختار أقرب نسخة لها. التطبيق هيمشي على الجدول العام التقديري لحد ما كتالوجها يوصل.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton("تم — ضيف العربية", enabled = km.toIntOrNull() != null) {
                    val k = km.toIntOrNull()
                    if (k != null) vm.addCar(v, k, "")
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton("رجوع للاختيار") { variant = null }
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
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth().height(52.dp)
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
                Text(
                    "القطعة بتتحسب وتتلون زي باقي القطع، وأول ميعاد ليها من قراءة العداد الحالية.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
    const val NAME = "أحمد توفيق"
    const val EMAIL = "ebnalex@gmail.com"
    const val PHONE = "01270180195"
    const val PHONE_INTL = "+201270180195"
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
    val versionCode = try {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    } catch (e: Throwable) {
        0
    }

    fun open(url: String) {
        try {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (e: Throwable) {
            vm.say("مفيش تطبيق بيفتح اللينك ده")
        }
    }

    fun suggestionText(): String {
        val car = vm.car()
        val carName = car?.title() ?: "—"
        val partName = vm.lastPartName.ifBlank { "—" }
        return "اقتراح/تصحيح في تطبيق صياناتي\nالعربية: $carName\nالقطعة: $partName\n\nالاقتراح: "
    }

    fun openEmail(text: String) {
        val i = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + Contact.EMAIL))
        i.putExtra(android.content.Intent.EXTRA_SUBJECT, "صياناتي — اقتراح/تصحيح")
        i.putExtra(android.content.Intent.EXTRA_TEXT, text)
        try {
            ctx.startActivity(i)
        } catch (e: Throwable) {
            vm.say("مفيش تطبيق إيميل أو واتساب على الجهاز")
        }
    }

    fun openWhatsApp(text: String) {
        val url = "https://wa.me/" + Contact.PHONE_INTL.trimStart('+') + "?text=" + android.net.Uri.encode(text)
        try {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (e: Throwable) {
            openEmail(text)
        }
    }

    Scaffold(topBar = { Bar("عن التطبيق", vm) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("صياناتي", fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text("متابعة صيانات العربية بالكيلومتر والشهور", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))

            Text("المطور", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text(Contact.NAME, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(16.dp))

            Text("تواصل", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text("إيميل: ${Contact.EMAIL}", fontSize = 14.sp)
            Text("تليفون/واتساب: ${Contact.PHONE}", fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("اقتراحات وتعديلات") { openWhatsApp(suggestionText()) }
            Spacer(Modifier.height(8.dp))
            SecondaryButton("ابعت إيميل") { openEmail(suggestionText()) }
            Spacer(Modifier.height(8.dp))
            SecondaryButton("اتصل") {
                try {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + Contact.PHONE)))
                } catch (e: Throwable) {
                    vm.say("مفيش تطبيق تليفون على الجهاز")
                }
            }
            Spacer(Modifier.height(16.dp))

            Text("الإصدار", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text("$versionName ($versionCode)", fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            Text(
                "أرقام فترات الصيانة في الكتالوج تقديرية ومحتاجة تأكيد من كتالوج الوكيل، " +
                    "والتطبيق مش تابع لأي وكيل أو مصنّع.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: AppViewModel) {
    val car = vm.car()
    Scaffold(topBar = { Bar("سجل الصيانة", vm) }) { pad ->
        val list = remember(vm.dbRev, car?.id) { car?.let { vm.services(it.id) } ?: emptyList() }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("مفيش صيانات مسجلة لسه")
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(list) { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(vm.partName(s.carId, s.partId), fontWeight = FontWeight.Bold)
                        Text("${s.date} · ${Due.num(s.odometer)} كم", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.costPiastres > 0) Text("التكلفة: ${Due.num((s.costPiastres / 100).toInt())} جنيه", fontSize = 13.sp)
                        if (s.notes.isNotBlank()) Text(s.notes, fontSize = 12.sp)
                    }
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
            Text("تذكير قراءة العداد", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            var odoVal by remember { mutableStateOf(vm.odoReminderValue().toString()) }
            var odoUnit by remember { mutableStateOf(vm.odoReminderUnit()) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = odoVal,
                    onValueChange = { odoVal = it.filter { ch -> ch.isDigit() } },
                    label = { Text("كل") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(90.dp)
                )
                Spacer(Modifier.width(8.dp))
                for (u in listOf("days", "months", "years")) {
                    val selected = odoUnit == u
                    val label = if (u == "days") "يوم" else if (u == "months") "شهر" else "سنة"
                    TextButton(
                        onClick = { odoUnit = u },
                        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            RoundedCornerShape(8.dp)
                        )
                    ) { Text(label) }
                }
            }
            Spacer(Modifier.height(6.dp))
            val ctx = androidx.compose.ui.platform.LocalContext.current
            TextButton(onClick = {
                val v = odoVal.toIntOrNull()
                if (v != null && v > 0) {
                    vm.setOdoReminder(v, odoUnit)
                    com.sayyanaty.app.notify.Reminders.scheduleOdometer(ctx, v, odoUnit)
                    vm.say("اتحفظ التذكير")
                }
            }) { Text("احفظ التذكير") }
            Text(
                "التنبيه بيوصل حتى لو الجهاز نايم. لو مش واصل خالص، شيل التطبيق من «تحسين البطارية» في إعدادات الموبايل.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!com.sayyanaty.app.notify.Reminders.canExact(ctx)) {
                TextButton(onClick = { com.sayyanaty.app.notify.Reminders.requestExact(ctx) }) {
                    Text("اسمح بالتنبيهات الدقيقة")
                }
                Text(
                    "من غير الإذن ده التنبيه بييجي متأخر شوية. بالإذن بييجي في نفس الدقيقة.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                    text = { Text("هتتشال «${c.title()}» وكل سجل الصيانة بتاعها.") },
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
            Text("ملف Excel فيه بيانات العربية والقطع وسجل الصيانات. تبعته لنفسك على واتساب أو إيميل وتحتفظ بيه.", fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("تصدير البيانات") {
                if (vm.cars.isEmpty()) vm.say("مفيش عربية تتصدّر") else doExport(null)
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton("استورد جدول صيانات") { importPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*")) }
            Spacer(Modifier.height(14.dp))
            SecondaryButton("نزّل نموذج فاضي") { doExportTemplate() }
            Text(
                "نموذج Excel فاضي بنفس ترتيب ملف الاستيراد، فيه ورقة «تعليمات» وصفوف مثال. ابعته لأي حد يملا بيانات عربيته ويرجّعهلك أو يستورده بنفسه من التطبيق.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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

            val hiddenParts = vm.hiddenList()
            if (hiddenParts.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("قطع شلتها من القوايم", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text("الحذف دائم ومش بيرجع لوحده لو الكتالوج اتحدّث. لو غيرت رأيك ارجعها من هنا.", fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                for (h in hiddenParts) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(h.carTitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.restorePart(h.carId, h.partId) }) { Text("رجّع") }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("عن التطبيق", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            SecondaryButton("عن المطور والتطبيق") { vm.go(Screen.ABOUT) }
            Spacer(Modifier.height(6.dp))
            Text(
                "صياناتي بيساعد صاحب العربية يتابع مواعيد تغيير القطع بالكيلومتر والشهور. " +
                    "الكتالوج بيانات مرجعية، والمواعيد اللي معلمة «تقديري» محتاجة تأكيد من كتالوج العربية.",
                fontSize = 13.sp
            )
        }
    }
}
