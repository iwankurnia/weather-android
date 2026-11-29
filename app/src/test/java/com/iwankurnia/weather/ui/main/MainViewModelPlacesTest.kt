package com.iwankurnia.weather.ui.main

import com.iwankurnia.weather.data.CURRENT_PLACE_ID
import com.iwankurnia.weather.data.LoadResult
import com.iwankurnia.weather.data.PlaceSearch
import com.iwankurnia.weather.data.PlaceTarget
import com.iwankurnia.weather.data.PlacesStore
import com.iwankurnia.weather.data.WeatherRepository
import com.iwankurnia.weather.data.source.GeoResult
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.model.WeatherSnapshot
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelPlacesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val here = SampleData.dayPartlyCloudy
    private val there = SampleData.nightRain

    /** One minute after [there] was fetched, so it counts as fresh. */
    private val clock = Clock.fixed(there.fetchedAt.plus(Duration.ofMinutes(1)), ZoneOffset.UTC)

    private val bandung = GeoResult(
        name = "Bandung",
        admin1 = "West Java",
        country = "Indonesia",
        latitude = -6.92222,
        longitude = 107.60694,
        region = "West Java, Indonesia",
    )

    /** Current location loads [here]; every saved place loads [there]. */
    private class FakeRepository(private val here: WeatherSnapshot, private val there: WeatherSnapshot) : WeatherRepository {
        val loads = mutableListOf<PlaceTarget>()
        var currentResult: LoadResult = LoadResult.Fresh(here)

        override suspend fun load(target: PlaceTarget, forceRefresh: Boolean): LoadResult {
            loads += target
            return if (target is PlaceTarget.Saved) LoadResult.Fresh(there) else currentResult
        }

        override suspend fun cached(target: PlaceTarget): WeatherSnapshot? = null
    }

    private class FakeSearch(var answer: List<GeoResult>? = emptyList()) : PlaceSearch {
        val queries = mutableListOf<String>()

        override suspend fun search(query: String): List<GeoResult>? {
            queries += query
            return answer
        }
    }

    private val repo = FakeRepository(here, there)
    private val search = FakeSearch()

    private fun store() = PlacesStore(File(tmp.root, "places.json"), cache = null, io = dispatcher)

    private fun viewModel(store: PlacesStore = store()) = MainViewModel(repo, store, search, clock)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun start_opensLastShownPage() = runTest(dispatcher) {
        val store = store()
        val place = store.add("Bandung", "West Java, Indonesia", -6.9, 107.6)
        store.setLastShown(place.id)

        val vm = viewModel(store)
        vm.start(hasLocation = true, locationAsked = true)
        advanceUntilIdle()

        assertEquals(place.id, vm.startPage.value)
    }

    @Test
    fun start_withLocationRefused_opensFirstSavedPlace() = runTest(dispatcher) {
        val store = store()
        val first = store.add("Bandung", "", -6.9, 107.6)
        store.add("London", "", 51.5, -0.1)

        val vm = viewModel(store)
        vm.start(hasLocation = false, locationAsked = true)
        advanceUntilIdle()

        assertEquals(first.id, vm.startPage.value)
        assertEquals(MainUiState.LocationDenied, vm.state.value)
    }

    @Test
    fun start_withNoSavedPlaces_opensCurrentLocation() = runTest(dispatcher) {
        val vm = viewModel()
        vm.start(hasLocation = false, locationAsked = false)
        advanceUntilIdle()

        assertEquals(CURRENT_PLACE_ID, vm.startPage.value)
        assertEquals(MainUiState.Welcome, vm.state.value)
    }

    @Test
    fun pageShown_loadsThatPlaceAndRecordsIt() = runTest(dispatcher) {
        val store = store()
        val place = store.add("Bandung", "West Java, Indonesia", -6.9, 107.6)
        val vm = viewModel(store)
        vm.start(hasLocation = true, locationAsked = true)
        advanceUntilIdle()
        val redrawsBefore = vm.widgetRedraws.value

        vm.onPageShown(place.id)
        advanceUntilIdle()

        assertEquals(MainUiState.Ready(there, staleSince = null), vm.page(place.id)?.state?.value)
        assertTrue(place.target in repo.loads)
        assertEquals(place.id, store.state.value.lastShown)
        // One redraw for the change of place, one when its weather arrived.
        assertEquals(redrawsBefore + 2, vm.widgetRedraws.value)
        // The current-location page is untouched.
        assertEquals(MainUiState.Ready(here, staleSince = null), vm.state.value)
    }

    @Test
    fun pageShown_freshWeatherIsNotFetchedAgain() = runTest(dispatcher) {
        val store = store()
        val place = store.add("Bandung", "", -6.9, 107.6)
        val vm = viewModel(store)

        vm.onPageShown(place.id)
        advanceUntilIdle()
        vm.onPageShown(CURRENT_PLACE_ID)
        advanceUntilIdle()
        vm.onPageShown(place.id)
        advanceUntilIdle()

        assertEquals(1, repo.loads.count { it == place.target })
        assertEquals(place.id, store.state.value.lastShown)
    }

    @Test
    fun pageShown_locationScreensWaitForTheUser() = runTest(dispatcher) {
        val vm = viewModel()
        vm.start(hasLocation = false, locationAsked = true)
        advanceUntilIdle()

        vm.onPageShown(CURRENT_PLACE_ID)
        advanceUntilIdle()

        assertEquals(MainUiState.LocationDenied, vm.state.value)
        assertTrue(repo.loads.isEmpty())
    }

    @Test
    fun refresh_onlyTheGivenPage() = runTest(dispatcher) {
        val store = store()
        val place = store.add("Bandung", "", -6.9, 107.6)
        val vm = viewModel(store)
        store.load()

        vm.refresh(force = true, placeId = place.id)
        advanceUntilIdle()

        assertEquals(listOf<PlaceTarget>(place.target), repo.loads)
        assertEquals(MainUiState.Loading, vm.state.value)
    }

    @Test
    fun search_ignoresShortQueriesAndDebounces() = runTest(dispatcher) {
        search.answer = listOf(bandung)
        val vm = viewModel()

        vm.onQueryChange("B")
        advanceUntilIdle()
        assertEquals(SearchUi.Idle, vm.search.value)
        assertTrue(search.queries.isEmpty())

        vm.onQueryChange("Ba")
        advanceTimeBy(100)
        vm.onQueryChange("Ban")
        advanceTimeBy(100)
        vm.onQueryChange("Band ")
        advanceTimeBy(299)
        runCurrent()
        assertTrue(search.queries.isEmpty())
        advanceUntilIdle()

        assertEquals(listOf("Band"), search.queries)
        assertEquals(SearchUi.Results(listOf(bandung)), vm.search.value)
        assertEquals("Band ", vm.query.value)
    }

    @Test
    fun search_failureAndNothingFound() = runTest(dispatcher) {
        val vm = viewModel()

        search.answer = null
        vm.onQueryChange("Atlantis")
        advanceUntilIdle()
        assertEquals(SearchUi.Failed, vm.search.value)

        search.answer = emptyList()
        vm.onQueryChange("Atlantiss")
        advanceUntilIdle()
        assertEquals(SearchUi.NoResults, vm.search.value)

        vm.clearSearch()
        assertEquals("", vm.query.value)
        assertEquals(SearchUi.Idle, vm.search.value)
    }

    @Test
    fun preview_loadsThePlaceAndAddKeepsIt() = runTest(dispatcher) {
        val store = store()
        val vm = viewModel(store)
        vm.onQueryChange("Bandung")

        vm.openPreview(bandung)
        assertEquals(MainUiState.Loading, vm.preview.value?.state)
        advanceUntilIdle()

        val preview = requireNotNull(vm.preview.value)
        assertEquals(MainUiState.Ready(there, staleSince = null), preview.state)
        val loaded = repo.loads.single() as PlaceTarget.Saved
        assertEquals("Bandung", loaded.name)
        assertEquals(-6.92222, loaded.latitude, 1e-9)
        assertEquals(preview.placeId, loaded.id)

        vm.addPreview()
        advanceUntilIdle()

        val saved = store.state.value.places.single()
        assertEquals(preview.placeId, saved.id)
        assertEquals("West Java, Indonesia", saved.region)
        assertNull(vm.preview.value)
        assertEquals(saved.id, vm.pendingJump.value)
        assertEquals("", vm.query.value)

        vm.jumpHandled()
        assertNull(vm.pendingJump.value)
    }

    @Test
    fun preview_addingASavedPlaceAgainJumpsToIt() = runTest(dispatcher) {
        val store = store()
        val existing = store.add("Bandung", "West Java, Indonesia", -6.92222, 107.60694)
        val vm = viewModel(store)

        vm.openPreview(bandung)
        advanceUntilIdle()
        vm.addPreview()
        advanceUntilIdle()

        assertEquals(listOf(existing), store.state.value.places)
        assertEquals(existing.id, vm.pendingJump.value)
    }

    @Test
    fun preview_cancelKeepsTheListAsItWas() = runTest(dispatcher) {
        val store = store()
        val vm = viewModel(store)

        vm.openPreview(bandung)
        advanceUntilIdle()
        vm.cancelPreview()
        advanceUntilIdle()

        assertNull(vm.preview.value)
        assertTrue(store.state.value.places.isEmpty())
        assertNull(vm.pendingJump.value)
    }

    @Test
    fun removeAndReorder_updateTheList() = runTest(dispatcher) {
        val store = store()
        val a = store.add("A", "", 1.0, 1.0)
        val b = store.add("B", "", 2.0, 2.0)
        val c = store.add("C", "", 3.0, 3.0)
        store.setLastShown(b.id)
        val vm = viewModel(store)
        val redrawsBefore = vm.widgetRedraws.value

        vm.reorderPlaces(listOf(c.id, b.id, a.id))
        advanceUntilIdle()
        assertEquals(listOf(c, b, a), store.state.value.places)

        vm.removePlace(b.id)
        advanceUntilIdle()
        assertEquals(listOf(c, a), store.state.value.places)
        assertNull(vm.page(b.id))
        // The removed place was the one the widgets showed, so they are redrawn.
        assertEquals(CURRENT_PLACE_ID, store.state.value.lastShown)
        assertEquals(redrawsBefore + 1, vm.widgetRedraws.value)
    }

    @Test
    fun jumpTo_setsThePendingJump() = runTest(dispatcher) {
        val vm = viewModel()
        vm.jumpTo(CURRENT_PLACE_ID)
        assertEquals(CURRENT_PLACE_ID, vm.pendingJump.value)
    }

    @Test
    fun undoRemove_putsThePlaceBackWhereItWas() = runTest(dispatcher) {
        val store = store()
        val a = store.add("A", "", 1.0, 1.0)
        val b = store.add("B", "", 2.0, 2.0)
        val c = store.add("C", "", 3.0, 3.0)
        val vm = viewModel(store)

        vm.removePlace(b.id)
        advanceUntilIdle()
        assertEquals(MainViewModel.RemovedPlace(b, 1), vm.lastRemoved.value)
        assertEquals(listOf(a, c), store.state.value.places)

        vm.undoRemove()
        advanceUntilIdle()
        assertEquals(listOf(a, b, c), store.state.value.places)
        assertNull(vm.lastRemoved.value)

        vm.removePlace(c.id)
        advanceUntilIdle()
        vm.forgetRemoved()
        vm.undoRemove()
        advanceUntilIdle()
        assertEquals(listOf(a, b), store.state.value.places)
    }
}
