package hu.feri.claudeora

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester

/** A teljes logika: lekérdezés, rezgés, nullázás-ébresztő, óralap frissítése. */
object Engine {
    private const val JOB_ID = 4711
    const val ACTION_RESET = "hu.feri.claudeora.RESET"
    const val ACTION_JUMP_END = "hu.feri.claudeora.JUMP_END"
    const val JUMP_MS = 60_000L

    /** Lekérdez és mindent frissít. Háttérszálon hívandó. */
    fun refreshNow(c: Context) {
        Store.importIfPresent(c)
        if (!Store.hasToken(c)) {
            Store.setError(c, c.getString(R.string.err_no_token))
            updateFaces(c); return
        }
        val prev = Store.usage(c)
        try {
            val u = Api.fetchUsage(c)
            Store.saveUsage(c, u)
            // „betelt” rezgés csak átmenetkor (nem minden lekérdezésnél)
            if (u.h5 >= 100f && (prev == null || prev.h5 < 100f)) vibrate(c, full = true)
            else if (u.wk >= 100f && (prev == null || prev.wk < 100f)) vibrate(c, full = true)
            scheduleResetAlarm(c, u)
        } catch (e: Exception) {
            Store.setError(c, e.message ?: e.javaClass.simpleName)
        }
        updateFaces(c)
    }

    fun updateFaces(c: Context) {
        for (cls in listOf(FiveHourComplication::class.java, WeeklyComplication::class.java)) {
            ComplicationDataSourceUpdateRequester.create(c, ComponentName(c, cls)).requestUpdateAll()
        }
    }

    /** 15 percenként, csak ha van hálózat; újraindítás után is megmarad. */
    fun schedulePeriodic(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(c, UsageJobService::class.java))
                .setPeriodic(15 * 60_000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()
        )
    }

    private fun pending(c: Context, action: String) = PendingIntent.getBroadcast(
        c, action.hashCode(), Intent(c, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Pontosan a nullázás pillanatára (+15 s) ébresztő – internet nélkül is rezeg. */
    fun scheduleResetAlarm(c: Context, u: Store.Usage) {
        val next = listOf(u.h5ResetMs, u.wkResetMs).filter { it > System.currentTimeMillis() }.minOrNull() ?: return
        val am = c.getSystemService(AlarmManager::class.java)
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next + 15_000, pending(c, ACTION_RESET))
    }

    fun onResetAlarm(c: Context) {
        val now = System.currentTimeMillis()
        Store.usage(c)?.let { u ->
            // azonnal üres gyűrű, a pontos érték a következő lekérdezéssel jön
            Store.saveUsage(c, u.copy(
                h5 = if (u.h5ResetMs <= now) 0f else u.h5,
                wk = if (u.wkResetMs <= now) 0f else u.wk,
            ))
        }
        Store.setJumpUntil(c, now + JUMP_MS)
        vibrate(c, full = false)
        updateFaces(c)
        c.getSystemService(AlarmManager::class.java)
            .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + JUMP_MS + 500, pending(c, ACTION_JUMP_END))
    }

    fun vibrate(c: Context, full: Boolean) {
        val v = c.getSystemService(VibratorManager::class.java).defaultVibrator
        val effect = if (full)
            VibrationEffect.createWaveform(longArrayOf(0, 450, 180, 450), -1)          // két hosszú: betelt
        else
            VibrationEffect.createWaveform(longArrayOf(0, 70, 90, 70, 90, 220), -1)    // vidám hármas: nullázás
        v.vibrate(effect)
    }
}
