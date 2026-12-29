package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.PathParser
import io.github.byjoelsamuel.drivesanity.media.CoverLook
import io.github.byjoelsamuel.drivesanity.media.Lyrics
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import kotlin.math.abs
import kotlin.math.min

/** What a touch on the Music screen landed on. */
enum class MusicTouch { PREVIOUS, PLAY_PAUSE, NEXT, LYRICS }

/**
 * The Music screen. The cover's own colours fill the whole screen as a soft blur. In front of that: the cover in a
 * rounded square on the left; on the right the song and artist, previous, play or pause and next, and a thick bar for
 * how far through the song is. With lyrics on, the words take the place of the song's name and the buttons.
 *
 * The buttons are drawn, so only a touch works them ([hit] says which one it landed on). A knob presses Android Auto's
 * own copies at the corner, set up in DashScreen.
 */
class MusicPainter(context: Context) {
    private val app = context.applicationContext
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Colors.FG; style = Paint.Style.FILL_AND_STROKE; strokeJoin = Paint.Join.ROUND }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.35f) })
    }
    private val clip = Path()
    private val glyphPath = Path()
    private val noteGlyph = PathParser.createPathFromPathData("M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z") ?: Path()

    private val lyricsGlyph = PathParser.createPathFromPathData("M3,5h13v2h-13zM3,9h13v2h-13zM3,13h8v2h-8zM18,10v6.27c-0.3,-0.17 -0.64,-0.27 -1,-0.27 -1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2v-6h2v-2z") ?: Path()

    // The colours and blur worked out for the cover on screen.
    private var lookFor: Bitmap? = null
    private var lookAspect = 0f
    private var look: CoverLook.Look? = null

    /** [r] is where the words and the cover may go; [full] is the whole surface, which the backdrop fills right to its edges. */
    fun draw(c: Canvas, r: RectF, full: RectF = r) {
        MediaWatcher.poll(app)
        render(c, r, MediaWatcher.now, MediaWatcher.access, SystemClock.uptimeMillis(), full)
    }

    private val targets = ArrayList<Pair<RectF, MusicTouch>>()

    /** What's drawn at ([x], [y]) that can be pressed, or null. */
    fun hit(x: Float, y: Float): MusicTouch? = targets.firstOrNull { it.first.contains(x, y) }?.second

    private fun target(what: MusicTouch, x: Float, y: Float, halfW: Float, halfH: Float) {
        targets += RectF(x - halfW, y - halfH, x + halfW, y + halfH) to what
    }

    internal fun render(c: Canvas, r: RectF, np: NowPlaying?, access: Boolean, clockMs: Long, backdrop: RectF = r) {
        targets.clear()
        val h = r.height()
        val w = r.width()
        val cover = np?.art?.let { lookOf(it, backdrop.width() / backdrop.height()) }
        backdrop(c, backdrop, cover)

        val pane = CarKit.Pane.of(r)
        if (pane == CarKit.Pane.SPLIT || pane == CarKit.Pane.TALL) return stacked(c, r, np, access, clockMs, cover)
        val margin = w * 0.057f
        val lyricsOn = np != null && Prefs.lyrics(app)
        // With lyrics on, the cover is a little smaller to leave room for the title under it.
        val art = min(h * if (lyricsOn) 0.66f else 0.76f, w * 0.38f)
        val top = r.centerY() - art / 2 - if (lyricsOn) h * 0.045f else 0f
        val artRect = RectF(r.left + margin, top, r.left + margin + art, top + art)
        cover(c, artRect, np?.art)

        // Everything on the right is placed in a column as tall as the cover, or shorter when it's narrow.
        val col = RectF(artRect.right + margin, 0f, r.right - margin, 0f)
        val tall = min(h * 0.76f, col.width() * 0.76f)
        col.top = r.centerY() - tall / 2
        col.bottom = r.centerY() + tall / 2
        if (np == null) return nothing(c, col, access)

        val tint = tint(cover, np)
        corner(c, col, np, lyricsOn, tint)
        if (lyricsOn) {
            label(h * 0.05f, soft, Paint.Align.CENTER)
            c.drawText(fit(Lyrics.shortTitle(np.title), art), artRect.centerX(), artRect.bottom + h * 0.085f, text)
            lyrics(c, RectF(col.left, col.top + tall * 0.17f, col.right, col.top + tall * 0.8f), np, clockMs)
        } else {
            song(c, col, tall, np, tint, clockMs)
        }
        bar(c, col, tall, np, tint)
    }

    private fun tint(cover: CoverLook.Look?, np: NowPlaying) = Colors.mix(cover?.palette?.get(0) ?: np.accent, Color.WHITE, 0.5f)

    /** The same screen for an upright display or a pane beside other cards: the cover over everything else, or the lyrics in its place. */
    private fun stacked(c: Canvas, r: RectF, np: NowPlaying?, access: Boolean, clockMs: Long, cover: CoverLook.Look?) {
        val margin = min(r.width(), r.height()) * 0.06f
        val lyricsOn = np != null && Prefs.lyrics(app)
        val wide = r.width() - margin * 2
        val art = if (lyricsOn) 0f else min(wide * 0.9f, (r.height() - margin * 3) * 0.42f)
        val room = r.height() - margin * 2 - if (lyricsOn) 0f else art + margin
        val tall = if (lyricsOn) room else min(room, wide * 0.8f)
        val top = r.centerY() - (tall + if (lyricsOn) 0f else art + margin) / 2
        if (!lyricsOn) cover(c, RectF(r.centerX() - art / 2, top, r.centerX() + art / 2, top + art), np?.art)
        val col = RectF(r.left + margin, r.bottom - margin - tall, r.right - margin, r.bottom - margin)
        if (!lyricsOn) col.offsetTo(col.left, top + art + margin)
        if (np == null) return nothing(c, col, access)
        val tint = tint(cover, np)
        // The corner, the song and the buttons are sized from the column's height, so on a tall one they're held to its width.
        val unit = min(tall, wide * 0.8f)
        corner(c, RectF(col.left, col.top, col.right, col.top + unit), np, lyricsOn, tint)
        if (lyricsOn) {
            label(unit * 0.075f, soft)
            c.drawText(fit(Lyrics.shortTitle(np.title), col.width() * 0.7f), col.left, col.top + unit * 0.075f, text)
            val foot = RectF(col.left, col.bottom - unit, col.right, col.bottom)
            lyrics(c, RectF(col.left, col.top + unit * 0.17f, col.right, col.bottom - unit * 0.2f), np, clockMs)
            bar(c, foot, unit, np, tint)
        } else {
            song(c, col, unit, np, tint, clockMs)
            bar(c, col, unit, np, tint)
        }
    }

    /** The title, the artist and the buttons. */
    private fun song(c: Canvas, col: RectF, tall: Float, np: NowPlaying, tint: Int, clockMs: Long) {
        number(tall * 0.13f, Colors.FG)
        marquee(c, np.title, col.left, col.top + tall * 0.33f, col.width(), clockMs)
        label(tall * 0.075f, tint)
        marquee(c, np.artist.ifEmpty { np.album }, col.left, col.top + tall * 0.435f, col.width(), clockMs)
        buttons(c, col, tall, np.playing)
    }

    private val soft = Color.argb(215, 236, 236, 236)

    /** The cover's colours, blurred, to the edges of the whole surface, darkened only as much as white words need. */
    private fun backdrop(c: Canvas, b: RectF, cover: CoverLook.Look?) {
        fill.color = Colors.BG
        c.drawRect(b, fill)
        if (cover == null) return
        c.drawBitmap(cover.backdrop, null, b, backdropPaint)
        fill.color = Color.argb((cover.dim * 255).toInt(), 10, 12, 18)
        c.drawRect(b, fill)
    }

    private fun cover(c: Canvas, b: RectF, art: Bitmap?) {
        // A soft shadow under the cover so it lifts off the colour.
        val radius = b.width() * 0.055f
        fill.setShadowLayer(b.width() * 0.1f, 0f, b.width() * 0.03f, Color.argb(140, 0, 0, 0))
        fill.color = Colors.BOX
        c.drawRoundRect(b, radius, radius, fill)
        fill.clearShadowLayer()
        if (art != null) picture(c, art, b, radius) else glyph(c, noteGlyph, RectF(b).apply { inset(b.width() * 0.3f, b.width() * 0.3f) }, Colors.DIM)
    }

    private fun picture(c: Canvas, bmp: Bitmap, b: RectF, radius: Float) {
        c.save()
        clip.reset()
        clip.addRoundRect(b, radius, radius, Path.Direction.CW)
        c.clipPath(clip)
        c.drawBitmap(bmp, null, b, bmpPaint)
        c.restore()
    }

    private fun nothing(c: Canvas, col: RectF, access: Boolean) {
        val tall = col.height()
        number(tall * 0.11f, Colors.FG, Paint.Align.CENTER)
        c.drawText(fit(if (access) "Nothing playing" else "Allow notification access", col.width()), col.centerX(), col.top + tall * 0.48f, text)
        label(tall * 0.065f, soft, Paint.Align.CENTER)
        hint(c, if (access) "Play something on the phone." else "Set up on the phone.", col.left, col.top + tall * 0.6f, col.width())
    }

    /** Top right: the lyrics button, bright while they're on, and the icon of the app that's playing. */
    private fun corner(c: Canvas, col: RectF, np: NowPlaying, lyricsOn: Boolean, tint: Int) {
        val size = col.height() * 0.1f
        val y = col.top + size / 2
        val app = RectF(col.right - size, y - size / 2, col.right, y + size / 2)
        if (np.appIcon != null) picture(c, np.appIcon, app, size * 0.24f) else glyph(c, noteGlyph, app, tint)
        val x = app.left - size * 1.25f
        val half = size * 0.6f
        glyph(c, lyricsGlyph, RectF(x - half, y - half, x + half, y + half), if (lyricsOn) Color.WHITE else tint)
        target(MusicTouch.LYRICS, x, y, size * 1.1f, size * 1.1f)
    }

    private fun buttons(c: Canvas, col: RectF, tall: Float, playing: Boolean) {
        val y = col.top + tall * 0.65f
        val side = col.width() * 0.297f
        val u = tall * 0.06f // half the height of a skip arrow
        for ((dir, what) in listOf(-1f to MusicTouch.PREVIOUS, 1f to MusicTouch.NEXT)) {
            val x = col.centerX() + dir * side
            arrow(c, x - dir * u * 1.75f, x, y, u)
            arrow(c, x, x + dir * u * 1.75f, y, u)
            target(what, x, y, side * 0.48f, tall * 0.15f)
        }
        val x = col.centerX()
        val big = tall * 0.1f
        if (playing) {
            fill.color = Colors.FG
            for (left in listOf(x - big * 0.75f, x + big * 0.15f)) c.drawRoundRect(RectF(left, y - big, left + big * 0.6f, y + big), big * 0.13f, big * 0.13f, fill)
        } else {
            arrow(c, x - big * 0.7f, x + big * 0.95f, y, big)
        }
        target(MusicTouch.PLAY_PAUSE, x, y, side * 0.48f, tall * 0.15f)
    }

    /** A triangle with rounded corners, from its flat side at [from] to its point at [to]. */
    private fun arrow(c: Canvas, from: Float, to: Float, y: Float, half: Float) {
        val round = half * 0.14f
        val inwards = if (to > from) round else -round
        glyphPath.reset()
        glyphPath.moveTo(from + inwards, y - half + round)
        glyphPath.lineTo(to - inwards, y)
        glyphPath.lineTo(from + inwards, y + half - round)
        glyphPath.close()
        arrowPaint.strokeWidth = round * 2
        c.drawPath(glyphPath, arrowPaint)
    }

    /** How far through the song is, with the time so far and the time left under it. Left out for radio, which has no length. */
    private fun bar(c: Canvas, col: RectF, tall: Float, np: NowPlaying, tint: Int) {
        if (np.durationMs <= 0) return
        val at = np.positionNow()
        val b = RectF(col.left, col.top + tall * 0.852f, col.right, col.top + tall * 0.898f)
        c.save()
        clip.reset()
        clip.addRoundRect(b, b.height() / 2, b.height() / 2, Path.Direction.CW)
        c.clipPath(clip)
        fill.color = Color.argb(52, 255, 255, 255)
        c.drawRect(b, fill)
        fill.color = Colors.mix(tint, Color.WHITE, 0.6f)
        c.drawRect(b.left, b.top, b.left + b.width() * (at.toFloat() / np.durationMs).coerceIn(0f, 1f), b.bottom, fill)
        c.restore()
        val y = col.top + tall * 0.985f
        number(tall * 0.062f, tint)
        c.drawText(clock(at), b.left, y, text)
        number(tall * 0.062f, tint, Paint.Align.RIGHT)
        c.drawText("−" + clock(np.durationMs / 1000 * 1000 - at / 1000 * 1000), b.right, y, text)
    }

    /**
     * The lyrics of one song, laid out once: each line wrapped to the column's width at full size (up to three rows,
     * then "…"), with a spring for the scroll and one per line for how much it's the line being sung.
     */
    private class LyricsMotion(val key: String, val width: Int, val big: Float, val layouts: List<StaticLayout>) {
        val scroll = Spring()
        val emphasis = Array(layouts.size) { Spring() }
        var index = -1
        var lastMs = 0L
    }

    private var motion: LyricsMotion? = null
    private val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    /** Where the column has scrolled to, and how many rows line [i] wrapped onto, for tests. */
    internal fun lyricsScrollForTest(): Float? = motion?.scroll?.value

    internal fun lyricsRowsForTest(i: Int): Int? = motion?.layouts?.getOrNull(i)?.lineCount

    /**
     * The previous, current and next lines of the lyrics, centred in [b]. The line being sung is full white and full
     * size; the others are 70 % size and faded. Each line's position comes from the real heights of the lines above
     * it, so a long line that wraps onto two or three rows pushes its neighbours out of the way instead of running into
     * them. The scroll and the sizes follow springs ([Spring]), so a new line glides up and grows into place; a seek or
     * a new song jumps straight there.
     */
    private fun lyrics(c: Canvas, b: RectF, np: NowPlaying, clockMs: Long) {
        val lines = when (val st = Lyrics.stateFor(np)) {
            is Lyrics.State.Ready -> st.lines
            Lyrics.State.Loading -> return lyricsNote(c, b, "Finding lyrics…")
            Lyrics.State.None -> return lyricsNote(c, b, "No timed lyrics for this song")
            Lyrics.State.Failed -> return lyricsNote(c, b, "Lyrics need internet")
        }
        val big = min(b.height() * 0.19f, b.width() * 0.075f)
        val width = b.width().toInt()
        val key = Lyrics.key(np)
        val m = motion?.takeIf { it.key == key && it.width == width && abs(it.big - big) < 0.5f && it.layouts.size == lines.size }
            ?: LyricsMotion(key, width, big, layoutLines(lines, width, big)).also { motion = it }

        val index = Lyrics.indexAt(lines, np.positionNow())
        val jump = m.index < 0 || abs(index - m.index) > 2
        m.index = index
        val dt = if (m.lastMs == 0L) 0L else clockMs - m.lastMs
        m.lastMs = clockMs

        val near = (index - 4).coerceAtLeast(0)..(index + 4).coerceAtMost(lines.size - 1)
        stepEmphasis(m, index, near, jump, dt)

        // Line centres down the column, from the real heights at the size each line is drawn now.
        val gap = big * 0.5f
        val scale = FloatArray(lines.size) { 0.7f + 0.3f * m.emphasis[it].value.coerceIn(0f, 1f) }
        val centre = FloatArray(lines.size)
        var y = 0f
        for (i in lines.indices) {
            val hgt = m.layouts[i].height * scale[i]
            centre[i] = y + hgt / 2f
            y += hgt + gap
        }
        if (jump) m.scroll.snap(centre[index]) else {
            m.scroll.target = centre[index]
            m.scroll.step(dt)
        }

        val at = lineAt(m.scroll.value, centre, index)
        c.save()
        c.clipRect(b)
        val half = b.height() / 2f
        for (i in near) {
            val layout = m.layouts[i]
            val s = scale[i]
            val d = centre[i] - m.scroll.value
            val top = b.centerY() + d - layout.height * s / 2f
            // Faded for the previous and next lines, full white for the one being sung; anything reaching the edge
            // of the column fades out as it goes.
            val edge = ((half - abs(d) - layout.height * s * 0.25f) / (big * 0.9f)).coerceIn(0f, 1f)
            val nearness = (1.9f - abs(i - at)).coerceIn(0f, 1f)
            val alpha = ((105f + 150f * m.emphasis[i].value.coerceIn(0f, 1f)) * edge * nearness).toInt()
            if (alpha <= 2) continue
            lyricPaint.color = Color.argb(alpha, 236, 236, 232)
            c.save()
            c.translate(b.left, top)
            c.scale(s, s)
            layout.draw(c)
            c.restore()
        }
        c.restore()
    }

    /** How much each nearby line is "the one being sung": springs towards 1 for it and 0 for the rest. */
    private fun stepEmphasis(m: LyricsMotion, index: Int, near: IntRange, jump: Boolean, dt: Long) {
        m.emphasis.forEachIndexed { i, e ->
            val goal = if (i == index) 1f else 0f
            if (jump || i !in near) {
                e.snap(goal)
            } else {
                e.target = goal
                e.step(dt)
            }
        }
    }

    /**
     * Where [scroll] is, counted in lines (2.4 is most of the way from line 2 to line 3), so that only the previous,
     * current and next lines show and the one leaving fades out as the new one arrives.
     */
    private fun lineAt(scroll: Float, centre: FloatArray, fallback: Int): Float {
        for (k in 0 until centre.size - 1) {
            if (scroll >= centre[k] && scroll <= centre[k + 1]) {
                return k + (scroll - centre[k]) / (centre[k + 1] - centre[k]).coerceAtLeast(1f)
            }
        }
        return fallback.toFloat()
    }

    private fun layoutLines(lines: List<Lyrics.Line>, width: Int, big: Float): List<StaticLayout> {
        lyricPaint.typeface = numbers
        lyricPaint.textSize = big
        lyricPaint.letterSpacing = 0f
        return lines.map { line ->
            StaticLayout.Builder.obtain(line.text, 0, line.text.length, lyricPaint, width.coerceAtLeast(1))
                .setMaxLines(3)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .setLineSpacing(0f, 0.92f)
                .build()
        }
    }

    private fun lyricsNote(c: Canvas, b: RectF, s: String) {
        label(b.height() * 0.07f, Color.argb(200, 236, 236, 236))
        c.drawText(fit(s, b.width()), b.left, b.centerY(), text)
    }

    // When each long line was first drawn, so its scrolling starts from the beginning for a new song.
    private val marqueeSeen = HashMap<String, Long>()

    /**
     * Draws [s] on one line, centred. If it's too long for [width] it slowly slides sideways to show all of it,
     * waits at the end, then starts again, so the whole name can be read.
     */
    private fun marquee(c: Canvas, s: String, x: Float, y: Float, width: Float, clockMs: Long) {
        val tw = text.measureText(s)
        if (tw <= width) {
            c.drawText(s, x + (width - tw) / 2, y, text)
            return
        }
        if (marqueeSeen.size > 24) marqueeSeen.clear()
        val start = marqueeSeen.getOrPut(s) { clockMs }
        val travel = tw - width + text.textSize * 0.6f
        val speed = text.textSize * 3.2f // pixels a second
        val hold = 1800L
        val scrollMs = (travel / speed * 1000).toLong()
        val t = (clockMs - start) % (hold + scrollMs + hold)
        val offset = when {
            t < hold -> 0f
            t < hold + scrollMs -> travel * (t - hold) / scrollMs
            else -> travel
        }
        c.save()
        c.clipRect(x, y - text.textSize * 1.1f, x + width, y + text.textSize * 0.4f)
        c.drawText(s, x - offset, y, text)
        c.restore()
    }

    private fun lookOf(art: Bitmap, aspect: Float): CoverLook.Look? {
        if (art !== lookFor || abs(aspect - lookAspect) > 0.05f) {
            lookFor = art
            lookAspect = aspect
            look = CoverLook.of(art, aspect)
        }
        return look
    }

    private fun glyph(c: Canvas, g: Path, b: RectF, color: Int) {
        fill.color = color
        c.save()
        c.translate(b.left, b.top)
        c.scale(b.width() / 24f, b.height() / 24f)
        c.drawPath(g, fill)
        c.restore()
    }

    private fun fit(s: String, width: Float): String = TextUtils.ellipsize(s, TextPaint(text), width, TextUtils.TruncateAt.END).toString()

    private fun hint(c: Canvas, s: String, x: Float, y: Float, width: Float) {
        var line = ""
        var yy = y
        for (word in s.split(' ')) {
            val t = if (line.isEmpty()) word else "$line $word"
            if (text.measureText(t) > width && line.isNotEmpty()) {
                c.drawText(line, x + width / 2, yy, text)
                yy += text.textSize * 1.4f
                line = word
            } else line = t
        }
        if (line.isNotEmpty()) c.drawText(line, x + width / 2, yy, text)
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    private fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels; text.letterSpacing = 0.04f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align
    }
}
