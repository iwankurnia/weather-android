package com.iwankurnia.weather.data

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The id the current location goes by in [PlacesState.lastShown] and on the main screen's pages. */
const val CURRENT_PLACE_ID = "current"

/** A place the user saved from the search, with the region line shown under its name. */
data class SavedPlace(
    val id: String,
    val name: String,
    /** For example "West Java, Indonesia"; may be blank. */
    val region: String,
    val latitude: Double,
    val longitude: Double,
) {
    val target: PlaceTarget.Saved get() = PlaceTarget.Saved(id, name, latitude, longitude)
}

/** The saved places in the user's order, and which place was on screen last. */
data class PlacesState(
    val places: List<SavedPlace> = emptyList(),
    /** [CURRENT_PLACE_ID] or a saved place's id. */
    val lastShown: String = CURRENT_PLACE_ID,
) {
    /** The place last shown, or the current location when that place is no longer saved. */
    val lastShownTarget: PlaceTarget
        get() = places.firstOrNull { it.id == lastShown }?.target ?: PlaceTarget.Current

    /** Snapshot keys of every place in the list, the current location included. */
    val cacheKeys: Set<String> get() = places.mapTo(mutableSetOf(PlaceTarget.Current.key)) { it.target.key }
}

/**
 * The saved places, as one small JSON file in `filesDir`. Writes go to a temp file that is then
 * renamed over the old one (as in [SnapshotCache]), so a reader never sees half a file. An
 * unreadable file reads as no places. The file is read once, on first use; after that [state]
 * is the truth for the app, the widgets and the worker, which share one store.
 *
 * With [file] null nothing is persisted (tests and previews).
 */
class PlacesStore(
    private val file: File?,
    private val cache: SnapshotCache? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()
    private var loaded = false
    private val _state = MutableStateFlow(PlacesState())

    /** Empty until [load] (or any change) has read the file. */
    val state: StateFlow<PlacesState> = _state.asStateFlow()

    /** Reads the file on first use and returns the places. */
    suspend fun load(): PlacesState = mutex.withLock {
        ensureLoaded()
        _state.value
    }

    /**
     * Adds a place at the end of the list and returns it. A place within about 100 m of one
     * already saved is not added twice; that one is returned instead. [id] lets a place keep the
     * id its preview was loaded under, so the preview's cached weather carries over.
     */
    suspend fun add(
        name: String,
        region: String,
        latitude: Double,
        longitude: Double,
        id: String = UUID.randomUUID().toString(),
    ): SavedPlace {
        var result: SavedPlace? = null
        update { state ->
            val existing = state.places.firstOrNull { it.isNear(latitude, longitude) }
            if (existing != null) {
                result = existing
                state
            } else {
                val place = SavedPlace(id, name.trim(), region.trim(), latitude, longitude)
                result = place
                state.copy(places = state.places + place)
            }
        }
        return checkNotNull(result)
    }

    /**
     * Removes a saved place and, with [dropCache], its cached weather; the current location comes
     * back on screen if it was shown. Pass `dropCache = false` while Undo is still possible.
     */
    suspend fun remove(id: String, dropCache: Boolean = true) {
        update { state ->
            state.copy(
                places = state.places.filterNot { it.id == id },
                lastShown = if (state.lastShown == id) CURRENT_PLACE_ID else state.lastShown,
            )
        }
        if (dropCache) pruneCache()
    }

    /** Puts a removed [place] back at [index] (clamped), for Undo. Its weather reloads when shown. */
    suspend fun restore(place: SavedPlace, index: Int) {
        update { state ->
            if (state.places.any { it.id == place.id }) return@update state
            val list = state.places.toMutableList()
            list.add(index.coerceIn(0, list.size), place)
            state.copy(places = list)
        }
    }

    /**
     * Puts the saved places in the order of [orderedIds]. Unknown ids are ignored; places left
     * out keep their relative order after the others.
     */
    suspend fun reorder(orderedIds: List<String>) {
        update { state ->
            val byId = state.places.associateBy { it.id }
            val front = orderedIds.distinct().mapNotNull { byId[it] }
            state.copy(places = front + state.places.filterNot { it in front })
        }
    }

    /** Records the place on screen; false when it already was, or [id] is not a known place. */
    suspend fun setLastShown(id: String): Boolean {
        var changed = false
        update { state ->
            val known = id == CURRENT_PLACE_ID || state.places.any { it.id == id }
            if (!known || state.lastShown == id) {
                state
            } else {
                changed = true
                state.copy(lastShown = id)
            }
        }
        return changed
    }

    /** Drops cached weather of places no longer in the list, such as a preview that was not added. */
    suspend fun pruneCache() {
        val keys = load().cacheKeys
        attempt { cache?.retainOnly(keys) }
    }

    private suspend fun update(change: (PlacesState) -> PlacesState) = mutex.withLock {
        ensureLoaded()
        val next = change(_state.value)
        if (next != _state.value) {
            // A failed write still changes the list for this run; the next write tries again.
            attempt { write(next) }
            _state.value = next
        }
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        _state.value = read() ?: PlacesState()
        loaded = true
    }

    private suspend fun read(): PlacesState? {
        val source = file ?: return null
        return withContext(io) {
            attempt {
                if (!source.exists()) return@attempt null
                val stored = json.decodeFromString(SavedPlacesFile.serializer(), source.readText())
                if (stored.version != VERSION) return@attempt null
                val seen = mutableSetOf<String>()
                val places = stored.places
                    .filter { it.isValid() && seen.add(it.id) }
                    .map { SavedPlace(it.id, it.name, it.region, it.latitude, it.longitude) }
                PlacesState(places, stored.lastShown.ifBlank { CURRENT_PLACE_ID })
            }
        }
    }

    private suspend fun write(state: PlacesState) {
        val target = file ?: return
        val stored = SavedPlacesFile(
            version = VERSION,
            lastShown = state.lastShown,
            places = state.places.map { SavedPlaceDto(it.id, it.name, it.region, it.latitude, it.longitude) },
        )
        withContext(io) {
            target.parentFile?.mkdirs()
            val temp = File(target.path + ".tmp")
            temp.writeText(json.encodeToString(SavedPlacesFile.serializer(), stored))
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Runs [block], turning any failure except cancellation into null. */
    private inline fun <T> attempt(block: () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val VERSION = 1

        /** About 100 m: closer than this counts as the same place. */
        private const val SAME_PLACE_DEGREES = 0.001

        private val json = Json { ignoreUnknownKeys = true }

        /** The app's places file in `filesDir`. */
        fun inFilesDir(context: Context, cache: SnapshotCache): PlacesStore =
            PlacesStore(File(context.filesDir, "places.json"), cache)

        private fun SavedPlace.isNear(lat: Double, lon: Double) =
            abs(latitude - lat) < SAME_PLACE_DEGREES && abs(longitude - lon) < SAME_PLACE_DEGREES
    }
}

@Serializable
private data class SavedPlacesFile(
    val version: Int,
    val lastShown: String = CURRENT_PLACE_ID,
    val places: List<SavedPlaceDto> = emptyList(),
)

@Serializable
private data class SavedPlaceDto(
    val id: String,
    val name: String,
    val region: String = "",
    val latitude: Double,
    val longitude: Double,
) {
    fun isValid() = id.isNotBlank() && name.isNotBlank() &&
        latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0
}
