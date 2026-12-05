package hu.feri.claudeora

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 15 percenkénti háttér-lekérdezés. */
class UsageJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            Engine.refreshNow(applicationContext)
            jobFinished(params, false)
        }.start()
        return true
    }
    override fun onStopJob(params: JobParameters) = true
}

/** Nullázás pillanata és a felugrás vége. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val app = c.applicationContext
        when (intent.action) {
            Engine.ACTION_RESET -> {
                Engine.onResetAlarm(app)
                val pr = goAsync()
                Thread {                       // pár mp múlva a pontos új érték a szerverről
                    try { Thread.sleep(20_000); Engine.refreshNow(app) } finally { pr.finish() }
                }.start()
            }
            Engine.ACTION_JUMP_END -> Engine.updateFaces(app)
        }
    }
}

/** Újraindítás / frissítés után újraütemez. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val app = c.applicationContext
        Engine.schedulePeriodic(app)
        val pr = goAsync()
        Thread { try { Engine.refreshNow(app) } finally { pr.finish() } }.start()
    }
}
