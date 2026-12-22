package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.DataInputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * The night drive behind the Midnight screen: ten seconds recorded in TORCS, an open-source racing game, joined end to
 * start (licenses/Midnight-footage.txt says whose work is in it). It's a run of WebP pictures in one asset:
 * "DSF1", how many there are, the size of each, then the pictures themselves.
 *
 * The first picture is read straight away, so the screen is never empty. The rest are only loaded once the car moves,
 * and are decoded on a thread of their own into two bitmaps that take turns, so drawing never waits for one.
 */
class NightFootage(context: Context) {
    private val assets = context.applicationContext.assets
    private var start = IntArray(0)
    private var sizes = IntArray(0)

    // Only touched while holding [this].
    private var shown: Bitmap? = null
    private var other: Bitmap? = null
    private var otherReady = false
    private var decoding = false
    private var broken = false

    // Only touched by the decoding thread.
    private var file: ByteArray? = null

    private var at = 0f
    private var asked = 0

    /** How many pictures there are; 0 until the first one has been asked for. */
    val count get() = sizes.size

    /** The picture to draw now, after moving on by [step] pictures. 0 keeps it still. Null if it can't be read. */
    @Synchronized
    fun next(step: Float): Bitmap? {
        if (shown == null && !broken) first()
        if (broken || step <= 0f) return shown
        at = (at + step) % count
        if (otherReady) {
            val t = shown
            shown = other
            other = t
            otherReady = false
        }
        // The one the next frame will want, so it's ready by then.
        val want = (at + step).toInt() % count
        if (want != asked && !decoding && !otherReady) {
            asked = want
            decoding = true
            worker.execute { decode(want) }
        }
        return shown
    }

    private fun first() {
        try {
            DataInputStream(assets.open(ASSET).buffered()).use { d ->
                check(d.readInt() == MAGIC) { "not a footage file" }
                sizes = IntArray(d.readInt()) { d.readInt() }
                start = IntArray(sizes.size)
                var p = 8 + sizes.size * 4
                for (i in sizes.indices) {
                    start[i] = p
                    p += sizes[i]
                }
                val bytes = ByteArray(sizes[0]).also { d.readFully(it) }
                shown = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inMutable = true })
            }
        } catch (_: Exception) {
            // The screen goes on without it, on a plain dark background.
        }
        broken = shown == null
    }

    private fun decode(i: Int) {
        val into = synchronized(this) { other }
        val made = try {
            val all = file ?: assets.open(ASSET).use { it.readBytes() }.also { file = it }
            BitmapFactory.decodeByteArray(all, start[i], sizes[i], BitmapFactory.Options().apply { inMutable = true; inBitmap = into })
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
        synchronized(this) {
            decoding = false
            if (made == null) {
                broken = true // stays on the last good picture
            } else {
                other = made
                otherReady = true
            }
        }
    }

    companion object {
        const val ASSET = "midnight.frames"
        private const val MAGIC = 0x44534631 // "DSF1"

        private val worker = ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, LinkedBlockingQueue()) { r ->
            Thread(r, "night-footage").apply { isDaemon = true }
        }.apply { allowCoreThreadTimeOut(true) }

        /** Pictures a second at [mps]: still when the car is, about real speed in town, capped at what's smooth to decode. */
        fun rate(mps: Float?): Float = if (mps == null || mps < 0.6f) 0f else (7f + mps * 0.5f).coerceAtMost(28f)
    }
}
