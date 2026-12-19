package io.github.byjoelsamuel.drivesanity

/**
 * What can go on a share picture, sorted into genres (the panel the block lives in) and the blocks
 * within each genre. Blocks of one genre are drawn together in one panel, so a picture reads as a few
 * tidy groups rather than a scatter of numbers.
 */
enum class Genre(val label: String) {
    DETAILS("Details"),
    TRIP("Trip"),
    ROUTE("Route"),
    SPEED("Speed"),
    PERFORMANCE("Performance"),
    ENGINE("Engine"),
    FUEL("Fuel"),
    STANDING("Standing start"),
}

enum class Block(val genre: Genre, val label: String) {
    TITLE(Genre.DETAILS, "Title"),
    CAR(Genre.DETAILS, "Car"),
    DATE(Genre.DETAILS, "Date"),

    DISTANCE(Genre.TRIP, "Distance"),
    TIME(Genre.TRIP, "Time"),
    START_TIME(Genre.TRIP, "Start time"),
    END_TIME(Genre.TRIP, "Finish time"),
    DRIVES(Genre.TRIP, "Drives"),

    PATH(Genre.ROUTE, "Path"),
    MAP(Genre.ROUTE, "Map"),

    TOP_SPEED(Genre.SPEED, "Top speed"),
    AVG_SPEED(Genre.SPEED, "Average"),

    BRAKING(Genre.PERFORMANCE, "Braking"),
    ACCEL(Genre.PERFORMANCE, "Acceleration"),
    CORNERING(Genre.PERFORMANCE, "Cornering"),

    REVS(Genre.ENGINE, "Highest revs"),

    FUEL_USED(Genre.FUEL, "Fuel used"),
    FUEL_COST(Genre.FUEL, "Cost"),
    ECONOMY(Genre.FUEL, "Economy"),

    ZERO_60(Genre.STANDING, "0–60 mph"),
    ZERO_100(Genre.STANDING, "0–100 km/h"),
    ;

    companion object {
        fun of(genre: Genre) = entries.filter { it.genre == genre }

        /** Blocks added after pictures were first saved: a saved picture from before them gets them switched on. */
        internal val ADDED_LATER = setOf(START_TIME, END_TIME, MAP, FUEL_USED, FUEL_COST, ECONOMY)
    }
}

enum class PanelStyle(val label: String) { GLASS("Glass"), SOLID("Solid"), NONE("None") }

enum class Place(val label: String) { TOP("Top"), MIDDLE("Middle"), BOTTOM("Bottom") }

/** How a picture is put together: which blocks, how dark the photo is behind it, the panel look and where it sits. */
data class ShareConfig(
    val blocks: Set<Block> = Block.entries.toSet(),
    val dim: Float = 0.5f,
    val panel: PanelStyle = PanelStyle.GLASS,
    val place: Place = Place.MIDDLE,
) {
    fun with(block: Block, on: Boolean) = copy(blocks = if (on) blocks + block else blocks - block)

    fun withGenre(genre: Genre, on: Boolean) = copy(blocks = if (on) blocks + Block.of(genre) else blocks - Block.of(genre).toSet())

    /**
     * For keeping between visits: "BLOCK,BLOCK;dim;PANEL;PLACE;KNOWN,KNOWN", where the last part is every block
     * there was when it was saved, so blocks added since come in switched on rather than missing.
     */
    fun encode(): String = "${blocks.joinToString(",") { it.name }};$dim;${panel.name};${place.name};${Block.entries.joinToString(",") { it.name }}"

    companion object {
        fun decode(s: String?): ShareConfig {
            val p = s?.split(';') ?: return ShareConfig()
            if (p.size < 4) return ShareConfig()
            fun names(s: String) = s.split(',').mapNotNull { n -> Block.entries.firstOrNull { it.name == n } }.toSet()
            val known = if (p.size >= 5) names(p[4]) else Block.entries.toSet() - Block.ADDED_LATER
            return runCatching {
                ShareConfig(
                    blocks = names(p[0]) + (Block.entries.toSet() - known),
                    dim = p[1].toFloat().coerceIn(0f, 0.9f),
                    panel = PanelStyle.valueOf(p[2]),
                    place = Place.valueOf(p[3]),
                )
            }.getOrDefault(ShareConfig())
        }
    }
}

