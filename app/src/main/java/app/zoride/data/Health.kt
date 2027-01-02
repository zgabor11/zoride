package app.zoride.data

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import app.zoride.model.vo2max
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass

/** Egészség- és kondícióadatok, amennyit a többi app a Health Connectbe ír. */
data class Health(
    val vo2max: Double? = null,
    val restingHeartRate: Long? = null,
    val sleepMinutes: Long? = null,
    val stepsToday: Long? = null,
    val weight: Double? = null,
    val bodyFat: Double? = null,
    val leanMass: Double? = null,
    /** Alvás percben az utolsó 14 éjszakára, az ébredés napja szerint, a legrégebbitől; 0 = nincs adat. */
    val nights: List<Pair<LocalDate, Long>> = emptyList(),
)

val healthPermissions = setOf(
    HealthPermission.getReadPermission(Vo2MaxRecord::class),
    HealthPermission.getReadPermission(RestingHeartRateRecord::class),
    HealthPermission.getReadPermission(SleepSessionRecord::class),
    HealthPermission.getReadPermission(StepsRecord::class),
    HealthPermission.getReadPermission(WeightRecord::class),
    HealthPermission.getReadPermission(BodyFatRecord::class),
    HealthPermission.getReadPermission(LeanBodyMassRecord::class),
)

/** VO₂max becslése a maximális és a nyugalmi pulzus arányából (Uth–Sørensen). */
fun estimateVo2max(maxHeartRate: Int, restingHeartRate: Long): Double? =
    if (restingHeartRate in 30..120) 15.3 * maxHeartRate / restingHeartRate else null

private suspend fun <T : Record> latest(client: HealthConnectClient, type: KClass<T>, days: Long): T? = runCatching {
    client.readRecords(
        ReadRecordsRequest(type, TimeRangeFilter.after(Instant.now().minusSeconds(days * 86_400)), ascendingOrder = false, pageSize = 1)
    ).records.firstOrNull()
}.getOrNull()

/** Minden értéket külön kér: a meg nem adott engedély ne vigye el a többit. */
suspend fun readHealth(client: HealthConnectClient): Health {
    val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
    val steps = runCatching {
        client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(midnight, Instant.now())))[StepsRecord.COUNT_TOTAL]
    }.getOrNull()
    val zone = ZoneId.systemDefault()
    val nights = runCatching {
        val slept = client.readRecords(
            ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.after(Instant.now().minusSeconds(15 * 86_400L)), pageSize = 200)
        ).records.groupBy { it.endTime.atZone(zone).toLocalDate() }
        // Ha több app is beírja ugyanazt az éjszakát, a leghosszabb számít, nem az összegük.
        val minutes = slept.mapValues { (_, list) -> list.maxOf { (it.endTime.epochSecond - it.startTime.epochSecond) / 60 } }
        if (minutes.isEmpty()) emptyList() else (13L downTo 0).map { LocalDate.now().minusDays(it).let { day -> day to (minutes[day] ?: 0L) } }
    }.getOrDefault(emptyList())
    return Health(
        latest(client, Vo2MaxRecord::class, 365)?.vo2MillilitersPerMinuteKilogram,
        latest(client, RestingHeartRateRecord::class, 30)?.beatsPerMinute,
        latest(client, SleepSessionRecord::class, 2)?.let { (it.endTime.epochSecond - it.startTime.epochSecond) / 60 },
        steps,
        latest(client, WeightRecord::class, 365)?.weight?.inKilograms,
        latest(client, BodyFatRecord::class, 365)?.percentage?.value,
        latest(client, LeanBodyMassRecord::class, 365)?.mass?.inKilograms,
        nights,
    )
}
