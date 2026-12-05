package hu.feri.claudeora

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * Mit kap az óralap (RANGED_VALUE):
 *   value  = a keret %-a (0–100)
 *   title  = „63%”            (kész szöveg, így az óralapnak nem kell számot formáznia)
 *   text   = nullázás ideje: „12:39” vagy heti „H 10:59”
 *   min    = -1 a nullázás utáni 60 mp-ben (a figura ekkor felugrik), egyébként 0
 * A figura alvó állapota: value >= 100 (az óralap dönti el).
 */

private val HM = DateTimeFormatter.ofPattern("HH:mm")

private fun fmtReset(c: Context, ms: Long, withDay: Boolean): String {
    if (ms <= 0) return "--:--"
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return if (withDay) "${c.resources.getStringArray(R.array.days_short)[t.dayOfWeek.value - 1]} ${t.format(HM)}" else t.format(HM)
}

private fun tap(c: Context): PendingIntent = PendingIntent.getActivity(
    c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
)

private fun build(c: Context, type: ComplicationType, weekly: Boolean, preview: Boolean): ComplicationData? {
    val u = if (preview) Store.Usage(63f, 0, 24f, 0, 0) else Store.usage(c)
    val raw = when {
        u == null -> 0f
        weekly -> u.wk
        else -> u.h5
    }
    val value = raw.coerceIn(0f, 100f)
    val title = if (u == null) "--" else "${Math.round(raw)}%"
    val reset = when {
        preview -> if (weekly) "${c.resources.getStringArray(R.array.days_short)[0]} 10:59" else "12:39"
        u == null -> "--:--"
        else -> fmtReset(c, if (weekly) u.wkResetMs else u.h5ResetMs, weekly)
    }
    val jumping = !weekly && !preview && Store.jumpUntilMs(c) > System.currentTimeMillis()
    val desc = PlainComplicationText.Builder(
        c.getString(if (weekly) R.string.cx_desc_week else R.string.cx_desc_5h, title, reset)
    ).build()

    return when (type) {
        ComplicationType.RANGED_VALUE ->
            RangedValueComplicationData.Builder(value, if (jumping) -1f else 0f, 100f, desc)
                .setTitle(PlainComplicationText.Builder(title).build())
                .setText(PlainComplicationText.Builder(reset).build())
                .setTapAction(tap(c))
                .build()
        ComplicationType.SHORT_TEXT ->
            ShortTextComplicationData.Builder(PlainComplicationText.Builder(title).build(), desc)
                .setTitle(PlainComplicationText.Builder(reset).build())
                .setTapAction(tap(c))
                .build()
        else -> null
    }
}

class FiveHourComplication : ComplicationDataSourceService() {
    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        listener.onComplicationData(build(this, request.complicationType, weekly = false, preview = false))
    }
    override fun getPreviewData(type: ComplicationType) = build(this, type, weekly = false, preview = true)
}

class WeeklyComplication : ComplicationDataSourceService() {
    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        listener.onComplicationData(build(this, request.complicationType, weekly = true, preview = false))
    }
    override fun getPreviewData(type: ComplicationType) = build(this, type, weekly = true, preview = true)
}
