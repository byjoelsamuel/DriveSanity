package io.github.byjoelsamuel.drivesanity.map

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.LruCache
import io.github.byjoelsamuel.drivesanity.nav.Http
import io.github.byjoelsamuel.drivesanity.nav.Services
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.floor
import org.json.JSONObject

/**
 * Map tiles, fetched as needed, kept on disk for a week and in memory. Only tiles on screen are asked for. The data is
 * OpenStreetMap's, from OpenFreeMap (free, with no key and no limit on use), and [TileArt] draws it in the app's own
 * dark style. The data stops at zoom 14; closer in, a piece of the zoom 14 tile is drawn bigger, so zooming in needs
 * nothing new from the internet.
 *
 * Map data © OpenStreetMap contributors, © OpenMapTiles.
 */
object Tiles {
    private const val DAY_MS = 24L * 3600 * 1000
    private const val WEEK_MS = 7 * DAY_MS

    /** An out-of-date tile is still better than a blank map with no signal, so they're kept well past a week. */
    private const val KEEP_MS = 60 * DAY_MS
    private const val MOST_BYTES = 120L * 1024 * 1024
    private const val DEEPEST = 14
    private const val SIZE = 512
    private const val RETRY_MS = 30_000L

    private var dir: File? = null

    val attribution: String get() = "OpenFreeMap © OpenMapTiles © OpenStreetMap"

    /** Throws away every saved tile, in memory and on disk; they're fetched again as the map needs them. */
    fun clear(context: Context) {
        memory.evictAll()
        shapes.evictAll()
        names.evictAll()
        failedAt.clear()
        loading.clear()
        File(context.cacheDir, "tiles").deleteRecursively()
    }

    /** What the saved tiles take on disk, in bytes. */
    fun cacheBytes(context: Context): Long = File(context.cacheDir, "tiles").walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /**
     * Deletes tiles nobody has looked at for [KEEP_MS], and the oldest ones past [most] bytes, so the cache can't grow
     * for ever. Returns how many went.
     */
    internal fun prune(root: File, nowMs: Long = System.currentTimeMillis(), most: Long = MOST_BYTES): Int {
        val files = root.walkBottomUp().filter { it.isFile }.sortedByDescending { it.lastModified() }.toList()
        var total = 0L
        return files.count {
            total += it.length()
            (total > most || nowMs - it.lastModified() > KEEP_MS) && it.delete()
        }
    }

    private val memory = object : LruCache<String, Bitmap>(80 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** The shapes and names of the last few tiles read; one feeds many drawn tiles when zoomed in. */
    private val shapes = LruCache<String, TileShapes>(10)
    private val names = LruCache<String, List<MapLabel>>(80)
    private val reading = Any()
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val pool = Executors.newFixedThreadPool(2) { Thread(it, "tiles").apply { isDaemon = true } }

    fun init(context: Context) {
        if (dir != null) return
        val root = File(context.cacheDir, "tiles")
        dir = root
        pool.execute {
            runCatching {
                // Versions before 1.6 kept ready-made pictures here, which nothing reads any more.
                root.listFiles { f -> f.isDirectory && Regex("c\\d+").matches(f.name) }?.forEach { it.deleteRecursively() }
                prune(root)
            }
        }
    }

    /** The tile if it's ready; otherwise null, and it gets fetched in the background. */
    fun get(z: Int, x: Int, y: Int): Bitmap? {
        val n = 1 shl z
        if (y !in 0 until n) return null
        val wx = ((x % n) + n) % n
        val key = "$z/$wx/$y"
        memory.get(key)?.let { return it }
        val failed = failedAt[key]
        if (failed != null && SystemClock.elapsedRealtime() - failed < RETRY_MS) return null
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
        val key = "$z/$wx/$y"
        memory.get(key)?.let { return it }
        val failed = failedAt[key]
        if (failed != null && SystemClock.elapsedRealtime() - failed < RETRY_MS) return null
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

    /** The names in the map between two map pixels at [z], the ones that matter most first. Only from tiles already read. */
    fun labels(z: Int, left: Double, top: Double, right: Double, bottom: Double): List<MapLabel> {
        val sz = minOf(z, DEEPEST)
        val t = Geo.TILE.toDouble() * (1 shl (z - sz))
        val n = 1 shl sz
        val out = ArrayList<MapLabel>()
        for (x in floor(left / t).toInt()..floor(right / t).toInt()) {
            for (y in floor(top / t).toInt()..floor(bottom / t).toInt()) {
                names.get("$sz/${((x % n) + n) % n}/$y")?.filterTo(out) { it.fromZoom <= z }
            }
        }
        out.sortBy { it.rank }
        return out
    }

    private fun load(key: String, z: Int, x: Int, y: Int) {
        try {
            val sz = minOf(z, DEEPEST)
            val sx = x shr (z - sz)
            val sy = y shr (z - sz)
            memory.put(key, TileArt.draw(shapesFor(sz, sx, sy), sz, sx, sy, z, x, y, SIZE))
            failedAt.remove(key)
        } catch (_: Exception) {
            failedAt[key] = SystemClock.elapsedRealtime()
        } finally {
            loading.remove(key)
        }
    }

    /** One at a time, so two pieces of the same tile don't fetch it twice. */
    private fun shapesFor(z: Int, x: Int, y: Int): TileShapes = synchronized(reading) {
        val key = "$z/$x/$y"
        shapes.get(key)?.let { return it }
        val failed = failedAt["s$key"]
        if (failed != null && SystemClock.elapsedRealtime() - failed < RETRY_MS) throw IOException("asked just now")
        val file = File(dir, "v$key.pbf.gz")
        try {
            val packed = saved(file) { pack(fetch(z, x, y)) }
            val read = try {
                TileArt.shapes(GZIPInputStream(packed.inputStream()).use { it.readBytes() }, z, x, y)
            } catch (e: Exception) {
                file.delete() // a half-written or broken file would otherwise leave a hole in the map for a week
                throw e
            }
            shapes.put(key, read)
            names.put(key, read.labels)
            failedAt.remove("s$key")
            return read
        } catch (e: Exception) {
            failedAt["s$key"] = SystemClock.elapsedRealtime()
            throw e
        }
    }

    private fun pack(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(bytes) } }.toByteArray()

    private var template: String? = null
    private var templateFrom: String? = null
    private var templateMs = 0L

    /**
     * Fetches one tile. The address changes about once a week as the map is updated, so the service's own description
     * of it is read once a day.
     */
    private fun fetch(z: Int, x: Int, y: Int): ByteArray {
        val from = Services.url(Services.Kind.TILES)
        val now = System.currentTimeMillis()
        if (template == null || from != templateFrom || now - templateMs !in 0 until DAY_MS) {
            template = if ("{z}" in from) from else template(String(Http.get(from)))
            templateFrom = from
            templateMs = now
        }
        return try {
            Http.get(address(template!!, z, x, y))
        } catch (e: IOException) {
            if (now - templateMs > 3600_000L) template = null // perhaps the map moved on; look again next time
            throw e
        }
    }

    /** The tile address in a TileJSON description. */
    internal fun template(json: String): String =
        JSONObject(json).getJSONArray("tiles").getString(0).also { require(it.startsWith("https://") && "{z}" in it) }

    internal fun address(template: String, z: Int, x: Int, y: Int): String =
        template.replace("{z}", z.toString()).replace("{x}", x.toString()).replace("{y}", y.toString())
}
