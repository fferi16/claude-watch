package hu.feri.claudeora

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Az app főképernyője – szándékosan más, mint a számlap: „műszerfal” két kártyával,
 * tempójelzővel (mennyi telt el az időablakból vs. mennyi fogyott) és várható végértékkel.
 */
class StatusView(c: Context) : View(c) {

    private val ink = Color.rgb(244, 240, 234)
    private val mute = Color.rgb(128, 122, 116)
    private val faint = Color.rgb(46, 40, 37)
    private val coral = Color.rgb(226, 120, 86)
    private val amber = Color.rgb(246, 176, 112)
    private val sand = Color.rgb(222, 200, 170)
    private val calm = Color.rgb(140, 196, 150)
    private val hot = Color.rgb(240, 96, 72)

    // Barlow (SIL OFL) – ugyanaz a betűcsalád, mint a számlapon
    private val cond: Typeface = c.resources.getFont(R.font.barlow_regular)
    private val condBold: Typeface = c.resources.getFont(R.font.barlow_semibold)
    private val light: Typeface = c.resources.getFont(R.font.barlow_light)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hm = DateTimeFormatter.ofPattern("HH:mm")
    private val days: Array<String> = c.resources.getStringArray(R.array.days_short)
    private fun str(id: Int, vararg a: Any) = context.getString(id, *a)

    var usage: Store.Usage? = null
    var error: String? = null
    var jumping = false
    var loading = false