/** Everything a picture could show, and what of it there is. A null means there's none of that (so its block is left out). */
class CardData(
    val title: String,
    val whenText: String,
    val car: String,
    val units: Units,
    val distanceM: Double? = null,
    val durationS: Double? = null,
    /** When the drive started and finished, as clock times ("7:42 AM"). */
    val startText: String? = null,
    val endText: String? = null,
    val drives: Int? = null,
    val topKmh: Float? = null,
    val avgKmh: Float? = null,
    val maxRpm: Float? = null,
    val brakeG: Float? = null,
    val accelG: Float? = null,
    val latG: Float? = null,
    val path: List<SessionPoint> = emptyList(),
    val pathHidden: Boolean = false,
    /** A 0–60 run: the time to 60 mph and to 100 km/h, in milliseconds. */
    val to60Ms: Long? = null,
    val to100Ms: Long? = null,
    /** Fuel: litres used, what it cost, and litres per 100 km. Estimates, from drives recorded with the adapter. */
    val fuelL: Double? = null,
    val cost: Double? = null,
    val litresPer100: Double? = null,
) {
    /** Whether there's something for [b] to show. */
    fun has(b: Block): Boolean = when (b) {
        Block.TITLE, Block.CAR, Block.DATE -> true
        Block.DISTANCE -> distanceM != null
        Block.TIME -> durationS != null
        Block.START_TIME -> startText != null
        Block.END_TIME -> endText != null
        Block.DRIVES -> drives != null
        Block.PATH -> path.size > 1 || pathHidden
        Block.MAP -> path.size > 1
        Block.TOP_SPEED -> topKmh != null && topKmh > 0f
        Block.AVG_SPEED -> avgKmh != null && avgKmh > 0f
        Block.BRAKING -> brakeG != null
        Block.ACCEL -> accelG != null
        Block.CORNERING -> latG != null
        Block.REVS -> maxRpm != null && maxRpm > 0f
        Block.ZERO_60 -> to60Ms != null
        Block.ZERO_100 -> to100Ms != null
        Block.FUEL_USED, Block.FUEL_COST, Block.ECONOMY -> hasFuel(b)
    }

    private fun hasFuel(b: Block): Boolean = when (b) {
        Block.FUEL_USED -> (fuelL ?: 0.0) > 0.0
        Block.FUEL_COST -> (cost ?: 0.0) > 0.0
        else -> litresPer100 != null
    }

    companion object {
        fun ofSession(
            session: Session,
            title: String,
            whenText: String,
            car: String,
            units: Units,
            hideEnds: Boolean,
            startText: String? = null,
            endText: String? = null,
        ): CardData {
            val path = if (hideEnds) session.trimmedPath(ShareCard.HIDE_ENDS_M) else session.path
            return CardData(
                title = title, whenText = whenText, car = car, units = units,
                distanceM = session.distanceM, durationS = session.durationS, startText = startText, endText = endText,
                topKmh = session.topKmh, avgKmh = session.avgMovingKmh, maxRpm = session.maxRpm,
                brakeG = session.peakBrakeG, accelG = session.peakAccelG, latG = session.peakLatG,
                path = path, pathHidden = hideEnds && path.size < 2 && session.path.size > 1,
            )
        }

        /** All the recordings added up: the profile. */
        fun ofProfile(sessions: List<Session>, car: String, units: Units, whenText: String): CardData {
            val real = sessions.filter { it.points.isNotEmpty() }
            val totalS = real.sumOf { it.durationS }
            val dist = real.sumOf { it.distanceM }
            return CardData(
                title = "My drives", whenText = whenText, car = car, units = units,
                distanceM = dist, durationS = totalS, drives = real.size,
                topKmh = real.maxOfOrNull { it.topKmh }, avgKmh = if (totalS > 0) (dist / totalS * 3.6).toFloat() else null,
                maxRpm = real.maxOfOrNull { it.maxRpm },
                brakeG = real.maxOfOrNull { it.peakBrakeG }, accelG = real.maxOfOrNull { it.peakAccelG }, latG = real.maxOfOrNull { it.peakLatG },
            )
        }

        /**
         * One calendar month of drives, from their summaries (so no recording has to be read). Fuel, cost and economy
         * only count drives that have a fuel figure, and economy only their distance, so a month of mixed drives with
         * and without the adapter isn't made to look thriftier than it was.
         */
        fun ofMonth(month: List<TripSummary>, monthName: String, car: String, units: Units): CardData {
            val dist = month.sumOf { it.distanceM }
            val moving = month.sumOf { it.movingSec }
            val fuelled = month.filter { it.fuelL != null }
            val fuel = fuelled.sumOf { it.fuelL!! }.takeIf { fuelled.isNotEmpty() }
            val fuelledDist = fuelled.sumOf { it.distanceM }
            val costs = month.mapNotNull { it.cost }
            return CardData(
                title = "My month", whenText = monthName, car = car, units = units,
                distanceM = dist, durationS = moving, drives = month.size,
                topKmh = month.maxOfOrNull { it.topKmh }, avgKmh = if (moving > 0) (dist / moving * 3.6).toFloat() else null,
                brakeG = month.maxOfOrNull { it.peakBrakeG }, accelG = month.maxOfOrNull { it.peakAccelG }, latG = month.maxOfOrNull { it.peakTurnG },
                fuelL = fuel, cost = costs.takeIf { it.isNotEmpty() }?.sum(),
                litresPer100 = if (fuel != null && fuelledDist >= 1_000.0) fuel / fuelledDist * 100_000.0 else null,
            )
        }

        fun ofRun(to60Ms: Long?, to100Ms: Long?, whenText: String, car: String, units: Units) =
            CardData(title = "0–60", whenText = whenText, car = car, units = units, to60Ms = to60Ms, to100Ms = to100Ms)
    }
}
