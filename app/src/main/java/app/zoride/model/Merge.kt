package app.zoride.model

import kotlin.math.abs

/** Ugyanaz a sport 5 percen belüli kezdéssel, mint egy törölt ("kezdés_SPORT") bejegyzés. */
fun isDeleted(w: Workout, deleted: Set<String>): Boolean = deleted.any {
    it.substringAfter('_') == w.sport.name && abs((it.substringBefore('_').toLongOrNull() ?: 0) - w.start) < 5 * 60_000
}

/**
 * Ugyanaz az edzés két forrásból: azonos sport, és a kezdés 5 percen belül, vagy a rövidebbnek
 * több mint a fele átfed a másikkal (pl. az órát menet közben újraindítottad; ilyenkor a hosszabb marad). A korábbi listaelem marad,
 * kivéve ha az új jóval hosszabb (pl. az órás app összeomlott, a telefon végig rögzített).
 */
fun merge(old: List<Workout>, new: List<Workout>): List<Workout> {
    val result = mutableListOf<Workout>()
    // A tárolt listából csak a kétszer bejegyzett (iker) edzések vonódnak össze, a többi érintetlen marad.
    for ((w, fresh) in old.map { it to false } + new.map { it to true }) {
        val same = result.indexOfFirst { twins(it, w) || fresh && it.sport == w.sport && (abs(it.start - w.start) < 5 * 60_000 || overlapping(it, w)) }
        if (same < 0) result += w
        else result[same] = result[same].let { kept ->
            val longer = if (abs(kept.start - w.start) < 5 * 60_000) w.meters > kept.meters * 1.2 + 500 else w.meters > kept.meters
            val it = if (longer) w else kept
            @Suppress("NAME_SHADOWING")
            val w = if (longer) kept else w
            it.copy(
                sport = if (kept.sport == w.sport) it.sport else likelier(kept, w),
                heartRate = it.heartRate ?: w.heartRate, ascent = it.ascent ?: w.ascent, hrv = it.hrv ?: w.hrv,
                peaks = it.peaks.ifEmpty { w.peaks }, normalized = it.normalized ?: w.normalized,
                name = it.name ?: w.name,
            )
        }
    }
    return result.sortedByDescending { it.start }
}

/** Ugyanaz az edzés két sportágként bejegyezve: azonos kezdés, közel azonos táv és idő. */
private fun twins(a: Workout, b: Workout) = abs(a.start - b.start) < 2 * 60_000 &&
    abs(a.meters - b.meters) <= maxOf(a.meters, b.meters) * 0.05 && abs(a.seconds - b.seconds) <= maxOf(a.seconds, b.seconds) * 0.15

/** Az „egyéb” helyett a konkrét sportág; két konkrét közül az átlagsebességhez illő. */
private fun likelier(a: Workout, b: Workout): Sport {
    if (a.sport == Sport.OTHER) return b.sport
    if (b.sport == Sport.OTHER) return a.sport
    val speed = if (a.seconds > 0) a.meters / a.seconds * 3.6 else 0.0
    val fits = if (speed > 14) Sport.BIKE else if (speed > 7.5) Sport.RUN else Sport.WALK
    return if (b.sport == fits) b.sport else a.sport
}

private fun overlapping(a: Workout, b: Workout): Boolean {
    val common = minOf(a.start + a.seconds * 1000, b.start + b.seconds * 1000) - maxOf(a.start, b.start)
    return common > minOf(a.seconds, b.seconds) * 500
}
