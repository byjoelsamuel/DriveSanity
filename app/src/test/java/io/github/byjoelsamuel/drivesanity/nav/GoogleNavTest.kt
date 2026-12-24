package io.github.byjoelsamuel.drivesanity.nav

import android.app.Notification
import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** Reading Google Maps' navigation notification, and carrying on with its route. The texts are made up in the shapes it's known to use. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GoogleNavTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val here = LatLon(40.0, -75.0)
    private val said = ArrayList<String>()

    @Before
    @After
    fun clean() {
        GoogleNav.clear()
        GoogleNav.enabled = true
        GoogleHandoff.reset()
        Nav.stop()
        Prefs.setGoogleRoute(ctx, true)
        Prefs.setPlaces(ctx, "")
    }

    private fun pass(s: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(s))

    @Test
    fun readsWhereItsGoingAndTheNextTurn() {
        val n = Notification.Builder(ctx, "x").setContentTitle("0.3 mi - Turn right onto Oak Avenue")
            .setContentText("Riverside Park - 8:49 PM ETA").setSubText("12 min · 5.2 mi · 8:49 PM ETA").build()
        val i = GoogleNav.fromNotification(n)!!
        assertEquals("Riverside Park", i.destination)
        assertEquals("Turn right onto Oak Avenue", i.instruction)
        assertEquals(Arrow.RIGHT, i.arrow)
        assertEquals("0.3 mi", i.toTurn)
        assertEquals("5.2 mi · 12 min · ETA 8:49 PM", i.trip)
        assertEquals(8368.6, i.metresLeft!!, 1.0)
    }

    @Test
    fun aDestinationIsOnlyTakenFromTheLineWithTheArrivalTime() {
        assertEquals("12 Oak St", GoogleNav.destinationIn(listOf("12 Oak St · 20:49")))
        assertEquals("Cafe - North", GoogleNav.destinationIn(listOf("Cafe - North - ETA 8:49 PM")))
        assertEquals("Stoke-on-Trent", GoogleNav.destinationIn(listOf("Stoke-on-Trent - 20:49")))
        for (line in listOf("12 min · 5.2 mi · 8:49 PM ETA", "8:49 PM", "0.3 mi - Turn left onto Elm", "Turn left onto Elm")) {
            assertNull(line, GoogleNav.destinationIn(listOf(line)))
        }
    }

    @Test
    fun otherGoogleMapsNotificationsArentDirections() {
        assertNull(GoogleNav.parse(listOf("How was Riverside Park?", "Leave a review")))
        assertNull(GoogleNav.parse(emptyList()))
    }

    @Test
    fun distancesInBothUnitsAndWithEitherDecimalMark() {
        assertEquals(1200.0, GoogleNav.metres("1.2 km")!!, 0.1)
        assertEquals(1200.0, GoogleNav.metres("1,2 km")!!, 0.1)
        assertEquals(365.76, GoogleNav.metres("1,200 ft")!!, 0.1)
        assertEquals(250.0, GoogleNav.metres("250 m")!!, 0.1)
        assertEquals(1609.3, GoogleNav.metres("1 mile")!!, 0.1)
    }

    private fun info(to: String? = "Home", left: String? = "5.2 mi", arrow: Arrow = Arrow.LEFT) =
        GoogleNav.Info("Turn left", "0.3 mi", "8:49 PM", "12 min", left, arrow, to)

    private fun open() = GoogleHandoff.opened(ctx, here) { said += it }

    @Test
    fun openingTheAppCarriesOnToASavedPlaceOnce() {
        val home = Place("Home", LatLon(40.05, -75.0))
        Places.setHome(ctx, home)
        GoogleNav.saw(info())
        GoogleNav.saw(null) // Android Auto just ended Google's route
        open()
        assertEquals(home, Nav.destination)
        assertEquals(listOf("From Google Maps: Home"), said)
        // Ending it here stays ended: the same Google route isn't picked up a second time.
        Nav.stop()
        open()
        assertNull(Nav.destination)
    }

    @Test
    fun nothingIsCarriedOnWhenItShouldntBe() {
        Places.setHome(ctx, Place("Home", LatLon(40.05, -75.0)))
        val now = { SystemClock.elapsedRealtime() }
        assertNull("nothing seen", GoogleHandoff.due(now()))
        GoogleNav.saw(info(arrow = Arrow.ARRIVE))
        assertNull("arrived", GoogleHandoff.due(now()))
        GoogleNav.clear(); GoogleNav.saw(info(left = "400 ft"))
        assertNull("nearly there", GoogleHandoff.due(now()))
        GoogleNav.clear(); GoogleNav.saw(info()); GoogleNav.saw(null)
        assertNotNull("only just ended", GoogleHandoff.due(now()))
        pass(120)
        assertNull("ended a while ago", GoogleHandoff.due(now()))
        GoogleNav.clear(); GoogleNav.saw(info()); pass(1)
        Nav.start(Place("Elsewhere", LatLon(40.1, -75.1)))
        assertNull("a newer route was picked here", GoogleHandoff.due(now()))
        pass(1); GoogleNav.saw(info(to = "Work"))
        assertNotNull("then Google Maps got a newer one", GoogleHandoff.due(now()))
        Prefs.setGoogleRoute(ctx, false)
        open()
        assertEquals("switched off", "Elsewhere", Nav.destination!!.name)
    }

    @Test
    fun saysSoWhenTheDestinationIsntKnown() {
        GoogleNav.saw(info(to = null))
        open()
        assertNull(Nav.destination)
        assertTrue(said.single(), "Share the place" in said.single())
        // A plain "Home" is never searched for: there are thousands.
        said.clear(); pass(1); GoogleNav.clear(); GoogleNav.saw(info(to = "Home"))
        open()
        assertNull(Nav.destination)
        assertTrue(said.single(), "Save Home" in said.single())
    }

    @Test
    fun oneUpdateWithoutTheNameKeepsIt() {
        GoogleNav.saw(info(to = "Riverside Park")); pass(1)
        GoogleNav.saw(info(to = null))
        assertEquals("Riverside Park", GoogleNav.last!!.destination)
    }

    @Test
    fun picksTheResultThatIsAsFarAsGoogleSaid() {
        fun at(m: Double) = Place("Cafe $m", Geo.offset(here, 90.0, m))
        val near = at(500.0); val right = at(6_000.0); val far = at(40_000.0)
        assertEquals(right, GoogleHandoff.pick(listOf(far, near, right), here, 8_000.0))
        assertNull("none is about that far", GoogleHandoff.pick(listOf(far, near), here, 8_000.0))
        assertNull("several, and nothing to tell them apart", GoogleHandoff.pick(listOf(near, right), here, null))
        assertEquals(right, GoogleHandoff.pick(listOf(right), here, null))
    }
}
