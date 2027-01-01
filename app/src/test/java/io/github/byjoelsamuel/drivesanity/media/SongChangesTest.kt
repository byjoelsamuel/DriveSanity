package io.github.byjoelsamuel.drivesanity.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.DashPainter
import io.github.byjoelsamuel.drivesanity.DashView
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.Units
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What's playing on the driving screens, read from a player's own media session, without the Music screen ever being opened. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SongChangesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var player: MediaController
    private lateinit var painter: DashPainter

    @Before
    fun setUp() {
        MediaWatcher.resetForTest()
        Prefs.setSongOnScreens(ctx, true)
        painter = DashPainter(ctx)
        player = MediaController(ctx, MediaSession(ctx, "player").sessionToken)
        shadowOf(player).setPackageName("com.example.player")
        shadowOf(ctx.getSystemService(MediaSessionManager::class.java)).addController(player)
    }

    @After
    fun tearDown() = MediaWatcher.resetForTest()

    private fun cover(color: Int) = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun plays(title: String, art: Bitmap?, state: Int = PlaybackState.STATE_PLAYING) {
        val m = MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, "A band")
        m.putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000)
        art?.let { m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
        shadowOf(player).setMetadata(m.build())
        shadowOf(player).setPlaybackState(PlaybackState.Builder().setState(state, 20_000, 1f, SystemClock.elapsedRealtime()).build())
    }

    /** One frame of [layout], [afterMs] after the last one. */
    private fun frame(layout: Prefs.Layout = Prefs.Layout.MAP, afterMs: Long = 600): Bitmap {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(afterMs))
        val b = Bitmap.createBitmap(800, 480, Bitmap.Config.ARGB_8888)
        painter.draw(Canvas(b), RectF(0f, 0f, 800f, 480f), DashView.EXAMPLE, Units.MPH, layout)
        return b
    }

    private fun Bitmap.count(color: Int): Int {
        val px = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return px.count { it == color }
    }

    @Test
    fun theBarFollowsTheSongOnEveryDrivingScreen() {
        for (layout in listOf(Prefs.Layout.MAP, Prefs.Layout.GAUGES, Prefs.Layout.CLUSTER)) {
            plays("First", cover(Color.MAGENTA))
            assertTrue("$layout: the first cover", frame(layout).count(Color.MAGENTA) > 300)
            assertEquals("First", MediaWatcher.now?.title)
            plays("Second", cover(Color.CYAN))
            val after = frame(layout)
            assertEquals("Second", MediaWatcher.now?.title)
            assertTrue("$layout: the second cover", after.count(Color.CYAN) > 300)
            assertEquals("$layout: nothing left of the first", 0, after.count(Color.MAGENTA))
        }
    }

    @Test
    fun aCoverThatComesLateReplacesTheLastSongs() {
        plays("First", cover(Color.MAGENTA))
        frame()
        plays("Second", cover(Color.MAGENTA)) // the new title, still with the old picture
        frame()
        plays("Second", cover(Color.CYAN))
        assertTrue(frame().count(Color.CYAN) > 300)
        plays("Third", null)
        assertEquals("no cover is better than the wrong one", 0, frame().count(Color.CYAN))
        plays("Third", cover(Color.YELLOW))
        assertTrue(frame(afterMs = 20_000).count(Color.YELLOW) > 300)
    }

    @Test
    fun theBarStaysBetweenSongsAndWhilePaused() {
        plays("First", cover(Color.MAGENTA))
        frame()
        plays("First", cover(Color.MAGENTA), PlaybackState.STATE_SKIPPING_TO_NEXT)
        assertTrue("between songs", frame().count(Color.MAGENTA) > 300)
        plays("First", cover(Color.MAGENTA), PlaybackState.STATE_PAUSED)
        frame()
        assertFalse(MediaWatcher.now!!.playing)
        assertTrue("paused, a touch on the bar still finds it", painter.songHit(Prefs.Layout.MAP, 400f, 420f))
    }

    @Test
    fun withNothingLoadedThereIsNoBar() {
        frame()
        assertNull(MediaWatcher.now)
        assertFalse(painter.songHit(Prefs.Layout.MAP, 400f, 420f))
    }
}
