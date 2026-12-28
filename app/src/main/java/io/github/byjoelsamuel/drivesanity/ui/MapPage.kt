package io.github.byjoelsamuel.drivesanity.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.R
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.MapCamera
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.map.MapView
import io.github.byjoelsamuel.drivesanity.nav.GoogleNav
import io.github.byjoelsamuel.drivesanity.nav.Http
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.nav.Place
import io.github.byjoelsamuel.drivesanity.nav.Places
import io.github.byjoelsamuel.drivesanity.nav.SharedPlace
import kotlin.math.roundToInt

/** What the map page is doing. Kept outside the page, because voice typing and a share from Google Maps arrive from the activity. */
object MapSearch {
    enum class SaveAs(val title: String) { HOME(Places.HOME), WORK(Places.WORK) }

    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var results by mutableStateOf<List<Place>?>(null)
        private set

    /** A line under the search box: nothing found, or no connection. */
    var note by mutableStateOf<String?>(null)
        private set

    /** Set while the next pick is to be saved as Home or Work instead of driven to. */
    var saveAs by mutableStateOf<SaveAs?>(null)

    private var asked = 0

    fun clear() {
        asked++
        query = ""
        results = null
        note = null
        busy = false
        saveAs = null
    }

    /** Looks [words] up, and then each of [others] until one finds something. */
    fun search(words: String, others: List<String> = emptyList()) {
        if (words.isBlank()) return
        open = true
        query = words.trim()
        busy = true
        note = null
        results = null
        attempt(++asked, listOf(query) + others)
    }

    private fun attempt(mine: Int, tries: List<String>) {
        Nav.search(tries.first(), DriveEngine.snapshot().position) { r ->
            if (mine != asked) return@search
            val found = r.getOrNull()
            if (found != null && found.isEmpty() && tries.size > 1) return@search attempt(mine, tries.drop(1))
            busy = false
            results = found?.ifEmpty { null }
            note = when {
                r.isFailure -> "Search didn't work: ${Http.words(r.exceptionOrNull())}. Try again in a moment."
                found.isNullOrEmpty() -> "Nothing found for \"$query\". Try the street and town."
                else -> null
            }
        }
    }

    fun pick(ctx: Context, p: Place) {
        when (saveAs) {
            SaveAs.HOME -> Places.setHome(ctx, p)
            SaveAs.WORK -> Places.setWork(ctx, p)
            null -> Nav.go(ctx, p)
        }
        clear()
    }

    /** Something shared from another app: a Google Maps link starts a route, anything else is searched for. */
    fun shared(ctx: Context, text: String) {
        val app = ctx.applicationContext
        val link = SharedPlace.link(text)?.takeIf(SharedPlace::ours)
        val words = SharedPlace.words(text)
        clear()
        open = true
        if (link == null) {
            if (words.isEmpty()) note = "There was no place in that." else search(words.joinToString(", "), words.drop(1))
            return
        }
        busy = true
        val mine = ++asked
        Http.io.execute {
            val target = runCatching { SharedPlace.follow(link, Http::redirect) }.getOrNull()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (mine != asked) return@post
                busy = false
                val name = target?.name ?: words.firstOrNull()
                val at = target?.at
                val said = listOfNotNull(target?.name, words.drop(1).joinToString(", "), words.firstOrNull()).filter { it.isNotBlank() }.distinct()
                when {
                    at != null -> Nav.go(app, Place(name ?: "Shared place", at))
                    said.isNotEmpty() -> search(said.first(), said.drop(1))
                    else -> note = "Couldn't read that link. Check the connection, or type the place here."
                }
            }
        }
    }
}

/** Hands [p] to Google Maps, which starts its own directions there. */
fun openInGoogleMaps(ctx: Context, p: Place) {
    val go = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${p.at.lat},${p.at.lon}&mode=d"))
        .setPackage(GoogleNav.PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(go)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, "Google Maps isn't installed", Toast.LENGTH_SHORT).show()
    }
}

