package io.github.byjoelsamuel.drivesanity.nav

import io.github.byjoelsamuel.drivesanity.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Plain HTTP for the free OpenStreetMap services. They ask every app to say who it is in the
 * User-Agent and to keep its traffic light, so requests go one at a time, and a server that says it has had enough is
 * left alone for as long as it asks.
 */
object Http {
    const val USER_AGENT = "DriveSanity/${BuildConfig.VERSION_NAME} (+https://github.com/byjoelsamuel/DriveSanity)"

    /** A server that asked to be left alone for a while, or turned the app away. */
    class Busy : IOException("the server is busy")

    private const val REST_MS = 5 * 60_000L
    private const val REFUSED_MS = 60 * 60_000L

    /** Until when each server is left alone, on the phone's clock. */
    private val resting = ConcurrentHashMap<String, Long>()

    /** How long to stay away after answer [code], given its Retry-After header in seconds; null if there's no need. */
    internal fun restFor(code: Int, retryAfter: String?): Long? = when (code) {
        429, 503 -> retryAfter?.trim()?.toLongOrNull()?.let { (it * 1000).coerceIn(10_000L, REFUSED_MS) } ?: REST_MS
        403 -> REFUSED_MS
        else -> null
    }

    /** What went wrong, in words for the screen. */
    fun words(e: Throwable?): String = when (e) {
        is Busy -> "the server is busy"
        is Services.Off -> "it's switched off for now"
        is IOException -> if (e.message?.startsWith("HTTP ") == true) "the server had a problem" else "no internet"
        else -> "the answer couldn't be read"
    }

    val io: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "net").apply { isDaemon = true } }

    fun get(url: String, timeoutMs: Int = 15_000): ByteArray = request(url, null, timeoutMs)

    fun post(url: String, form: String, timeoutMs: Int = 20_000): ByteArray = request(url, form, timeoutMs)

    /** Where [url] redirects to, or null if it doesn't. The page itself isn't read. */
    fun redirect(url: String, timeoutMs: Int = 15_000): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", USER_AGENT)
            return if (c.responseCode in 300..399) c.getHeaderField("Location") else null
        } finally {
            c.disconnect()
        }
    }

    private fun request(url: String, form: String?, timeoutMs: Int): ByteArray {
        val at = URL(url)
        if (System.currentTimeMillis() < (resting[at.host] ?: 0L)) throw Busy()
        val c = at.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", USER_AGENT)
            if (form != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                c.outputStream.use { it.write(form.toByteArray()) }
            }
            restFor(c.responseCode, c.getHeaderField("Retry-After"))?.let {
                resting[at.host] = System.currentTimeMillis() + it
                throw Busy()
            }
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }
}
