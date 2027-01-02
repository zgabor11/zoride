package app.zoride.model

import app.zoride.data.Sample
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.pow
import kotlin.math.roundToInt

/** A teljesítménygörbe időtartamai másodpercben. */
val PEAK_SECONDS = listOf(1, 2, 5, 10, 20, 30, 60, 120, 300, 600, 1200, 1800, 3600)

/** Másodpercenkénti teljesítmény; a 10 mp-nél hosszabb kimaradás nulla (állás). */
fun powerPerSecond(samples: List<Sample>): FloatArray {
    val known = samples.filter { it.time != null && it.power != null }
    if (known.size < 2) return FloatArray(0)
    val first = known.first().time!!.toInt()
    val result = FloatArray(known.last().time!!.toInt() - first + 1)
    var previous = first - 1
    known.forEach { s ->
        val at = s.time!!.toInt() - first
        val from = previous - first + 1
        if (at - from < 10) for (i in from.coerceAtLeast(0)..at) result[i] = s.power!!
        else result[at] = s.power!!
        previous = s.time.toInt()
    }
    return result
}

/** A legjobb átlagteljesítmény minden időtartamra, ami belefér az aktivitásba. */
fun peakPowers(watts: FloatArray): List<Int> = PEAK_SECONDS.takeWhile { it <= watts.size }.map { length ->
    var sum = 0.0
    var best = 0.0
    watts.forEachIndexed { i, w ->
        sum += w
        if (i >= length) sum -= watts[i - length]
        if (i >= length - 1) best = maxOf(best, sum / length)
    }
    best.roundToInt()
}

/** Normalizált teljesítmény: a 30 mp-es gördülő átlag negyedik hatványainak átlagából. 5 percnél rövidebbre null. */
fun normalizedPower(watts: FloatArray): Int? {
    if (watts.size < 300) return null
    var sum = 0.0
    var total = 0.0
    var count = 0
    watts.forEachIndexed { i, w ->
        sum += w
        if (i >= 30) sum -= watts[i - 30]
        if (i >= 29) { total += (sum / 30).pow(4); count++ }
    }
    return (total / count).pow(0.25).roundToInt().takeIf { it > 0 }
}

/** Egy időtartam legjobbja és az az aktivitás, amelyikben született. */
data class PowerRecord(val seconds: Int, val watts: Int, val workout: Workout)

fun powerRecords(list: List<Workout>): List<PowerRecord> = PEAK_SECONDS.mapIndexedNotNull { i, seconds ->
    list.filter { it.peaks.size > i && it.peaks[i] > 0 }.maxByOrNull { it.peaks[i] }?.let { PowerRecord(seconds, it.peaks[i], it) }
}

/** Küszöbteljesítmény (FTP) becslése: az utolsó egy év legjobb 20 percének 95%-a. */
fun estimateFtp(list: List<Workout>, today: LocalDate, zone: ZoneId): Int? {
    val index = PEAK_SECONDS.indexOf(1200)
    return list.filter { it.normalized != null && it.date(zone).isAfter(today.minusYears(1)) }.mapNotNull { it.peaks.getOrNull(index) }
        .maxOrNull()?.takeIf { it > 0 }?.let { (it * 0.95).roundToInt() }
}

/** Egy hónap edzésterhelése (TSS) és időre súlyozott intenzitása (IF); adat nélkül 0. */
data class MonthLoad(val month: YearMonth, val stress: Float, val intensity: Float)

fun monthlyStress(list: List<Workout>, today: LocalDate, zone: ZoneId, ftp: Int): List<MonthLoad> {
    val byMonth = list.filter { it.normalized != null }.groupBy { YearMonth.from(it.date(zone)) }
    return (11 downTo 0).map { back ->
        val month = YearMonth.from(today).minusMonths(back.toLong())
        val rides = byMonth[month].orEmpty()
        var stress = 0.0
        var weighted = 0.0
        var seconds = 0L
        rides.forEach {
            val intensity = it.normalized!!.toDouble() / ftp
            stress += it.seconds / 3600.0 * intensity * intensity * 100
            weighted += intensity * it.seconds
            seconds += it.seconds
        }
        MonthLoad(month, stress.toFloat(), if (seconds > 0) (weighted / seconds).toFloat() else 0f)
    }
}