/** The map, full size: search on top, zoom buttons on the map, and under it the route, the results or the saved places. */
@Composable
fun MapPage(units: Units, onBack: () -> Unit, onSpeak: () -> Unit) {
    Live.beat() // redraw with the engine's live values
    var google by remember { mutableStateOf(false) }
    if (google) {
        BackHandler { google = false }
        NavPage("Google Maps", backLabel = "Map", onBack = { google = false }) { GoogleMapsPage() }
        return
    }
    BackHandler {
        if (MapSearch.results != null || MapSearch.saveAs != null) MapSearch.clear() else onBack()
    }
    Column(Modifier.fillMaxSize()) {
        NavBar("Map", "Home", onBack)
        SearchBox(onSpeak)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { MapView(it) }, modifier = Modifier.fillMaxSize())
            MapButtons(Modifier.align(Alignment.CenterEnd).padding(end = Space.m))
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = 320.dp).background(Ui.card).verticalScroll(rememberScrollState()).padding(horizontal = Space.l, vertical = Space.m),
        ) {
            val results = MapSearch.results
            when {
                MapSearch.busy -> Text("Searching…", style = Type.body, color = Ui.secondaryLabel)
                results != null -> Results(results, units)
                MapSearch.saveAs == null && (Nav.active || MapPainter.hasDirections) -> RoutePanel(units)
                else -> SavedPlaces(onGoogle = { google = true })
            }
        }
    }
}

@Composable
private fun SearchBox(onSpeak: () -> Unit) {
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.margin, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = MapSearch.query,
            onValueChange = { MapSearch.query = it },
            modifier = Modifier.weight(1f).semantics { contentDescription = "Search for a place" },
            placeholder = { Text(MapSearch.saveAs?.let { "Address of ${it.title}" } ?: "Where to?", color = Ui.secondaryLabel) },
            singleLine = true,
            shape = RoundedCornerShape(Radius.control),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focus.clearFocus()
                MapSearch.search(MapSearch.query)
            }),
        )
        TintButton("Speak", onSpeak)
    }
    MapSearch.note?.let { Text(it, style = Type.footnote, color = Ui.sand, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.xs)) }
}

/** Closer, further, and the whole route or back to the car. */
@Composable
private fun MapButtons(modifier: Modifier) {
    val camera = MapCamera.phone
    var rev by remember { mutableIntStateOf(0) } // the camera isn't Compose state: it belongs to the painter
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        MapButton(R.drawable.ic_zoom_in, "Zoom in") { camera.closer(); rev++ }
        MapButton(R.drawable.ic_zoom_out, "Zoom out") { camera.further(); rev++ }
        if (rev >= 0 && !camera.following) {
            MapButton(R.drawable.ic_follow, "Follow the car") { camera.follow(); rev++ }
        } else if (Nav.route != null) {
            MapButton(R.drawable.ic_route, "Show the whole route") { camera.toggleOverview(); rev++ }
        }
    }
}

@Composable
private fun MapButton(icon: Int, what: String, press: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Ui.raised.copy(alpha = 0.92f)).clickable(onClick = press).semantics { contentDescription = what },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), contentDescription = null, tint = Ui.fg, modifier = Modifier.size(22.dp)) }
}

