package io.github.byjoelsamuel.drivesanity.ui

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.Fonts
import io.github.byjoelsamuel.drivesanity.Session
import io.github.byjoelsamuel.drivesanity.SessionPoint
import io.github.byjoelsamuel.drivesanity.TripSummary
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.hms
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.map.MapFrame
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.map.TileLayer
import io.github.byjoelsamuel.drivesanity.map.Tiles
import io.github.byjoelsamuel.drivesanity.oneDecimal
import java.io.File
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "Morning drive", from the hour it started. */
fun partOfDay(startMs: Long): String = when (Calendar.getInstance().apply { timeInMillis = startMs }.get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Morning drive"
    in 12..16 -> "Afternoon drive"
    in 17..20 -> "Evening drive"
    else -> "Night drive"
}

/** The shape of a drive, fitted into a square from 0 to 1 the right way up, in at most [most] points. Empty if it never moved. */
internal fun routeShape(path: List<SessionPoint>, most: Int = 160): List<Offset> {
    if (path.size < 2) return emptyList()
    val squash = cos(Math.toRadians(path.map { it.lat!! }.average()))
    val xs = path.map { it.lon!! * squash }
    val ys = path.map { it.lat!! }
    val span = max(xs.max() - xs.min(), ys.max() - ys.min())
    if (span < 1e-5) return emptyList() // about a metre
    val padX = (span - (xs.max() - xs.min())) / 2
    val padY = (span - (ys.max() - ys.min())) / 2
    val step = max(1, (path.size + most - 1) / most)
    val keep = (path.indices step step).toMutableList()
    if (keep.last() != path.lastIndex) keep += path.lastIndex
    return keep.map { Offset(((xs[it] - xs.min() + padX) / span).toFloat(), (1 - (ys[it] - ys.min() + padY) / span).toFloat()) }
}

private class CardInfo(val summary: TripSummary?, val shape: List<Offset>)

/** One drive in a list: when it was, how it went, and the shape of the road it took. */
@Composable
fun DriveCard(f: File, units: Units, tag: String, onOpen: () -> Unit) {
    val info by produceState<CardInfo?>(null, f) {
        value = withContext(Dispatchers.IO) { CardInfo(TripSummary.load(f), routeShape(Session.read(f).path)) }
    }
    val sum = info?.summary
    Surface(Modifier.fillMaxWidth().clip(CardShape).clickable(role = Role.Button, onClick = onOpen).testTag(tag), shape = CardShape, color = Ui.groupedCell) {
        Row(Modifier.padding(Space.l), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(TripSummary.startOf(f)?.let(::partOfDay) ?: "Drive", style = Type.headline, color = Ui.label)
                Text(prettyName(f), style = Type.footnote, color = Ui.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(Space.m))
                // The same six spaces while it's being read, so the list doesn't jump.
                val hard = sum?.let { it.hardBrakes + it.hardLaunches + it.hardTurns }
                val mean = sum?.takeIf { it.movingSec > 0 }?.let { units.speed((it.distanceM / it.movingSec).toFloat()).roundToInt() }
                StatGrid(
                    listOf(
                        "Distance" to (sum?.let { "${oneDecimal(units.distance(it.distanceM))} ${units.distanceLabel}" } ?: "–"),
                        "Top speed" to (sum?.let { "${units.speed(it.topKmh / 3.6f).roundToInt()} ${units.label}" } ?: "–"),
                        "Time" to (sum?.let { hms((it.endMs - it.startMs) / 1000.0) } ?: "–"),
                        "Average" to (mean?.let { "$it ${units.label}" } ?: "–"),
                        "Hard moments" to (hard?.toString() ?: "–"),
                        sum?.cost?.let { "Fuel cost" to TripSummary.money(it) } ?: ("Hardest stop" to (sum?.let { "%.2f g".format(it.peakBrakeG) } ?: "–")),
                    ),
                    columns = 2,
                )
            }
            Spacer(Modifier.width(Space.m))
            RouteShape(info?.shape.orEmpty(), Modifier.size(104.dp))
        }
    }
}

/** The road a drive took as one line: a ring where it began, a dot where it ended. */
@Composable
private fun RouteShape(shape: List<Offset>, modifier: Modifier) {
    Canvas(modifier) {
        if (shape.size < 2) return@Canvas
        val pad = 8.dp.toPx()
        fun at(o: Offset) = Offset(pad + o.x * (size.width - 2 * pad), pad + o.y * (size.height - 2 * pad))
        val p = Path()
        shape.forEachIndexed { i, o -> at(o).let { if (i == 0) p.moveTo(it.x, it.y) else p.lineTo(it.x, it.y) } }
        drawPath(p, Ui.tint, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Ui.groupedCell, 4.dp.toPx(), at(shape.first()))
        drawCircle(Ui.label, 4.dp.toPx(), at(shape.first()), style = Stroke(2.dp.toPx()))
        drawCircle(Ui.label, 4.dp.toPx(), at(shape.last()))
    }
}

