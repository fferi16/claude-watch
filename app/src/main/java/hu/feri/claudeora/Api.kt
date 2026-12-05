package hu.feri.claudeora

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime

/** Claude keret-lekérdezés + a belépési kulcs frissítése (az óra saját kulcspárjával). */
object Api {
    /** OAuth kliens-azonosító: local.properties → claude.clientId (nincs a repóban, lásd README). */
    val CLIENT_ID: String = BuildConfig.CLAUDE_CLIENT_ID
    const val AUTH_URL = "https://claude.com/cai/oauth/authorize"
    const val REDIRECT = "https://platform.claude.com/oauth/code/callback"
    const val SCOPE = "user:profile user:inference"
    private val TOKEN_URLS = listOf(
        "https://platform.claude.com/v1/oauth/token",
        "https://console.anthropic.com/v1/oauth/token",
    )
    private const val USAGE_URL = "https://api.anthropic.com/api/oauth/usage"
    private const val UA = "claude-watch/1.0"

    class HttpError(val code: Int, msg: String) : Exception(msg)

    private fun http(url: String, method: String, body: String?, bearer: String?): String {
        val con = URL(url).openConnection() as HttpURLConnection
        con.requestMethod = method
        con.connectTimeout = 15_000
        con.readTimeout = 20_000
        con.setRequestProperty("User-Agent", UA)
        if (bearer != null) {
            con.setRequestProperty("Authorization", "Bearer $bearer")
            con.setRequestProperty("anthropic-beta", "oauth-2025-04-20")
        }
        if (body != null) {
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json")
            con.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = con.responseCode
        val text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        con.disconnect()
        if (code !in 200..299) throw HttpError(code, "HTTP $code: ${text.take(200)}")
        return text
    }

    private fun tokenCall(c: Context, body: String) {
        var last: Exception? = null
        for (u in TOKEN_URLS) {
            try {
                val j = JSONObject(http(u, "POST", body, null))
                Store.saveToken(c, j.getString("access_token"), j.optString("refresh_token").ifEmpty { null },
                    System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000)
                return
            } catch (e: HttpError) {
                last = e
                if (e.code != 404 && e.code != 405) break
            }
        }
        throw last ?: IllegalStateException("token request failed")
    }

    /** Bejelentkezés (PKCE): a böngészőben kapott kód becserélése kulcspárra. */
    fun exchange(c: Context, code: String, state: String, verifier: String) {
        tokenCall(c, JSONObject().put("grant_type", "authorization_code").put("code", code).put("state", state)
            .put("client_id", CLIENT_ID).put("redirect_uri", REDIRECT).put("code_verifier", verifier).toString())
        Store.clearError(c)
    }

    /** Új access kulcs a refresh kulccsal. A szerver új refresh kulcsot is ad (forgatás) – azt is elmentjük. */
    fun refresh(c: Context) {
        val rt = Store.refreshToken(c) ?: throw IllegalStateException("no refresh token")
        tokenCall(c, JSONObject().put("grant_type", "refresh_token").put("refresh_token", rt)
            .put("client_id", CLIENT_ID).toString())
    }

    private fun validAccess(c: Context): String {
        val a = Store.accessToken(c)
        if (a != null && Store.expiresAtMs(c) - System.currentTimeMillis() > 120_000) return a
        refresh(c)
        return Store.accessToken(c)!!
    }

    private fun parseMs(iso: String?): Long =
        if (iso.isNullOrEmpty() || iso == "null") 0 else OffsetDateTime.parse(iso).toInstant().toEpochMilli()

    private fun pct(w: JSONObject?): Float {
        if (w == null) return 0f
        val p = w.optDouble("utilization_precise", Double.NaN)
        return (if (p.isNaN()) w.optDouble("utilization", 0.0) else p).toFloat()
    }

    fun fetchUsage(c: Context): Store.Usage {
        val text = try {
            http(USAGE_URL, "GET", null, validAccess(c))
        } catch (e: HttpError) {
            if (e.code != 401) throw e
            refresh(c)                                  // lejárt közben – egyszer újrapróbáljuk
            http(USAGE_URL, "GET", null, Store.accessToken(c))
        }
        val j = JSONObject(text)
        val h5 = j.optJSONObject("five_hour")
        val wk = j.optJSONObject("seven_day")
        return Store.Usage(
            pct(h5), parseMs(h5?.optString("resets_at")),
            pct(wk), parseMs(wk?.optString("resets_at")),
            System.currentTimeMillis(),
        )
    }
}
