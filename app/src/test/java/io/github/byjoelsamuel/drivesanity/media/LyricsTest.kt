package io.github.byjoelsamuel.drivesanity.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.SystemClock
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.MusicPainter
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.car.DashScreen
import java.io.File
import kotlin.math.abs
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lyrics on the Music screen: reading LRCLIB's answers, following the song, and the car's button. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LyricsTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private val lrc = """
        [ar:Someone]
        [00:12.50]First line of the verse
        [00:16.00]Second line, a bit longer than the first one
        [00:20.25][01:20.25]The chorus line
        [00:24.00]
        [00:27.8]After the break
    """.trimIndent()

    private fun song(positionMs: Long, playing: Boolean = true) = NowPlaying(
        title = "Night Drive (feat. Someone) - 2014 Remaster", artist = "The Band", album = "Roads", art = null, accent = Color.rgb(230, 80, 160),
        appIcon = null, appName = "YouTube Music", playing = playing, positionMs = positionMs, durationMs = 185_000,
        basedAtMs = SystemClock.elapsedRealtime(), speed = 1f, canPrev = true, canNext = true, pkg = "test",
    )

    @After
    fun tidy() {
        Lyrics.clearForTest()
        Prefs.setLyrics(ctx, false)
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
    }

    @Test
    fun lrcIsReadInTimeOrderWithGapsAndTheIntroAsANote() {
        val lines = Lyrics.parse(lrc)!!
        assertEquals("♪", lines[0].text) // the words start 12.5 s in
        assertEquals(0L, lines[0].atMs)
        assertEquals(Lyrics.Line(12_500, "First line of the verse"), lines[1])
        assertEquals(20_250L, lines[3].atMs)
        assertEquals("♪", lines[4].text) // an empty line is a gap
        assertEquals(27_800L, lines[5].atMs) // one decimal means tenths
        assertEquals(Lyrics.Line(80_250, "The chorus line"), lines.last()) // a line with two times appears twice
        assertNull(Lyrics.parse("just words, no times"))
        assertNull(Lyrics.parse(null))
    }

    @Test
    fun theCurrentLineIsTheLastOneThatHasStarted() {
        val lines = Lyrics.parse(lrc)!!
        assertEquals(0, Lyrics.indexAt(lines, 5_000))
        assertEquals(1, Lyrics.indexAt(lines, 12_500))
        assertEquals(1, Lyrics.indexAt(lines, 15_999))
        assertEquals(2, Lyrics.indexAt(lines, 16_000))
        assertEquals(lines.size - 1, Lyrics.indexAt(lines, 200_000))
    }

    @Test
    fun titlesAreShortenedAndUrlsCarryOnlyTheSong() {
        assertEquals("Night Drive", Lyrics.shortTitle("Night Drive (feat. Someone) - 2014 Remaster"))
        assertEquals("Plain", Lyrics.shortTitle("Plain"))
        assertEquals("(Untitled)", Lyrics.shortTitle("(Untitled)")) // nothing left after cutting, so it's kept
        val get = Lyrics.getUrl(song(0))
        assertTrue(get, get.startsWith("https://lrclib.net/api/get?track_name=Night+Drive+%28feat.+Someone%29+-+2014+Remaster&artist_name=The+Band&album_name=Roads&duration=185"))
        assertEquals("https://lrclib.net/api/search?track_name=Night+Drive+%28feat.+Someone%29+-+2014+Remaster&artist_name=The+Band", Lyrics.searchUrl(song(0)))
    }

    @Test
    fun fromSearchResultsTheTimedVersionClosestInLengthWins() {
        val results = JSONArray(
            """[{"duration":240,"syncedLyrics":"[00:01.00]long version"},
                {"duration":186,"syncedLyrics":null,"plainLyrics":"no times"},
                {"duration":184,"syncedLyrics":"[00:01.00]right one"}]""",
        )
        assertEquals("right one", Lyrics.pick(results, 185_000)!!.first { it.text != "♪" }.text)
        assertNull(Lyrics.pick(JSONArray("[]"), 185_000))
    }

    @Test
    fun theCarsFirstButtonOnMusicTurnsLyricsOnAndOff() {
        val car = TestCarContext.createCarContext(ctx)
        Prefs.setLayout(ctx, Prefs.Layout.MUSIC)
        fun first() = (DashScreen(car).onGetTemplate() as MapWithContentTemplate).actionStrip!!.actions.first()
        assertFalse(Prefs.lyrics(ctx))
        assertEquals("ic_lyrics", ctx.resources.getResourceEntryName(first().icon!!.icon!!.resId))
        first().onClickDelegate!!.sendClick(object : androidx.car.app.OnDoneCallback {})
        assertTrue(Prefs.lyrics(ctx))
        first().onClickDelegate!!.sendClick(object : androidx.car.app.OnDoneCallback {})
        assertFalse(Prefs.lyrics(ctx))
    }

    @Test
    fun linesGlideIntoPlaceAndTheMiddleOneIsBrightest() {
        Prefs.setLyrics(ctx, true)
        val painter = MusicPainter(ctx)
        val w = 1280
        val h = 480
        val r = RectF(0f, 0f, w.toFloat(), h.toFloat())
        fun frame(np: NowPlaying, clockMs: Long): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            painter.render(Canvas(bmp), r, np, true, clockMs, r)
            return bmp
        }
        Lyrics.setForTest(song(0), Lyrics.State.Ready(Lyrics.parse(lrc)!!))
        // Settled on the second line.
        var clock = 10_000L
        val settled = frame(song(17_000), clock)
        // The song moves to the chorus: a few frames in, the lines are between places; later they've arrived.
        clock += 33
        val glide = frame(song(20_300), clock)
        repeat(30) { clock += 33; frame(song(20_300), clock) }
        val arrived = frame(song(20_300), clock)
        System.getenv("SHOTS_DIR")?.let { dir ->
            File(dir).mkdirs()
            for ((name, b) in listOf("lyrics-settled" to settled, "lyrics-glide" to glide, "lyrics-arrived" to arrived)) {
                File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        // The middle of the lyrics column is lit in the settled and arrived frames.
        fun brightest(b: Bitmap): Int {
            var best = 0
            for (x in 560 until 1100 step 4) for (y in h / 2 - 30 until h / 2 + 30 step 3) {
                val p = b.getPixel(x, y)
                best = maxOf(best, Color.red(p) + Color.green(p) + Color.blue(p))
            }
            return best
        }
        assertTrue("the current line is drawn bright", brightest(arrived) > 600)
        assertTrue("mid-glide differs from where it settled", !glide.sameAs(arrived))

        // States other than ready say so instead of showing lyrics.
        Lyrics.setForTest(song(0), Lyrics.State.None)
        frame(song(1000), clock + 1000)
    }

    @Test
    fun aVeryLongLineWrapsAndTheScrollGlidesWithoutJumps() {
        Prefs.setLyrics(ctx, true)
        val painter = MusicPainter(ctx)
        val w = 1280
        val h = 480
        val r = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val long = "This line goes on and on, the way some songs do when the singer keeps going without taking a breath at all"
        val lrc = "[00:01.00]Short one\n[00:05.00]$long\n[00:12.00]After the long one\n[00:16.00]And another"
        Lyrics.setForTest(song(0), Lyrics.State.Ready(Lyrics.parse(lrc)!!))
        fun frame(posMs: Long, clockMs: Long): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            painter.render(Canvas(bmp), r, song(posMs), true, clockMs, r)
            return bmp
        }
        var clock = 1_000L
        frame(2_000, clock) // settled on "Short one"
        assertTrue("the long line wraps", (painter.lyricsRowsForTest(1) ?: 0) >= 2)

        // The song reaches the long line: follow the scroll frame by frame at 60 a second.
        val start = painter.lyricsScrollForTest()!!
        val trail = ArrayList<Float>()
        var last: Bitmap? = null
        repeat(60) {
            clock += 16
            last = frame(5_100, clock)
            trail += painter.lyricsScrollForTest()!!
        }
        val end = trail.last()
        val distance = end - start
        assertTrue("it moved down the column", distance > 20f)
        val steps = (listOf(start) + trail).zipWithNext { a, b -> b - a }
        assertTrue("no frame jumps: biggest step ${steps.max()} of $distance", steps.max() < distance * 0.15f)
        assertTrue("it never runs backwards", steps.all { it >= -0.5f })
        assertTrue("it has settled within a second", abs(steps.takeLast(5).sum()) < 1f)

        // Nothing is drawn past the right edge of the lyrics column.
        val bmp = last!!
        for (x in (w - w * 0.11f).toInt() + 4 until w step 2) for (y in 0 until h step 3) {
            val p = bmp.getPixel(x, y)
            assertTrue("text spilled into the button strip at $x,$y", Color.red(p) + Color.green(p) + Color.blue(p) < 330)
        }
        System.getenv("SHOTS_DIR")?.let { dir ->
            File(dir).mkdirs()
            File(dir, "lyrics-long.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
