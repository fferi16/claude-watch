package hu.feri.claudeora

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.io.File

/** Minden állapot az app privát tárolójában (más app nem éri el). */
object Store {
    private fun p(c: Context): SharedPreferences = c.getSharedPreferences("ora", Context.MODE_PRIVATE)

    // --- belépési kulcs --------------------------------------------------------
    fun accessToken(c: Context): String? = p(c).getString("access", null)
    fun refreshToken(c: Context): String? = p(c).getString("refresh", null)
    fun expiresAtMs(c: Context): Long = p(c).getLong("expires", 0)
    fun hasToken(c: Context) = refreshToken(c) != null || accessToken(c) != null

    fun saveToken(c: Context, access: String, refresh: String?, expiresAtMs: Long) {
        p(c).edit().putString("access", access).apply {
            if (refresh != null) putString("refresh", refresh)
        }.putLong("expires", expiresAtMs).apply()
    }

    /**
     * A PC-ről `run-as`-szal betett `files/import.json` (access_token, refresh_token, expires_at [s])
     * átvétele, majd a fájl törlése.
     */
    fun importIfPresent(c: Context): Boolean {
        val f = File(c.filesDir, "import.json")
        if (!f.exists()) return false
        return try {
            val j = JSONObject(f.readText())
            saveToken(c, j.getString("access_token"), j.optString("refresh_token").ifEmpty { null },
                (j.optDouble("expires_at", 0.0) * 1000).toLong())
            true
        } catch (e: Exception) {
            setError(c, "import: ${e.message}")
            false
        } finally {
            f.delete()
        }
    }

    // --- keretadatok ------------------------------------------------------------
    data class Usage(
        val h5: Float, val h5ResetMs: Long,
        val wk: Float, val wkResetMs: Long,
        val fetchedAtMs: Long,
    )

    fun usage(c: Context): Usage? {
        val s = p(c)
        if (!s.contains("h5")) return null
        return Usage(s.getFloat("h5", 0f), s.getLong("h5r", 0), s.getFloat("wk", 0f), s.getLong("wkr", 0), s.getLong("fat", 0))
    }

    fun saveUsage(c: Context, u: Usage) {
        p(c).edit().putFloat("h5", u.h5).putLong("h5r", u.h5ResetMs)
            .putFloat("wk", u.wk).putLong("wkr", u.wkResetMs).putLong("fat", u.fetchedAtMs)
            .remove("err").apply()
    }

    // --- figura hangulata: felugrás nullázáskor ----------------------------------
    fun jumpUntilMs(c: Context): Long = p(c).getLong("jump", 0)
    fun setJumpUntil(c: Context, ms: Long) = p(c).edit().putLong("jump", ms).apply()

    // --- hiba (a főképernyő mutatja) ----------------------------------------------
    fun error(c: Context): String? = p(c).getString("err", null)
    fun setError(c: Context, msg: String) = p(c).edit().putString("err", msg).apply()
    fun clearError(c: Context) = p(c).edit().remove("err").apply()
}
