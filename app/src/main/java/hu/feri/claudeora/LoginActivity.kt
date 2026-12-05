package hu.feri.claudeora

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.WindowManager
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Bejelentkezés QR-kóddal / Sign-in with a QR code.
 *
 * 1. Az óra Wi‑Fi-t kér, és egy kis weboldalt szolgál ki a helyi hálózaton: http://IP:8765/<titok>/
 * 2. A QR-kód ezt a címet tartalmazza; a telefon megnyitja → „Claude belépés” gomb (PKCE, az óra által
 *    generált kóddal) → a Claude oldal kiír egy CODE#STATE kódot → visszamásolod az óra oldalára.
 * 3. Az óra becseréli a kódot kulcspárra. A titkos útvonal és a state ellenőrzés miatt csak az használhatja,
 *    aki a QR-t látja; a PKCE verifier sosem hagyja el az órát.
 */
class LoginActivity : Activity() {

    private val rnd = SecureRandom()
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    private fun random(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    private val verifier = b64(random(32))
    private val state = b64(random(32))
    private val pathKey = b64(random(12))
    private val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

    private lateinit var view: LoginView
    private lateinit var cm: ConnectivityManager
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var server: ServerSocket? = null
    @Volatile private var done = false
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)   // amíg a QR látszik
        view = LoginView(this)
        setContentView(view)
        if (Api.CLIENT_ID.isBlank()) { view.show(LoginView.St.ERROR, getString(R.string.login_no_client)); return }
        view.show(LoginView.St.WIFI, getString(R.string.login_wifi_wait))
        requestWifi()
    }

    override fun onDestroy() {
        super.onDestroy()
        done = true
        runCatching { server?.close() }
        netCallback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        ui.removeCallbacksAndMessages(null)
    }

    // --- Wi‑Fi: Wear OS Bluetooth-on át a telefonhoz kapcsolódik; a helyi hálóhoz Wi‑Fi kell -----------
    private fun requestWifi() {
        cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val ip = cm.getLinkProperties(network)?.linkAddresses
                    ?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                if (ip != null && server == null) startServer(ip)
            }
        }
        netCallback = cb
        cm.requestNetwork(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb,
        )
        ui.postDelayed({ if (server == null && !done) view.show(LoginView.St.ERROR, getString(R.string.login_no_wifi)) }, 30_000)
    }

    private fun startServer(ip: InetAddress) {
        val ss = try {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(ip, PORT)) }
        } catch (e: Exception) {
            ui.post { view.show(LoginView.St.ERROR, e.message ?: "server") }; return
        }
        server = ss
        val url = "http://${ip.hostAddress}:$PORT/$pathKey/"
        ui.post { view.showQr(url) }
        Thread {
            while (!done) {
                val s = try { ss.accept() } catch (e: Exception) { break }
                Thread { runCatching { handle(s) }; runCatching { s.close() } }.start()
            }
        }.start()
    }

    // --- nagyon kicsi HTTP szerver -------------------------------------------------------------------------
    private fun handle(s: Socket) {
        s.soTimeout = 15_000
        val inp = BufferedInputStream(s.getInputStream())
        fun line(): String {
            val sb = StringBuilder()
            while (true) { val b = inp.read(); if (b < 0 || b == '\n'.code) break; if (b != '\r'.code) sb.append(b.toChar()) }
            return sb.toString()
        }
        val req = line().split(" ")
        if (req.size < 2) return
        var len = 0
        while (true) {
            val h = line(); if (h.isEmpty()) break
            if (h.lowercase().startsWith("content-length:")) len = h.substringAfter(":").trim().toIntOrNull() ?: 0
        }
        val body = ByteArray(len.coerceAtMost(8192)).also { var r = 0; while (r < it.size) { val n = inp.read(it, r, it.size - r); if (n < 0) break; r += n } }
        val out = s.getOutputStream()
        val base = "/$pathKey/"
        when {
            req[0] == "GET" && req[1] == base -> send(out, 200, page(null))
            req[0] == "POST" && req[1] == base + "code" -> {
                val form = String(body).split("&").associate {
                    val (k, v) = (it.split("=", limit = 2) + "").let { p -> p[0] to p[1] }
                    k to URLDecoder.decode(v, "UTF-8")
                }
                send(out, 200, page(submit(form["code"].orEmpty())))
            }
            else -> send(out, 404, "<h1>404</h1>")
        }
    }

    /** A beillesztett „CODE#STATE” feldolgozása; visszaad egy üzenetet a weboldalnak. */
    private fun submit(raw: String): Pair<Boolean, String> {
        val (code, st) = raw.trim().split("#", limit = 2).let { it[0].trim() to it.getOrNull(1)?.trim() }
        if (code.isEmpty()) return false to getString(R.string.web_err, "empty")
        if (st != null && st != state) return false to getString(R.string.web_bad_state)
        ui.post { view.show(LoginView.St.WORKING, getString(R.string.login_working)) }
        return try {
            Api.exchange(applicationContext, code, state, verifier)
            Engine.refreshNow(applicationContext)
            done = true
            ui.post {
                view.show(LoginView.St.OK, getString(R.string.login_ok))
                Engine.vibrate(applicationContext, full = false)
                ui.postDelayed({ finish() }, 2500)
            }
            true to getString(R.string.web_ok)
        } catch (e: Exception) {
            ui.post { view.show(LoginView.St.ERROR, getString(R.string.login_failed) + "\n" + (e.message ?: "").take(60)) }
            false to getString(R.string.web_err, (e.message ?: e.javaClass.simpleName).take(200))
        }
    }

    private fun authUrl(): String {
        fun e(v: String) = URLEncoder.encode(v, "UTF-8").replace("+", "%20")
        return Api.AUTH_URL + "?code=true&client_id=${e(Api.CLIENT_ID)}&response_type=code" +
            "&redirect_uri=${e(Api.REDIRECT)}&scope=${e(Api.SCOPE)}&code_challenge=$challenge" +
            "&code_challenge_method=S256&state=${e(state)}"
    }

    private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun page(result: Pair<Boolean, String>?): String {
        val msg = result?.let { (ok, t) -> "<p class='${if (ok) "ok" else "err"}'>${esc(t)}</p>" } ?: ""
        val form = if (result?.first == true) "" else """
            <p>${esc(getString(R.string.web_step1))}</p>
            <a class='btn' href='${esc(authUrl())}' target='_blank' rel='noopener'>${esc(getString(R.string.web_step1_btn))}</a>
            <p>${esc(getString(R.string.web_step2))}</p>
            <form method='post' action='code'>
              <textarea name='code' rows='4' placeholder='${esc(getString(R.string.web_paste))}' autocomplete='off' autocapitalize='off' spellcheck='false'></textarea>
              <button class='btn' type='submit'>${esc(getString(R.string.web_send))}</button>
            </form>"""
        return """<!DOCTYPE html><html><head><meta charset='utf-8'>
<meta name='viewport' content='width=device-width,initial-scale=1'>
<title>${esc(getString(R.string.web_title))}</title>
<style>
 body{margin:0;padding:28px 22px;background:#141110;color:#f4f0ea;font:17px/1.5 system-ui,sans-serif;max-width:520px}
 h1{font-size:20px;letter-spacing:.12em;color:#e27856;margin:0 0 18px}
 .btn{display:block;width:100%;box-sizing:border-box;margin:10px 0 26px;padding:15px;border:0;border-radius:14px;
      background:linear-gradient(90deg,#e27856,#f6b070);color:#1a0f0a;font:600 17px system-ui;text-align:center;text-decoration:none}
 textarea{width:100%;box-sizing:border-box;padding:12px;border-radius:12px;border:1px solid #4a403a;background:#1e1a18;color:#f4f0ea;font:15px monospace}
 .ok{padding:14px;border-radius:12px;background:#203a26;color:#bfe8c8}
 .err{padding:14px;border-radius:12px;background:#43201a;color:#ffc4b4}
</style></head><body><h1>CLAUDE WATCH</h1>$msg$form</body></html>"""
    }

    private fun send(out: OutputStream, code: Int, html: String) {
        val b = html.toByteArray(Charsets.UTF_8)
        out.write(("HTTP/1.1 $code ${if (code == 200) "OK" else "Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${b.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(b); out.flush()
    }

    companion object { const val PORT = 8765 }
}

/** A bejelentkezés képernyője: QR-kód + rövid útmutató, vagy állapotüzenet. */
class LoginView(c: Context) : View(c) {
    enum class St { WIFI, QR, WORKING, OK, ERROR }

    private var st = St.WIFI
    private var msg = ""
    private var url = ""
    private var qr: Bitmap? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val semi: Typeface = c.resources.getFont(R.font.barlow_semibold)
    private val reg: Typeface = c.resources.getFont(R.font.barlow_regular)
    private val coral = Color.rgb(226, 120, 86)
    private val mute = Color.rgb(140, 134, 128)

    fun show(s: St, m: String) { st = s; msg = m; invalidate() }

    fun showQr(u: String) {
        url = u
        val m = QRCodeWriter().encode(u, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        val bmp = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888)
        for (y in 0 until m.height) for (x in 0 until m.width) bmp.setPixel(x, y, if (m[x, y]) Color.BLACK else Color.WHITE)
        qr = bmp
        show(St.QR, "")
    }

    private fun text(cv: Canvas, s: String, y: Float, size: Float, color: Int, tf: Typeface, spacing: Float = 0f) {
        p.color = color; p.textSize = size; p.typeface = tf; p.textAlign = Paint.Align.CENTER; p.letterSpacing = spacing
        cv.drawText(s, width / 2f, y, p)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        cv.drawColor(Color.BLACK)
        text(cv, context.getString(R.string.login_title), w * 0.17f, w * 0.045f, coral, semi, 0.2f)
        val q = qr
        if (st == St.QR && q != null) {
            val side = (w * 0.46f).toInt()
            val l = ((w - side) / 2).toInt(); val t = (w * 0.22f).toInt()
            p.isFilterBitmap = false
            cv.drawBitmap(q, null, Rect(l, t, l + side, t + side), p)
            text(cv, context.getString(R.string.login_scan), t + side + w * 0.075f, w * 0.05f, Color.WHITE, semi)
            text(cv, context.getString(R.string.login_same_wifi), t + side + w * 0.13f, w * 0.037f, mute, reg)
            return
        }
        val col = when (st) { St.OK -> Color.rgb(140, 196, 150); St.ERROR -> Color.rgb(240, 120, 96); else -> Color.WHITE }
        // több soros üzenet, kb. 26 karakteres sorokra tördelve
        val lines = msg.split("\n").flatMap { para ->
            para.split(" ").fold(mutableListOf("")) { acc, word ->
                if ((acc.last() + " " + word).trim().length > 26) acc.add(word) else acc[acc.size - 1] = (acc.last() + " " + word).trim()
                acc
            }
        }
        var y = w * 0.5f - (lines.size - 1) * w * 0.035f
        for (ln in lines) { text(cv, ln, y, w * 0.058f, col, if (st == St.OK) semi else reg); y += w * 0.07f }
    }
}
