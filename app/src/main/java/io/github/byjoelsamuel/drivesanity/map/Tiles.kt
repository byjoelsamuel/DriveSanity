package io.github.byjoelsamuel.drivesanity.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.SystemClock
import android.util.LruCache
import io.github.byjoelsamuel.drivesanity.nav.Http
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Map tiles, fetched as needed, kept on disk for a week and in memory. Only tiles on screen are
 * asked for. They're OpenStreetMap's standard tiles, turned into a dark grey version here. (CARTO's
 * ready-made dark tiles were tried and need an API key, so they're not used.)
 *
 * Map data © OpenStreetMap contributors.
 */
object Tiles {
    private const val CLASSIC_URL = "https://tile.openstreetmap.org/%d/%d/%d.png"
    private const val WEEK_MS = 7L * 24 * 3600 * 1000

    /** An out-of-date tile is still better than a blank map with no signal, so they're kept well past a week. */
    private const val KEEP_MS = 60L * 24 * 3600 * 1000

    private var dir: File? = null

    val attribution: String get() = "© OpenStreetMap"

    /** Throws away every saved tile, in memory and on disk; they're fetched again as the map needs them. */
    fun clear(context: Context) {
        memory.evictAll()
        failedAt.clear()
        loading.clear()
        File(context.cacheDir, "tiles").deleteRecursively()
    }

    /** What the saved tiles take on disk, in bytes. */
    fun cacheBytes(context: Context): Long = File(context.cacheDir, "tiles").walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Deletes tiles nobody has looked at for [KEEP_MS], so the cache can't grow for ever. Returns how many went. */
    internal fun prune(root: File, nowMs: Long = System.currentTimeMillis()): Int =
        root.walkBottomUp().filter { it.isFile && nowMs - it.lastModified() > KEEP_MS }.count { it.delete() }

    private val memory = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val pool = Executors.newFixedThreadPool(2) { Thread(it, "tiles").apply { isDaemon = true } }

    /**
     * Inverts brightness and squeezes it into a dark range: land goes near-black, roads stay
     * dark with lighter edges, labels come out light grey. A touch of blue keeps it from
     * looking flat.
     */
    private val darken = ColorMatrixColorFilter(ColorMatrix().apply {
        val k = 0.5f
        fun row(base: Float) = floatArrayOf(-k * 0.299f, -k * 0.587f, -k * 0.114f, 0f, base + 255f * k)
        set(row(16f) + row(18f) + row(24f) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    })

    fun init(context: Context) {
        if (dir != null) return
        val root = File(context.cacheDir, "tiles")
        dir = root
        pool.execute { runCatching { prune(root) } }
    }

    /** The tile if it's ready; otherwise null, and it gets fetched in the background. */
    fun get(z: Int, x: Int, y: Int): Bitmap? {
        val n = 1 shl z
        if (y !in 0 until n) return null
        val wx = ((x % n) + n) % n
        val key = "c$z/$wx/$y"
        memory.get(key)?.let { return it }
        val failed = failedAt[key]
        if (failed != null && SystemClock.elapsedRealtime() - failed < 30_000) return null
        if (dir == null || !loading.add(key)) return null
        pool.execute { load(key, z, wx, y) }
        return null
    }

    /**
     * The tile, fetched on this thread if it isn't saved yet, for pictures that are drawn once rather than
     * frame by frame. Null if it can't be had. Never call it on the main thread.
     */
    fun now(z: Int, x: Int, y: Int): Bitmap? {
        val n = 1 shl z
        if (y !in 0 until n || dir == null) return null
        val wx = ((x % n) + n) % n
        val key = "c$z/$wx/$y"
        memory.get(key)?.let { return it }
        val failed = failedAt[key]
        if (failed != null && SystemClock.elapsedRealtime() - failed < 30_000) return null
        load(key, z, wx, y)
        return memory.get(key)
    }

    /** What's in [file] if it's under a week old, else a fresh copy from [fetch], else (no signal) the old one after all. */
    internal fun saved(file: File, nowMs: Long = System.currentTimeMillis(), fetch: () -> ByteArray): ByteArray {
        if (file.exists() && nowMs - file.lastModified() < WEEK_MS) return file.readBytes()
        val fresh = try {
            fetch()
        } catch (e: IOException) {
            if (file.exists()) return file.readBytes()
            throw e
        }
        // A full disk shouldn't stop the tile being drawn.
        runCatching {
            file.parentFile?.mkdirs()
            file.writeBytes(fresh)
        }
        return fresh
    }

    private fun load(key: String, z: Int, x: Int, y: Int) {
        try {
            val file = File(dir, "$key.png")
            val bytes = saved(file) { Http.get(CLASSIC_URL.format(z, x, y)) }
            val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (src == null) {
                file.delete() // a half-written or broken file would otherwise leave a hole in the map for a week
                error("bad tile")
            }
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888).also {
                Canvas(it).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = darken })
                src.recycle()
            }
            memory.put(key, out)
            failedAt.remove(key)
        } catch (_: Exception) {
            failedAt[key] = SystemClock.elapsedRealtime()
        } finally {
            loading.remove(key)
        }
    }
}
