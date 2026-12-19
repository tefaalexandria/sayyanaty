package com.sayyanaty.app.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sayyanaty.app.MainActivity
import com.sayyanaty.app.data.CatalogStore
import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.DueSeen
import com.sayyanaty.app.data.Repo
import java.util.Calendar

/** تنبيهات الصيانة: فحص يومي للجراج كله + تذكير قراءة العداد لكل عربية. */
object Reminders {

    /** القناة القديمة (أهمية عادية). بتتشال وتتعمل القناة الجديدة بأهمية عالية. */
    private const val CHANNEL_OLD = "due"
    const val CHANNEL = "due_v2"

    const val ACTION_CHECK = "com.sayyanaty.app.DAILY_CHECK"
    private const val REQ = 4201

    /** آخر تنبيه اتبعت لكل قطعة (مفتاح واحد لكل عربية). */
    private const val KEY_SEEN = "due_seen_"

    /**
     * قناة واحدة بأهمية عالية (heads-up + صوت + اهتزاز). أهمية قناة موجودة مينفعش تتغير،
     * فلو لقيناها بأهمية أقل بنمسحها ونعيد إنشاءها.
     */
    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.deleteNotificationChannel(CHANNEL_OLD) }
        val existing = nm.getNotificationChannel(CHANNEL)
        if (existing != null && existing.importance >= NotificationManager.IMPORTANCE_HIGH) return
        if (existing != null) runCatching { nm.deleteNotificationChannel(CHANNEL) }
        val ch = NotificationChannel(CHANNEL, "تنبيهات الصيانة", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "تنبيه بالقطع اللي قرب ميعادها أو عدّت، وتذكير بقراءة العداد"
        ch.enableVibration(true)
        ch.vibrationPattern = longArrayOf(0, 300, 200, 300)
        ch.enableLights(true)
        ch.setShowBadge(true)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), attrs)
        nm.createNotificationChannel(ch)
    }

    private fun builder(ctx: Context, title: String, text: String, open: PendingIntent): NotificationCompat.Builder {
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            b.setDefaults(NotificationCompat.DEFAULT_ALL)
            b.setVibrate(longArrayOf(0, 300, 200, 300))
        }
        return b
    }

    /**
     * تنبيه يومي الساعة 9 لفحص الجراج. setAndAllowWhileIdle (مش repeating) عشان يشتغل والجهاز نايم،
     * وبعد كل مرة الـreceiver بيعيد جدولة اللي بعدها.
     */
    fun schedule(ctx: Context) {
        setWake(ctx, Due.nextNineAmMillis(System.currentTimeMillis()), pending(ctx, ACTION_CHECK, REQ))
    }

    /** هل النظام بيسمح بألارم دقيق؟ (أندرويد 12+ محتاج موافقة المستخدم) */
    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    /** بيفتح شاشة النظام اللي المستخدم يسمح منها بالتنبيهات الدقيقة. */
    fun requestExact(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            ctx.startActivity(
                Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .setData(android.net.Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Throwable) {
            android.util.Log.w("Sayyanaty", "exact alarm settings unavailable", e)
        }
    }

    /**
     * دقيق لو مسموح (setExactAndAllowWhileIdle)، وإلا setAndAllowWhileIdle — الاتنين بيصحّوا
     * الجهاز من Doze، الفرق إن الدقيق بييجي في نفس الدقيقة والتاني ممكن يتأخر شوية.
     */
    private fun setWake(ctx: Context, at: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi)
            return
        }
        if (canExact(ctx)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                return
            } catch (e: SecurityException) {
                android.util.Log.w("Sayyanaty", "exact alarm denied, falling back", e)
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun pending(ctx: Context, action: String, req: Int): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            ctx, req, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // ---------------- تذكير قراءة العداد: لكل عربية إعدادها (يوم + ساعة + مدة) ----------------

    const val ACTION_ODO_CAR = "com.sayyanaty.app.ODO_CAR"
    private const val REQ_ODO_CAR = 5300
    private const val REQ_ODO_LEGACY = 4202
    private const val ACTION_ODO_LEGACY = "com.sayyanaty.app.ODO_REMINDER"
    private const val KEY_WD = "odo_wd_"
    private const val KEY_HOUR = "odo_hour_"
    private const val KEY_DAYS = "odo_days_"
    private const val KEY_NEXT = "odo_next_"

    fun odoWeekday(ctx: Context, carId: Long): Int =
        Repo(ctx).meta(KEY_WD + carId)?.toIntOrNull() ?: OdoSchedule.DEFAULT_WEEKDAY

    fun odoHour(ctx: Context, carId: Long): Int =
        Repo(ctx).meta(KEY_HOUR + carId)?.toIntOrNull() ?: OdoSchedule.DEFAULT_HOUR

    fun odoDays(ctx: Context, carId: Long): Int =
        Repo(ctx).meta(KEY_DAYS + carId)?.toIntOrNull() ?: OdoSchedule.DEFAULT_DAYS

    fun setOdoSettings(ctx: Context, carId: Long, weekday: Int, hour: Int, days: Int) {
        val repo = Repo(ctx)
        repo.setMeta(KEY_WD + carId, weekday.toString())
        repo.setMeta(KEY_HOUR + carId, hour.toString())
        repo.setMeta(KEY_DAYS + carId, days.toString())
        // تغيير الإعداد = حساب ميعاد جديد من دلوقتي.
        scheduleOdometer(ctx, carId, System.currentTimeMillis())
    }

    /** تذكير عربية واحدة من لحظة from. بيتنادى كمان لما العداد يتحدّث فالتذكير يرجع من جديد. */
    fun scheduleOdometer(ctx: Context, carId: Long, from: Long = System.currentTimeMillis()) {
        val at = OdoSchedule.firstAtOrAfter(odoWeekday(ctx, carId), odoHour(ctx, carId), from)
        Repo(ctx).setMeta(KEY_NEXT + carId, at.toString())
        setWake(ctx, at, odoPending(ctx, carId))
    }

    fun cancelOdometer(ctx: Context, carId: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        runCatching { am.cancel(odoPending(ctx, carId)) }
        Repo(ctx).setMeta(KEY_NEXT + carId, "0")
    }

    private fun odoPending(ctx: Context, carId: Long): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_ODO_CAR)
            .putExtra("carId", carId)
        return PendingIntent.getBroadcast(
            ctx, REQ_ODO_CAR + carId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** بعد ما التذكير يضرب: الميعاد اللي بعده بنفس اليوم والوقت والمدة. */
    fun afterOdometerFired(ctx: Context, carId: Long) {
        val repo = Repo(ctx)
        val prev = repo.meta(KEY_NEXT + carId)?.toLongOrNull() ?: System.currentTimeMillis()
        val at = OdoSchedule.nextAfter(odoWeekday(ctx, carId), odoHour(ctx, carId), odoDays(ctx, carId), prev)
        repo.setMeta(KEY_NEXT + carId, at.toString())
        setWake(ctx, at, odoPending(ctx, carId))
    }

    fun notifyOdometer(ctx: Context, carId: Long) {
        val car = Repo(ctx).cars().firstOrNull { it.id == carId }
        if (car == null) {
            cancelOdometer(ctx, carId)
            return
        }
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java).putExtra("odometer", true).putExtra("carId", carId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = builder(
            ctx,
            "حدّث عداد عربيتك",
            "${car.title()} — ادخل الكيلومترات الجديدة عشان المتبقي على كل قطعة يتحسب صح.",
            open
        ).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(REQ_ODO_CAR + carId.toInt(), n) }
    }

    /**
     * بعد ريستارت أو تغيير وقت/توقيت أندرويد بيلغي كل الألارم، فبنرجّع الميعاد المحفوظ زي ما هو.
     * لو الميعاد فات وهو الجهاز مقفول، بنحسب الميعاد الجاي من نفس الإعداد.
     */
    fun restoreOdometer(ctx: Context) {
        val repo = Repo(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        // ألارم التذكير القديم (قبل 1.2.0) بيتشال
        runCatching { am?.cancel(pending(ctx, ACTION_ODO_LEGACY, REQ_ODO_LEGACY)) }
        val now = System.currentTimeMillis()
        for (car in repo.cars()) {
            val wd = odoWeekday(ctx, car.id)
            val hour = odoHour(ctx, car.id)
            val saved = repo.meta(KEY_NEXT + car.id)?.toLongOrNull() ?: 0L
            val at = when {
                saved > now + 60_000L -> saved
                else -> OdoSchedule.firstAtOrAfter(wd, hour, now + 60_000L)
            }
            repo.setMeta(KEY_NEXT + car.id, at.toString())
            setWake(ctx, at, odoPending(ctx, car.id))
        }
    }

    /** بيرجع عدد التنبيهات اللي اتبعتت. */
    fun checkAndNotify(ctx: Context): Int {
        val repo = Repo(ctx)
        val catalog = CatalogStore.load(ctx)
        val today = Due.today()
        val th = repo.thresholds()
        val now = System.currentTimeMillis()
        val entries = ArrayList<DueDigest.Entry>()
        var reminders = 0
        for (car in repo.cars()) {
            // نفس حساب الشاشات بالحرف: فترات المستخدم + المخفي + الأسماء المعدّلة + القطع المضافة.
            val statuses = com.sayyanaty.app.data.Statuses.build(
                plan = catalog.planFor(car.catalogCarId),
                catalogPart = { catalog.part(it) },
                hidden = repo.hiddenParts(car.id),
                aliases = repo.partNames(car.id),
                overrides = repo.partIntervals(car.id),
                lastByPart = repo.lastServices(car.id),
                customParts = repo.customParts(car.id),
                odometer = car.odometer,
                today = today,
                thresholds = th
            )
            // نفس القطعة ماتتبعتش كل يوم: بنسجل آخر تنبيه ونعيده في الحالات اللي في DueSeen بس.
            val seen = DueSeen.parse(repo.meta(KEY_SEEN + car.id))
            val next = LinkedHashMap<String, DueSeen.Item>()
            for ((part, st) in statuses) {
                if (st.state != Due.NEAR && st.state != Due.PASSED) continue
                val prev = seen[part.id]
                if (DueSeen.shouldNotify(prev, st.state, now, car.odometer)) {
                    if (prev != null) reminders++
                    entries.add(DueDigest.Entry(car.title(), part.nameAr, st))
                    next[part.id] = DueSeen.Item(st.state, now, car.odometer)
                } else if (prev != null) {
                    next[part.id] = prev
                }
            }
            repo.setMeta(KEY_SEEN + car.id, DueSeen.format(next))
        }
        val digest = DueDigest.build(entries, reminder = reminders > 0) ?: return 0
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = builder(ctx, digest.title, digest.body, open)
            .setStyle(NotificationCompat.BigTextStyle().bigText(digest.lines.joinToString("\n")))
            .build()
        return try {
            NotificationManagerCompat.from(ctx).notify(REQ, n)
            1
        } catch (e: SecurityException) {
            0
        }
    }
}