    /** Tartalom magassága a szélesség arányában (görgethető). */
    fun contentHeight(w: Int) = (w * 1.78f).toInt()

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        setMeasuredDimension(w, contentHeight(w))
    }

    private fun text(cv: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
                     tf: Typeface = cond, align: Paint.Align = Paint.Align.CENTER, spacing: Float = 0f) {
        p.style = Paint.Style.FILL; p.shader = null
        p.color = color; p.textSize = size; p.typeface = tf; p.textAlign = align; p.letterSpacing = spacing
        cv.drawText(s, x, y, p)
    }

    // --- pixel-figura (ugyanaz a rács, mint a számlapon) ---------------------------
    private val sprite = arrayOf(
        "...############...",
        "...##.######.##...",
        ".################.",
        "...############...",
        "....#.#....#.#....",
    )

    private fun critter(cv: Canvas, cx: Float, cy: Float, px: Float, mood: String) {
        val ph = px * 2
        val col = when (mood) { "sleep" -> Color.rgb(150, 82, 60); "jump" -> Color.rgb(255, 170, 120); else -> coral }
        val x0 = cx - 18 * px / 2
        val y0 = cy - 5 * ph / 2 - if (mood == "jump") px * 4 else 0f
        p.shader = null; p.style = Paint.Style.FILL
        p.isAntiAlias = false                                    // éles pixelek, rések nélkül
        fun r(v: Float) = Math.round(v).toFloat()
        for (j in sprite.indices) for (i in sprite[j].indices) {
            val eye = mood == "sleep" && j == 1 && (i == 5 || i == 12)
            if (sprite[j][i] == '#' || eye) {
                p.color = col
                cv.drawRect(r(x0 + i * px), r(y0 + j * ph), r(x0 + (i + 1) * px), r(y0 + (j + 1) * ph), p)
            }
        }
        p.isAntiAlias = true
        if (mood == "sleep") {                                   // csukott szem
            p.color = Color.rgb(34, 20, 16)
            for (i0 in intArrayOf(4, 11)) cv.drawRect(x0 + i0 * px, y0 + ph * 1.55f, x0 + (i0 + 3) * px, y0 + ph * 1.8f, p)
            text(cv, "z", x0 + 18 * px + px * 2, y0 + ph * 0.5f, px * 5, Color.rgb(196, 120, 92), condBold)
            text(cv, "z", x0 + 18 * px + px * 6, y0 - ph * 0.6f, px * 4, Color.rgb(196, 120, 92), condBold)
        }
        if (mood == "jump") {                                    // szikrák
            p.color = Color.rgb(255, 220, 180)
            for ((sx, sy) in listOf(-13f to -1f, 13f to -3f, -11f to -6f, 12f to 2f)) {
                val x = cx + sx * px; val y = cy + sy * px
                cv.drawRect(x - px * 0.4f, y - px * 1.2f, x + px * 0.4f, y + px * 1.2f, p)
                cv.drawRect(x - px * 1.2f, y - px * 0.4f, x + px * 1.2f, y + px * 0.4f, p)
            }
        }
    }

    // --- egy keret-kártya ----------------------------------------------------------------
    private fun fmtLeft(ms: Long): String {
        if (ms <= 0) return str(R.string.left_now)
        val m = ms / 60_000
        val d = (m / 1440).toInt(); val h = ((m % 1440) / 60).toInt(); val mm = (m % 60).toInt()
        return when { d > 0 -> str(R.string.left_dh, d, h); h > 0 -> str(R.string.left_hm, h, mm); else -> str(R.string.left_m, mm) }
    }

    private fun card(cv: Canvas, w: Float, top: Float, label: String, used: Float, resetMs: Long,
                     windowMs: Long, accent: Int, withDay: Boolean) {
        val cx = w / 2
        val now = System.currentTimeMillis()
        text(cv, label, cx, top, w * 0.045f, accent, condBold, spacing = 0.18f)

        // nagy szám + kis %
        val num = used.roundToInt().toString()
        p.typeface = light; p.textSize = w * 0.2f
        val nw = p.measureText(num)
        text(cv, num, cx - w * 0.025f, top + w * 0.2f, w * 0.2f, ink, light)
        text(cv, "%", cx - w * 0.025f + nw / 2 + w * 0.012f, top + w * 0.13f, w * 0.06f, accent, cond, Paint.Align.LEFT)

        // sáv: kitöltés = fogyás, fehér vonás = eltelt idő
        val bx0 = w * 0.18f; val bx1 = w * 0.82f; val by = top + w * 0.255f; val bh = w * 0.026f
        p.shader = null; p.style = Paint.Style.FILL; p.color = faint
        cv.drawRoundRect(RectF(bx0, by, bx1, by + bh), bh / 2, bh / 2, p)
        val f = (used / 100f).coerceIn(0f, 1f)
        if (f > 0f) {
            p.shader = android.graphics.LinearGradient(bx0, 0f, bx1, 0f, accent, if (accent == coral) amber else sand,
                android.graphics.Shader.TileMode.CLAMP)
            cv.drawRoundRect(RectF(bx0, by, bx0 + max(bh, (bx1 - bx0) * f), by + bh), bh / 2, bh / 2, p)
            p.shader = null
        }
        val elapsed = if (resetMs > 0) (1f - (resetMs - now).toFloat() / windowMs).coerceIn(0f, 1f) else 0f
        val tx = bx0 + (bx1 - bx0) * elapsed
        p.color = ink
        cv.drawRect(tx - w * 0.004f, by - bh * 0.6f, tx + w * 0.004f, by + bh * 1.6f, p)

        // nullázás + visszaszámlálás
        val t = if (resetMs > 0) Instant.ofEpochMilli(resetMs).atZone(ZoneId.systemDefault()) else null
        val at = when { t == null -> "--:--"; withDay -> "${days[t.dayOfWeek.value - 1]} ${t.format(hm)}"; else -> t.format(hm) }
        text(cv, str(R.string.resets_in, at, fmtLeft(resetMs - now)), cx, by + bh + w * 0.075f, w * 0.048f, mute)

        // tempó → várható végérték
        val (msg, col) = when {
            resetMs <= 0 -> "" to mute
            elapsed < 0.05f -> str(R.string.pace_start) to mute
            else -> {
                val proj = (used / elapsed).roundToInt()
                when {
                    proj >= 100 -> str(R.string.pace_out) to hot
                    used > elapsed * 100f * 1.1f -> str(R.string.pace_brisk, proj) to amber
                    used < elapsed * 100f * 0.8f -> str(R.string.pace_calm, proj) to calm
                    else -> str(R.string.pace_ok, proj) to sand
                }
            }
        }
        if (msg.isNotEmpty()) text(cv, msg, cx, by + bh + w * 0.135f, w * 0.042f, col)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        cv.drawColor(Color.BLACK)
        val u = usage
        val mood = when { jumping -> "jump"; (u?.h5 ?: 0f) >= 100f -> "sleep"; else -> "awake" }
        critter(cv, w / 2, w * 0.15f, w * 0.0135f, mood)
        text(cv, "CLAUDE WATCH", w / 2, w * 0.26f, w * 0.038f, mute, condBold, spacing = 0.3f)

        if (u == null) {
            text(cv, str(if (loading) R.string.loading else R.string.no_data), w / 2, w * 0.5f, w * 0.06f, ink)
        } else {
            card(cv, w, w * 0.37f, str(R.string.card_5h), u.h5, u.h5ResetMs, 5 * 3_600_000L, coral, withDay = false)
            p.color = faint; cv.drawRect(w * 0.3f, w * 0.94f, w * 0.7f, w * 0.943f, p)
            card(cv, w, w * 1.04f, str(R.string.card_week), u.wk, u.wkResetMs, 7 * 86_400_000L, sand, withDay = true)
        }

        val y = w * 1.6f
        val upd = u?.let { Instant.ofEpochMilli(it.fetchedAtMs).atZone(ZoneId.systemDefault()).format(hm) }
        text(cv, if (loading) str(R.string.refreshing) else str(R.string.updated_tap, upd ?: "--:--"), w / 2, y, w * 0.04f, mute)
        text(cv, str(R.string.hold_relogin), w / 2, y + w * 0.05f, w * 0.034f, Color.rgb(90, 84, 78))
        error?.let { text(cv, "⚠ " + it.take(40), w / 2, y + w * 0.11f, w * 0.036f, hot) }
    }
}