/** The next turn and what's left, in Google Maps' words while it's the one navigating. */
@Composable
internal fun Directions(units: Units) {
    val google = GoogleNav.current()
    val route = Nav.route?.takeIf { it.steps.isNotEmpty() }
    when {
        google != null -> {
            Text(google.toTurn ?: "Google Maps", style = Type.largeTitle, color = Ui.fg)
            Text(google.instruction, style = Type.body, color = Ui.fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Google Maps · ${google.trip}", style = Type.footnote, color = Ui.secondaryLabel)
        }
        route != null -> {
            Text(MapPainter.distance(Nav.toNextM, units), style = Type.largeTitle, color = Ui.fg)
            Text(route.steps[Nav.next].text, style = Type.body, color = Ui.fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Nav.then?.let { Text("Then: ${it.text}", style = Type.footnote, color = Ui.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(
                "${MapPainter.distance(Nav.remainingM, units)} left · ${(Nav.remainingS / 60).roundToInt()} min · arrive ${Nav.arrivalTime()}",
                style = Type.footnote, color = Ui.secondaryLabel,
            )
        }
        else -> Text(Nav.message ?: "", style = Type.body, color = Ui.fg)
    }
}

@Composable
private fun RoutePanel(units: Units) {
    val ctx = LocalContext.current
    Directions(units)
    val end = Nav.destination ?: return
    Text("To ${end.name}", style = Type.footnote, color = Ui.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Space.xs))
    Spacer(Modifier.heightIn(min = Space.s))
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        SecondaryButton("End Route", { Nav.stop(); MapCamera.phone.follow() }, destructive = true)
        SecondaryButton("Open in Google Maps", { openInGoogleMaps(ctx, end) })
    }
}

@Composable
private fun Results(places: List<Place>, units: Units) {
    val ctx = LocalContext.current
    val here = DriveEngine.snapshot().position
    MapSearch.saveAs?.let { Text("Pick the one to save as ${it.title}", style = Type.footnote, color = Ui.secondaryLabel) }
    places.forEachIndexed { i, p ->
        if (i > 0) RowDivider(indent = 0.dp)
        val far = here?.let { MapPainter.distance(Geo.distanceM(it, p.at), units) + " away" }
        PlaceRow(p, far) { MapSearch.pick(ctx, p) }
    }
    TintButton("Cancel", { MapSearch.clear() })
}

@Composable
private fun PlaceRow(p: Place, far: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(vertical = Space.s), verticalArrangement = Arrangement.Center) {
        Text(p.name.substringBefore(','), style = Type.body, color = Ui.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val rest = listOfNotNull(far, p.name.substringAfter(',', "").trim().ifEmpty { null }).joinToString(" · ")
        if (rest.isNotEmpty()) Text(rest, style = Type.footnote, color = Ui.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Home, Work and the last places, a tap each. "Edit" turns the first two into ways to change them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedPlaces(onGoogle: () -> Unit) {
    val ctx = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    val saved = remember(rev, MapSearch.saveAs) { Places.all(ctx) }
    MapSearch.saveAs?.let {
        Text("Search for the address of ${it.title} above, then pick it.", style = Type.body, color = Ui.label)
        TintButton("Cancel", { MapSearch.clear() })
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Saved places", style = Type.footnote, color = Ui.secondaryLabel, modifier = Modifier.weight(1f))
        TintButton("Google Maps", onGoogle)
        TintButton(if (editing) "Done" else "Edit", { editing = !editing })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        for ((kind, place) in listOf(MapSearch.SaveAs.HOME to saved.home, MapSearch.SaveAs.WORK to saved.work)) {
            if (place == null || editing) {
                SecondaryButton(if (place == null) "Set ${kind.title}" else "Change ${kind.title}", { MapSearch.clear(); MapSearch.saveAs = kind })
            } else {
                SecondaryButton(kind.title, { Nav.go(ctx, place) })
            }
        }
        if (editing && saved.recent.isNotEmpty()) SecondaryButton("Clear Recent", { Places.clearRecent(ctx); rev++ }, destructive = true)
    }
    saved.recent.forEachIndexed { i, p ->
        if (i > 0) RowDivider(indent = 0.dp)
        PlaceRow(p, null) { Nav.go(ctx, p) }
    }
    if (saved.recent.isEmpty()) {
        Text(
            "Places you go to are listed here and in the car. You can also share one from Google Maps: Share, then DriveSanity.",
            style = Type.footnote, color = Ui.secondaryLabel, modifier = Modifier.padding(top = Space.s),
        )
    }
}