/** Small labels with their figures under them, in columns. */
@Composable
fun StatGrid(stats: List<Pair<String, String>>, columns: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        for (row in stats.chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                for ((label, value) in row) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = Type.caption1, color = Ui.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(value, style = Type.headline, color = Ui.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** How fast a stretch was, against the drive's top speed: slow is green, fast is red. */
internal fun speedColor(f: Float): Color = when {
    f < 0.35f -> Ui.good
    f < 0.65f -> Ui.sand
    f < 0.85f -> Ui.clay
    else -> Ui.red
}

/** A drive on the real map, north up and as close as it all fits, coloured by speed; the ringed dot is at [here]. */
@Composable
fun DriveMap(path: List<SessionPoint>, topKmh: Float, here: SessionPoint, modifier: Modifier) {
    val ctx = LocalContext.current
    val layer = remember { Tiles.init(ctx); TileLayer(Fonts.dashLabels(ctx)) }
    val credit = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.dashLabels(ctx) } }
    val corners = remember(path) {
        listOf(LatLon(path.minOf { it.lat!! }, path.minOf { it.lon!! }), LatLon(path.maxOf { it.lat!! }, path.maxOf { it.lon!! }))
    }
    // Drawn again while tiles are still coming in, and then left alone.
    var missing by remember { mutableIntStateOf(1) }
    if (missing > 0) Live.beat()
    Canvas(modifier) {
        val c = drawContext.canvas.nativeCanvas
        val r = RectF(0f, 0f, size.width, size.height)
        val k = density.coerceIn(1f, 3f)
        val pad = 26.dp.toPx()
        val v = MapPainter.overview(corners, (size.width - 2 * pad) / k, (size.height - 2 * pad) / k)
        val f = MapFrame(minOf(v.zoom, 17), v.x / (1 shl max(0, v.zoom - 17)), v.y / (1 shl max(0, v.zoom - 17)), size.width / 2, size.height / 2, k, 0f)
        c.save()
        c.clipRect(r)
        c.drawColor(Ui.bg.toArgb())
        val left = layer.tiles(c, r, f)
        if (left != missing) missing = left
        val at = FloatArray(2)
        fun pt(p: SessionPoint): Offset {
            f.toScreen(Geo.worldX(p.lon!!, f.zoom), Geo.worldY(p.lat!!, f.zoom), at)
            return Offset(at[0], at[1])
        }
        for (pass in 0..1) {
            for (i in 1 until path.size) {
                if (path[i].t - path[i - 1].t > 30.0) continue // a pause, not a straight line across country
                val color = if (pass == 0) Ui.bg else speedColor((path[i].kmh ?: 0f) / max(1f, topKmh))
                drawLine(color, pt(path[i - 1]), pt(path[i]), strokeWidth = (if (pass == 0) 8f else 5f).dp.toPx(), cap = StrokeCap.Round)
            }
        }
        val ends = listOf(path.first(), path.last()).map { pt(it) }.map { RectF(it.x - 9.dp.toPx(), it.y - 9.dp.toPx(), it.x + 9.dp.toPx(), it.y + 9.dp.toPx()) }
        layer.names(c, r, f, 11.dp.toPx(), keepClear = ends + RectF(0f, size.height - 22.dp.toPx(), size.width, size.height), most = 8)
        for ((p, color) in listOf(path.first() to Ui.good, path.last() to Ui.red)) {
            drawCircle(Ui.label, 7.dp.toPx(), pt(p))
            drawCircle(color, 5.dp.toPx(), pt(p))
        }
        val now = pt(path.firstOrNull { it.t >= here.t } ?: path.last())
        drawCircle(Ui.bg, 9.dp.toPx(), now)
        drawCircle(Ui.label, 7.dp.toPx(), now)
        // Whoever made the map is credited wherever it's shown.
        credit.textSize = min(9.dp.toPx(), size.width / 34)
        credit.color = Ui.dim.toArgb()
        c.drawText(Tiles.attribution, 10.dp.toPx(), size.height - 8.dp.toPx(), credit)
        c.restore()
    }
}
