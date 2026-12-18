package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.ClusterPainter
import io.github.byjoelsamuel.drivesanity.Snapshot
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.map.Tiles
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The app must never show two sets of directions: while Google Maps is guiding, its turn is the one
 * on screen and this app's own route contributes nothing. That rule is one `if` in [MapPainter] and
 * one in [ClusterPainter], and without this test either could be deleted and everything still pass.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
// Without this, nothing is really drawn and every bitmap compares equal to every other.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GoogleWinsTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val painter = ClusterPainter(ctx)
    private val area = RectF(0f, 0f, 1280f, 480f)
    private val snapshot = Snapshot(
        14f, 4f, null, emptyList(), true, false, false, true,
        position = LatLon(40.0, -75.0), headingDeg = 0f,
    )

    private val google = GoogleNav.Info(
        instruction = "Turn right onto Main St",
        toTurn = "250 ft",
        eta = "8:49 PM",
        timeLeft = "12 min",
        distanceLeft = "5.2 mi",
        arrow = Arrow.RIGHT,
    )

    /**
     * Another test in the same run may have set the tile cache up, and on a machine with internet the map would then
     * fill in between two renders and they'd differ for that reason alone. Keep the map blank here.
     */
    @Before
    fun noTiles() {
        Tiles.clear(ctx)
        field(Tiles, "dir", null)
    }

    @After
    fun clear() {
        Nav.stop()
        googleSays(null)
        GoogleNav.enabled = true
    }

    /**
     * Both of these are read-only from outside, and their real setters need the network or a
     * notification from Google Maps. The field is the only way in from a test.
     */
    private fun field(owner: Any, name: String, value: Any?) {
        owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(owner, value)
    }

    private fun googleSays(info: GoogleNav.Info?) = field(GoogleNav, "info", info)

    private fun ourRoute(route: Route?) = field(Nav, "route", route)

    /** Renders the wide Map screen as it stands, with no tiles (there's no network in a test). */
    private fun render(): Bitmap {
        val b = Bitmap.createBitmap(area.width().toInt(), area.height().toInt(), Bitmap.Config.ARGB_8888)
        painter.drawMap(Canvas(b), area, snapshot, Units.MPH, area)
        return b
    }

    @Test
    fun `google guiding hides this app's route completely`() {
        GoogleNav.enabled = true

        ourRoute(Osrm.parseRoute(ROUTE))
        googleSays(null)
        val oursAlone = render()

        googleSays(google)
        val bothSet = render()

        ourRoute(null)
        val googleAlone = render()

        assertFalse("our route has to show when Google isn't guiding", oursAlone.sameAs(bothSet))
        assertTrue(
            "with Google guiding, our route must change nothing on the screen",
            bothSet.sameAs(googleAlone),
        )
    }

    @Test
    fun `with directions switched off our own route comes back`() {
        GoogleNav.enabled = false
        googleSays(google)
        ourRoute(Osrm.parseRoute(ROUTE))
        val ours = render()

        ourRoute(null)
        val nothing = render()
        assertFalse("switched off, Google's turn can't stand in for ours", ours.sameAs(nothing))
    }

    private companion object {
        val ROUTE = """
            {"code":"Ok","routes":[{"distance":1520.4,"duration":184.2,
              "geometry":{"type":"LineString","coordinates":[[-75.0,40.0],[-75.0,40.005],[-74.99,40.005]]},
              "legs":[{"steps":[
                {"name":"Main Street","distance":556.0,"duration":60.0,"maneuver":{"type":"depart","modifier":"","location":[-75.0,40.0]}},
                {"name":"Oak Avenue","distance":964.4,"duration":124.2,"maneuver":{"type":"turn","modifier":"right","location":[-75.0,40.005]}},
                {"name":"Oak Avenue","distance":0.0,"duration":0.0,"maneuver":{"type":"arrive","modifier":"right","location":[-74.99,40.005]}}
              ]}]}]}
        """.trimIndent()
    }
}
