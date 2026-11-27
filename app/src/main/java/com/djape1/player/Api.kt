package com.djape1.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Ο σύνδεσμος πρόσκλησης χωρισμένος σε διεύθυνση σταθμού και κωδικό. */
data class Invite(val base: String, val token: String) {
    val stream: String get() = "$base/s/$token.mp3"
    val now: String get() = "$base/n/$token"
    fun cover(v: String): String = "$base/c/$token?v=" + URLEncoder.encode(v, "UTF-8")
    val link: String get() = "$base/l/$token"
}

object LinkParser {
    private val RE = Regex("""^(https?://[^/\s?#]+)/(?:l|s|n|c)/([A-Za-z0-9_-]{20,64})(?:\.mp3)?/?(?:[?#].*)?$""")

    /** Δέχεται τον σύνδεσμο της σελίδας (/l/…) ή το stream URL (/s/….mp3). */
    fun parse(input: String?): Invite? {
        val s = input?.trim() ?: return null
        val m = RE.matchEntire(s) ?: return null
        return Invite(m.groupValues[1].trimEnd('/'), m.groupValues[2])
    }
}

/** Τι εκπέμπεται τώρα. Τα πεδία που ο διαχειριστής δεν επιτρέπει έρχονται null. */
data class NowInfo(
    val station: String,
    val onAir: Boolean,
    val id: String,
    val title: String?,
    val artist: String?,
    val album: String?,
    val genre: String?,
    val keyText: String?,
    val keyHue: Float,
    val hasCover: Boolean,
    val zone: String?
)

class ApiException(val code: Int) : Exception("HTTP $code")

object Api {
    private const val UA = "DjApe1-Android/1.0"

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Cache-Control", "no-cache")
        return c
    }

    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) optString(k) else null

    fun fetchNow(inv: Invite): NowInfo {
        val c = open(inv.now)
        try {
            val code = c.responseCode
            if (code != 200) throw ApiException(code)
            val j = JSONObject(c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            return NowInfo(
                station = j.optString("station", "Dj Ape1"),
                onAir = j.optBoolean("onAir", false),
                id = j.optString("id", ""),
                title = j.str("title"),
                artist = j.str("artist"),
                album = j.str("album")?.ifBlank { null },
                genre = j.str("genre")?.ifBlank { null },
                keyText = j.str("keyText")?.ifBlank { null },
                keyHue = j.optDouble("keyHue", 0.0).toFloat(),
                hasCover = j.optBoolean("cover", false),
                zone = j.str("zone")?.ifBlank { null }
            )
        } finally {
            c.disconnect()
        }
    }

    /** Επιστρέφει το εξώφυλλο ή null όταν δεν υπάρχει. */
    fun fetchCover(inv: Invite, id: String): Bitmap? {
        val c = open(inv.cover(id))
        try {
            if (c.responseCode != 200) return null
            val bytes = c.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1024) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } finally {
            c.disconnect()
        }
    }
}

/** Κοινή κατάσταση ανάμεσα στην υπηρεσία αναπαραγωγής και την οθόνη (ίδια διεργασία). */
object Hub {
    @Volatile var playing = false
    @Volatile var status = "Έτοιμο"
    @Volatile var bad = false
    val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun update(playing: Boolean, status: String, bad: Boolean = false) {
        this.playing = playing; this.status = status; this.bad = bad
        main.post { listeners.forEach { it() } }
    }
}
