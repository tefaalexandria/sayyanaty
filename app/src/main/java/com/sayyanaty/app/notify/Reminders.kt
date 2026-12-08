package com.sayyanaty.app.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sayyanaty.app.MainActivity
import com.sayyanaty.app.data.CatalogStore
import com.sayyanaty.app.data.Due
import com.sayyanaty.app.data.Repo
import java.util.Calendar

/** تنبيهات الصيانة: فحص يومي للجراج كله وإشعار بالقطع اللي قربت أو عدّت. */
object Reminders {
    const val CHANNEL = "due"
    const val ACTION_CHECK = "com.sayyanaty.app.DAILY_CHECK"
    private const val REQ = 4201

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "تنبيهات الصيانة", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "تنبيه بالقطع اللي قرب ميعادها أو عدّت الكيلومتر المسموح"
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    /**
     * تنبيه يومي الساعة 9. بنستخدم setAndAllowWhileIdle (مش repeating) عشان يشتغل والجهاز نايم،
     * وبعد كل مرة الـreceiver بيعيد جدولة اللي بعدها.
     */
    fun schedule(ctx: Context) {
        val pi = pending(ctx, ACTION_CHECK, REQ)
        setWake(ctx, Due.nextNineAmMillis(System.currentTimeMillis()), pi)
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

    const val ACTION_ODO = "com.sayyanaty.app.ODO_REMINDER"
    private const val ODO_NEXT = "odo_next"
    private const val REQ_ODO = 4202

    /** تذكير قراءة العداد كل X يوم/شهر/سنة حسب اختيار العميل. */
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private fun daysOf(value: Int, unit: String): Long = when (unit) {
        "days" -> value.toLong()
        "years" -> value.toLong() * 365L
        else -> value.toLong() * 30L
    }

    fun scheduleOdometer(ctx: Context, value: Int, unit: String) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val days = daysOf(value, unit)
        if (days <= 0) return
        val at = System.currentTimeMillis() + days * DAY_MS
        Repo(ctx).setMeta(ODO_NEXT, at.toString())
        setWake(ctx, at, pending(ctx, ACTION_ODO, REQ_ODO))
    }

    /** بعد ما التذكير يضرب: الميعاد الجاي من نفس الإعدادات. */
    fun afterOdometerFired(ctx: Context) {
        val repo = Repo(ctx)
        val v = repo.meta("odo_value")?.toIntOrNull() ?: 1
        scheduleOdometer(ctx, v, repo.meta("odo_unit") ?: "months")
    }

    /**
     * بعد ريستارت أو تغيير وقت/توقيت أندرويد بيلغي كل الألارم، فبنرجّع الميعاد المحفوظ زي ما هو.
     * لو الميعاد فات وهو الجهاز مقفول، بننبّه بعد دقيقة ونكمل السلسلة. ولو مفيش ميعاد محفوظ،
     * بنحسب واحد جديد من الإعدادات الحالية.
     */
    fun restoreOdometer(ctx: Context) {
        val repo = Repo(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val v = repo.meta("odo_value")?.toIntOrNull() ?: 1
        val unit = repo.meta("odo_unit") ?: "months"
        val days = daysOf(v, unit)
        if (days <= 0) return
        val now = System.currentTimeMillis()
        val saved = repo.meta(ODO_NEXT)?.toLongOrNull()
        val at = when {
            saved == null -> now + days * DAY_MS
            saved > now + 60_000L -> saved
            else -> now + 60_000L
        }
        repo.setMeta(ODO_NEXT, at.toString())
        setWake(ctx, at, pending(ctx, ACTION_ODO, REQ_ODO))
    }

    fun notifyOdometer(ctx: Context) {
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java).putExtra("odometer", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("حدّث قراءة العداد")
            .setContentText("ادخل الكيلومترات الجديدة عشان التطبيق يحسب المتبقي على كل قطعة.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(REQ_ODO, n)
        } catch (e: SecurityException) {
        }
    }

    /** بيرجع عدد التنبيهات اللي اتبعتت. */
    fun checkAndNotify(ctx: Context): Int {
        val repo = Repo(ctx)
        val catalog = CatalogStore.load(ctx)
        val today = Due.today()
        val lines = ArrayList<String>()
        var worst = Due.FAR
        for (car in repo.cars()) {
            for (p in catalog.planFor(car.catalogCarId)) {
                val part = catalog.part(p.partId) ?: continue
                val last = repo.lastService(car.id, p.partId)
                val st = Due.compute(p, car.odometer, today, last?.odometer, last?.date)
                if (st.state == Due.NEAR || st.state == Due.PASSED) {
                    if (st.state == Due.PASSED) worst = Due.PASSED
                    lines.add("${car.title()} — ${part.nameAr}: ${Due.kmLine(st)}")
                }
            }
        }
        if (lines.isEmpty()) return 0
        ensureChannel(ctx)
        val body = if (lines.size == 1) lines[0] else lines.take(3).joinToString(" · ") +
            (if (lines.size > 3) " (+${lines.size - 3})" else "")
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (worst == Due.PASSED) "فيه صيانة عدّت ميعادها" else "فيه صيانة قربت")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(ctx).notify(REQ, n)
            1
        } catch (e: SecurityException) {
            0
        }
    }
}
