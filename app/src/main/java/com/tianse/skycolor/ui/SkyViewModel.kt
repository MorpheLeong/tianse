package com.tianse.skycolor.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tianse.skycolor.R
import com.tianse.skycolor.data.CitySearchRepository
import com.tianse.skycolor.data.CityStore
import com.tianse.skycolor.data.GeocodingResult
import com.tianse.skycolor.data.SavedCity
import com.tianse.skycolor.data.SimulationPlace
import com.tianse.skycolor.data.SimulationSettings
import com.tianse.skycolor.data.SkyClock
import com.tianse.skycolor.data.SkyRepository
import com.tianse.skycolor.data.SkySimulationStore
import com.tianse.skycolor.data.SkyState
import com.tianse.skycolor.data.SunCalculator
import com.tianse.skycolor.widget.WidgetUpdateScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

class SkyViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SkyRepository(app)
    private val cityStore = CityStore(app)
    private val citySearch = CitySearchRepository(app)
    private val simulationStore = SkySimulationStore(app)

    private var realState = repo.currentCachedState()
    private val _cities = MutableStateFlow(cityStore.load())
    val cities: StateFlow<List<SavedCity>> = _cities.asStateFlow()

    private val initialStates = _cities.value.associate { city ->
        city.id to if (city.isCurrent) realState else repo.localState(city, realState.weather)
    }
    private val _cityStates = MutableStateFlow(initialStates)
    val cityStates: StateFlow<Map<String, SkyState>> = _cityStates.asStateFlow()

    private val _selectedCityId = MutableStateFlow(cityStore.activeId(_cities.value))
    val selectedCityId: StateFlow<String> = _selectedCityId.asStateFlow()

    private val _state = MutableStateFlow(selectedRealState())
    val state: StateFlow<SkyState?> = _state.asStateFlow()

    private val _simulation = MutableStateFlow<SimulationSettings?>(null)
    val simulation: StateFlow<SimulationSettings?> = _simulation.asStateFlow()

    private val _searchResults = MutableStateFlow<List<GeocodingResult>>(emptyList())
    val searchResults: StateFlow<List<GeocodingResult>> = _searchResults.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private var refreshJob: Job? = null
    private var searchJob: Job? = null

    init {
        refreshRemote(force = false)
        viewModelScope.launch {
            val localized = citySearch.localizeSavedCities(_cities.value)
            if (localized != _cities.value) {
                _cities.value = localized
                cityStore.save(localized)
                _cityStates.value = localized.associate { city ->
                    city.id to if (city.isCurrent) realState else repo.localState(city, realState.weather)
                }
                if (_simulation.value == null) _state.value = selectedRealState()
            }
            refreshSavedCities()
        }
        viewModelScope.launch {
            while (true) {
                delay(60_000L - System.currentTimeMillis() % 60_000L)
                updateClock()
            }
        }
    }

    private fun selectedRealState(): SkyState =
        _cityStates.value[_selectedCityId.value] ?: realState

    fun onForeground() {
        updateClock()
        refreshRemote(force = false)
        refreshCity(_selectedCityId.value)
    }

    fun updateClock() {
        val updated = _cityStates.value.mapValues { (_, old) ->
            val now = SkyClock.now(old.now.zone)
            val sunTimes = if (now.toLocalDate() != old.now.toLocalDate()) {
                SunCalculator.sunTimes(old.location.latitude, old.location.longitude, now.toLocalDate(), now.zone)
            } else old.sunTimes
            old.copy(now = now, sunTimes = sunTimes)
        }
        _cityStates.value = updated
        updated[CityStore.CURRENT_ID]?.let { realState = it }
        if (_simulation.value == null) _state.value = selectedRealState()
    }

    fun selectCity(id: String) {
        if (_cities.value.none { it.id == id }) return
        _selectedCityId.value = id
        cityStore.setActive(id)
        if (_simulation.value == null) _state.value = selectedRealState()
        refreshCity(id)
    }

    fun searchCities(query: String) {
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            _searching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _searching.value = true
            _searchResults.value = emptyList()
            try {
                _searchResults.value = citySearch.search(query)
            } catch (e: Exception) {
                Log.w("SkyViewModel", "city search failed", e)
                _searchResults.value = emptyList()
            } finally {
                _searching.value = false
            }
        }
    }

    fun addCity(result: GeocodingResult) {
        val city = result.toSavedCity()
        val existingIndex = _cities.value.indexOfFirst { it.id == city.id }
        if (existingIndex >= 0) {
            val localized = _cities.value.toMutableList().apply { set(existingIndex, city) }
            _cities.value = localized
            cityStore.save(localized)
            _cityStates.value = _cityStates.value + (city.id to repo.localState(city, realState.weather))
            selectCity(city.id)
            return
        }
        _cities.value = _cities.value + city
        cityStore.save(_cities.value)
        _cityStates.value = _cityStates.value + (city.id to repo.localState(city, realState.weather))
        selectCity(city.id)
    }

    fun removeCity(id: String) {
        if (id == CityStore.CURRENT_ID) return
        val index = _cities.value.indexOfFirst { it.id == id }
        if (index < 0) return
        val next = _cities.value.filterNot { it.id == id }
        _cities.value = next
        _cityStates.value = _cityStates.value - id
        cityStore.save(next)
        if (_selectedCityId.value == id) selectCity(next[(index - 1).coerceAtLeast(0)].id)
    }

    fun moveCity(id: String, targetIndex: Int, persist: Boolean = true) {
        val list = _cities.value.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = targetIndex.coerceIn(0, list.lastIndex)
        if (from == to) return
        val city = list.removeAt(from)
        list.add(to, city)
        _cities.value = list
        if (persist) cityStore.save(list)
    }

    fun persistCityOrder() {
        cityStore.save(_cities.value)
    }

    private fun refreshSavedCities() {
        _cities.value.filterNot { it.isCurrent }.forEach { refreshCity(it.id) }
    }

    private fun refreshCity(id: String) {
        val city = _cities.value.firstOrNull { it.id == id } ?: return
        if (city.isCurrent) return
        viewModelScope.launch {
            runCatching { repo.fetchCityState(city) }.onSuccess { fresh ->
                _cityStates.value = _cityStates.value + (id to fresh)
                if (_selectedCityId.value == id && _simulation.value == null) _state.value = fresh
            }.onFailure { Log.w("SkyViewModel", "city refresh failed: ${city.displayName()}", it) }
        }
    }

    fun enterSimulation() {
        if (_simulation.value != null) return
        val base = selectedRealState()
        val now = base.now
        setSimulation(SimulationSettings(base.location.name, base.location.latitude, base.location.longitude,
            now.zone.id, now.toLocalDate(), now.hour * 60 + now.minute))
    }

    fun exitSimulation() {
        _simulation.value = null
        updateClock()
    }

    fun selectSimulationPlace(place: SimulationPlace) {
        _simulation.value?.copy(name = place.name, latitude = place.latitude,
            longitude = place.longitude, zoneId = place.zoneId)?.let(::setSimulation)
    }

    fun setSimulationDate(date: LocalDate) {
        _simulation.value?.copy(date = date)?.let(::setSimulation)
    }

    fun setSimulationMinute(minute: Int) {
        _simulation.value?.copy(minuteOfDay = minute.coerceIn(0, 1439))?.let(::setSimulation)
    }

    fun setSimulationCoordinates(latitude: Double, longitude: Double) {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return
        _simulation.value?.copy(
            name = getApplication<Application>().getString(R.string.custom_location),
            latitude = latitude,
            longitude = longitude,
        )?.let(::setSimulation)
    }

    fun advanceSimulation(minutes: Int) {
        val current = _simulation.value ?: return
        val total = current.minuteOfDay + minutes
        setSimulation(current.copy(
            date = current.date.plusDays(Math.floorDiv(total, 1440).toLong()),
            minuteOfDay = Math.floorMod(total, 1440),
        ))
    }

    fun applySimulationToWidgets() {
        _simulation.value?.let(simulationStore::save)
        syncWidgetsImmediately()
    }

    fun restoreRealWidgets() {
        simulationStore.clear()
        syncWidgetsImmediately()
    }

    private fun setSimulation(settings: SimulationSettings) {
        _simulation.value = settings
        _state.value = simulationStore.state(settings, selectedRealState())
    }

    fun refresh() = refreshRemote(force = true)

    private fun refreshRemote(force: Boolean) {
        if (refreshJob?.isActive == true || (!force && repo.isCacheFresh())) return
        refreshJob = viewModelScope.launch {
            try {
                realState = repo.fetchSkyState()
                _cityStates.value = _cityStates.value + (CityStore.CURRENT_ID to realState)
                if (_selectedCityId.value == CityStore.CURRENT_ID && _simulation.value == null) _state.value = realState
                WidgetUpdateScheduler.updateNow(getApplication())
            } catch (e: Exception) {
                Log.e("SkyViewModel", "refresh failed", e)
            } finally {
            }
        }
    }

    private fun syncWidgetsImmediately() {
        viewModelScope.launch {
            runCatching { WidgetUpdateScheduler.updateImmediately(getApplication()) }
                .onFailure { Log.w("SkyViewModel", "immediate widget update failed", it) }
        }
    }
}
