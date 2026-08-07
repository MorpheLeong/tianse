package com.tianse.skycolor.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class SavedCity(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
    val country: String = "",
    val isCurrent: Boolean = false,
    val names: LocalizedCityNames = LocalizedCityNames(),
    val admin1Names: LocalizedCityNames = LocalizedCityNames(),
    val countryCode: String = "",
) {
    fun displayName(locale: Locale = CityDisplayLocale.systemLocale()): String =
        names.displayName(locale, fallback = name)

    fun displayRegion(locale: Locale = CityDisplayLocale.systemLocale()): String {
        if (names.english.isBlank() && admin1Names.english.isBlank() && countryCode.isBlank()) {
            return country
        }
        return listOf(
            admin1Names.displayName(locale),
            localizedCountryName(countryCode, locale),
        ).filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { country }
    }
}

class CityStore(context: Context) {
    private val prefs = context.getSharedPreferences("saved_cities", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): List<SavedCity> {
        val current = SavedCity(
            id = CURRENT_ID,
            name = "Shanghai",
            latitude = 31.2304,
            longitude = 121.4737,
            zoneId = "Asia/Shanghai",
            isCurrent = true,
            names = shanghaiNames(),
            countryCode = "CN",
        )
        val stored = prefs.getString("cities", null)?.let {
            runCatching { json.decodeFromString(ListSerializer(SavedCity.serializer()), it) }.getOrNull()
        }.orEmpty().filterNot { it.isCurrent || it.id == CURRENT_ID }
        val cities = listOf(current) + stored
        val savedOrder = prefs.getString("order", null)?.let {
            runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull()
        }.orEmpty()
        return savedOrder.mapNotNull { id -> cities.firstOrNull { it.id == id } } +
            cities.filterNot { city -> savedOrder.contains(city.id) }
    }

    fun save(cities: List<SavedCity>) {
        val normalized = cities.filterNot { it.isCurrent || it.id == CURRENT_ID }
        prefs.edit().putString(
            "cities",
            json.encodeToString(ListSerializer(SavedCity.serializer()), normalized),
        ).putString(
            "order",
            json.encodeToString(ListSerializer(String.serializer()), cities.map { it.id }),
        ).apply()
    }

    fun activeId(cities: List<SavedCity>): String {
        val saved = prefs.getString("active", CURRENT_ID) ?: CURRENT_ID
        return saved.takeIf { id -> cities.any { it.id == id } } ?: CURRENT_ID
    }

    fun setActive(id: String) = prefs.edit().putString("active", id).apply()

    companion object {
        const val CURRENT_ID = "current"

        fun cityId(latitude: Double, longitude: Double): String =
            "city:${"%.4f".format(java.util.Locale.US, latitude)},${"%.4f".format(java.util.Locale.US, longitude)}"
    }
}
