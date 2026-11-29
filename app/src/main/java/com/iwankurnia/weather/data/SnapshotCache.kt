package com.iwankurnia.weather.data

import android.content.Context
import com.iwankurnia.weather.model.AirQuality
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.DayForecast
import com.iwankurnia.weather.model.Details
import com.iwankurnia.weather.model.ForecastStep
import com.iwankurnia.weather.model.HourForecast
import com.iwankurnia.weather.model.Now
import com.iwankurnia.weather.model.Observation
import com.iwankurnia.weather.model.Place
import com.iwankurnia.weather.model.WeatherSnapshot
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The last good [WeatherSnapshot] of each place (keyed by [PlaceTarget.key]), as one JSON file.
 * Writes go to a temp file that is then renamed over the old one, so a reader (the widget)
 * never sees a half-written file. Any unreadable file, or one from another version, reads as
 * empty.
 */
class SnapshotCache(
    private val file: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()

    suspend fun snapshot(key: String = PlaceTarget.Current.key): WeatherSnapshot? =
        read { it.snapshots[key]?.toModel() }

    /** Saves [snapshot] for [key], keeping the other places. */
    suspend fun save(key: String, snapshot: WeatherSnapshot) = withContext(io) {
        mutex.withLock {
            val existing = readUnlocked()?.snapshots.orEmpty()
            val cacheFile = CacheFile(VERSION, existing + (key to snapshot.toDto()))
            write(cacheFile)
        }
    }

    /** Drops the snapshots of places no longer in [keys] (after a saved place is removed). */
    suspend fun retainOnly(keys: Set<String>) = withContext(io) {
        mutex.withLock {
            val existing = readUnlocked() ?: return@withLock
            if (existing.snapshots.keys.all { it in keys }) return@withLock
            write(existing.copy(snapshots = existing.snapshots.filterKeys { it in keys }))
        }
    }

    private fun write(cacheFile: CacheFile) {
        val text = json.encodeToString(CacheFile.serializer(), cacheFile)
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.writeText(text)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun readUnlocked(): CacheFile? = try {
        if (!file.exists()) {
            null
        } else {
            json.decodeFromString(CacheFile.serializer(), file.readText()).takeIf { it.version == VERSION }
        }
    } catch (e: Exception) {
        null
    }

    /** Decodes the file and maps it with [pick]; null when missing, corrupt or from another version. */
    private suspend fun <T> read(pick: (CacheFile) -> T?): T? = withContext(io) {
        mutex.withLock {
            try {
                readUnlocked()?.let(pick)
            } catch (e: Exception) {
                null
            }
        }
    }

    companion object {
        /** 2: per-place snapshots, hourly series and time zone (1.1). Version 1 files read as empty. */
        private const val VERSION = 2
        private val json = Json { ignoreUnknownKeys = true }

        /** The app's cache file in `filesDir`. */
        fun inFilesDir(context: Context): SnapshotCache =
            SnapshotCache(File(context.filesDir, "weather-cache.json"))
    }
}

// --- @Serializable mirrors of the model, so the model itself stays free of serialisation ---

@Serializable
private data class CacheFile(val version: Int, val snapshots: Map<String, SnapshotDto> = emptyMap())

@Serializable
private data class SnapshotDto(
    val place: PlaceDto,
    val now: NowDto,
    val todayHighC: Double,
    val todayLowC: Double,
    val steps: List<StepDto>,
    val days: List<DayDto>,
    val details: DetailsDto,
    val air: AirDto?,
    val summary: String,
    val fetchedAt: String,
    val hours: List<HourDto> = emptyList(),
    val observation: ObservationDto? = null,
)

@Serializable
private data class PlaceDto(val areaName: String, val latitude: Double, val longitude: Double, val zoneId: String)

@Serializable
private data class NowDto(
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPct: Int,
    val condition: String,
    val windKmh: Double,
    val windFromDeg: Int,
    val isDay: Boolean,
)

@Serializable
private data class StepDto(
    val time: String,
    val temperatureC: Double,
    val condition: String,
    val isDay: Boolean,
    val rainChancePct: Int?,
)

@Serializable
private data class HourDto(
    val time: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPct: Int,
    val dewPointC: Double,
    val condition: String,
    val isDay: Boolean,
    val rainChancePct: Int?,
    val rainMm: Double,
    val uvIndex: Double?,
    val windKmh: Double,
    val windFromDeg: Int,
    val gustKmh: Double?,
    val usAqi: Int?,
)

@Serializable
private data class DayDto(
    val date: String,
    val lowC: Double,
    val highC: Double,
    val condition: String,
    val rainChancePct: Int?,
    val rainMm: Double? = null,
    val uvMax: Double? = null,
    val sunrise: String? = null,
    val sunset: String? = null,
)

@Serializable
private data class AirDto(val usAqi: Int, val stationName: String?, val attribution: String?, val modelled: Boolean)

@Serializable
private data class DetailsDto(
    val uvIndex: Double?,
    val dewPointC: Double?,
    val gustKmh: Double?,
    val rainLast24hMm: Double?,
    val rainTomorrowMm: Double?,
    val sunrise: String,
    val sunset: String,
)

@Serializable
private data class ObservationDto(val stationId: String, val stationName: String?, val observedAt: String, val distanceKm: Double)

private fun WeatherSnapshot.toDto() = SnapshotDto(
    place = PlaceDto(place.areaName, place.latitude, place.longitude, place.zoneId),
    now = NowDto(
        now.temperatureC, now.feelsLikeC, now.humidityPct, now.condition.name,
        now.windKmh, now.windFromDeg, now.isDay,
    ),
    todayHighC = todayHighC,
    todayLowC = todayLowC,
    steps = steps.map { StepDto(it.time.toString(), it.temperatureC, it.condition.name, it.isDay, it.rainChancePct) },
    days = days.map {
        DayDto(
            it.date.toString(), it.lowC, it.highC, it.condition.name, it.rainChancePct,
            it.rainMm, it.uvMax, it.sunrise?.toString(), it.sunset?.toString(),
        )
    },
    details = DetailsDto(
        details.uvIndex, details.dewPointC, details.gustKmh, details.rainLast24hMm, details.rainTomorrowMm,
        details.sunrise.toString(), details.sunset.toString(),
    ),
    air = air?.let { AirDto(it.usAqi, it.stationName, it.attribution, it.modelled) },
    summary = summary,
    fetchedAt = fetchedAt.toString(),
    hours = hours.map {
        HourDto(
            it.time.toString(), it.temperatureC, it.feelsLikeC, it.humidityPct, it.dewPointC, it.condition.name,
            it.isDay, it.rainChancePct, it.rainMm, it.uvIndex, it.windKmh, it.windFromDeg, it.gustKmh, it.usAqi,
        )
    },
    observation = observation?.let { ObservationDto(it.stationId, it.stationName, it.observedAt.toString(), it.distanceKm) },
)

private fun SnapshotDto.toModel() = WeatherSnapshot(
    place = Place(place.areaName, place.latitude, place.longitude, place.zoneId),
    now = Now(
        now.temperatureC, now.feelsLikeC, now.humidityPct, Condition.valueOf(now.condition),
        now.windKmh, now.windFromDeg, now.isDay,
    ),
    todayHighC = todayHighC,
    todayLowC = todayLowC,
    steps = steps.map {
        ForecastStep(LocalDateTime.parse(it.time), it.temperatureC, Condition.valueOf(it.condition), it.isDay, it.rainChancePct)
    },
    days = days.map {
        DayForecast(
            LocalDate.parse(it.date), it.lowC, it.highC, Condition.valueOf(it.condition), it.rainChancePct,
            it.rainMm, it.uvMax, it.sunrise?.let(LocalTime::parse), it.sunset?.let(LocalTime::parse),
        )
    },
    details = Details(
        details.uvIndex, details.dewPointC, details.gustKmh, details.rainLast24hMm, details.rainTomorrowMm,
        LocalTime.parse(details.sunrise), LocalTime.parse(details.sunset),
    ),
    air = air?.let { AirQuality(it.usAqi, it.stationName, it.attribution, it.modelled) },
    summary = summary,
    fetchedAt = Instant.parse(fetchedAt),
    hours = hours.map {
        HourForecast(
            LocalDateTime.parse(it.time), it.temperatureC, it.feelsLikeC, it.humidityPct, it.dewPointC,
            Condition.valueOf(it.condition), it.isDay, it.rainChancePct, it.rainMm, it.uvIndex, it.windKmh,
            it.windFromDeg, it.gustKmh, it.usAqi,
        )
    },
    observation = observation?.let { Observation(it.stationId, it.stationName, Instant.parse(it.observedAt), it.distanceKm) },
)
