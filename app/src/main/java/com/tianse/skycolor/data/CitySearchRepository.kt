package com.tianse.skycolor.data

import android.content.Context
import android.icu.text.Transliterator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.abs

data class GeocodingResult(
    val id: Long,
    val names: LocalizedCityNames,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val countryCode: String,
    val admin1Names: LocalizedCityNames,
    val matchedName: String = "",
) {
    val name: String get() = names.displayName()
    val country: String get() = localizedCountryName(countryCode)
    val admin1: String get() = admin1Names.displayName()

    fun toSavedCity() = SavedCity(
        id = CityStore.cityId(latitude, longitude),
        name = names.english.ifBlank { name },
        latitude = latitude,
        longitude = longitude,
        zoneId = timezone,
        country = listOf(admin1, country).filter { it.isNotBlank() }.distinct().joinToString(" · "),
        names = names,
        admin1Names = admin1Names,
        countryCode = countryCode,
    )
}

/**
 * 完全本地的城市搜索。
 *
 * 数据来自 GeoNames cities15000，并在构建时进一步限定为人口 >= 5 万或一级行政区首府。
 * 每条记录只属于 populated place，搜索索引包含本地名、英文转写和多语种别名。
 */
class CitySearchRepository(context: Context) {
    private val appContext = context.applicationContext

    @Volatile
    private var cachedEntries: List<CityEntry>? = null

    suspend fun search(query: String): List<GeocodingResult> = withContext(Dispatchers.Default) {
        val queryVariants = queryVariants(query)
        if (queryVariants.none { it.length >= 2 }) return@withContext emptyList()

        entries().asSequence()
            .mapNotNull { city ->
                val rank = queryVariants.minOf { variant ->
                    when {
                        city.searchNames.contains(",$variant,") -> 0
                        city.searchNames.contains(",$variant") -> 1
                        else -> 2
                    }
                }.takeIf { it < 2 } ?: return@mapNotNull null
                SearchMatch(city, rank)
            }
            .sortedWith(compareBy<SearchMatch> { it.rank }.thenByDescending { it.city.population })
            .take(12)
            .map { match ->
                val city = match.city
                GeocodingResult(
                    id = city.id,
                    names = city.names,
                    latitude = city.latitude,
                    longitude = city.longitude,
                    timezone = city.timezone,
                    countryCode = city.countryCode,
                    admin1Names = city.admin1Names,
                    matchedName = query.trim().takeUnless {
                        fold(it) == fold(city.names.displayName())
                    }.orEmpty(),
                )
            }
            .toList()
    }

    /** Upgrade cities saved by older builds that persisted only one frozen display name. */
    suspend fun localizeSavedCities(cities: List<SavedCity>): List<SavedCity> =
        withContext(Dispatchers.Default) {
            cities.map { saved ->
                if (saved.isCurrent || saved.names.english.isNotBlank()) return@map saved
                val city = entries().firstOrNull {
                    abs(it.latitude - saved.latitude) < 0.00001 &&
                        abs(it.longitude - saved.longitude) < 0.00001
                } ?: return@map saved
                saved.copy(
                    name = city.names.english.ifBlank { saved.name },
                    country = listOf(
                        city.admin1Names.english,
                        localizedCountryName(city.countryCode, Locale.ENGLISH),
                    ).filter { it.isNotBlank() }.distinct().joinToString(" · "),
                    names = city.names,
                    admin1Names = city.admin1Names,
                    countryCode = city.countryCode,
                )
            }
        }

    private fun entries(): List<CityEntry> {
        cachedEntries?.let { return it }
        return synchronized(this) {
            cachedEntries ?: loadEntries().also { cachedEntries = it }
        }
    }

    private fun loadEntries(): List<CityEntry> {
        val result = ArrayList<CityEntry>(14_000)
        GZIPInputStream(appContext.assets.open("cities_geonames.bin")).bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val fields = line.split('\t', limit = 19)
                if (fields.size < 19) return@forEach
                result += CityEntry(
                    id = fields[0].toLongOrNull() ?: return@forEach,
                    names = LocalizedCityNames(
                        english = fields[1],
                        chinese = fields[2],
                        simplifiedChinese = fields[3],
                        traditionalChinese = fields[4],
                        japanese = fields[5],
                        korean = fields[6],
                    ),
                    latitude = fields[7].toDoubleOrNull() ?: return@forEach,
                    longitude = fields[8].toDoubleOrNull() ?: return@forEach,
                    countryCode = fields[9],
                    admin1Names = LocalizedCityNames(
                        english = fields[10],
                        chinese = fields[11],
                        simplifiedChinese = fields[12],
                        traditionalChinese = fields[13],
                        japanese = fields[14],
                        korean = fields[15],
                    ),
                    timezone = fields[16],
                    population = fields[17].toLongOrNull() ?: 0L,
                    // Keep the index in its source scripts. Only the short user query is
                    // transliterated, avoiding an expensive whole-database ICU pass.
                    searchNames = ",${fields[18].lowercase(Locale.ROOT)},",
                )
            }
        }
        return result
    }

    private data class CityEntry(
        val id: Long,
        val names: LocalizedCityNames,
        val latitude: Double,
        val longitude: Double,
        val countryCode: String,
        val admin1Names: LocalizedCityNames,
        val timezone: String,
        val population: Long,
        val searchNames: String,
    )

    private data class SearchMatch(val city: CityEntry, val rank: Int)

    private companion object {
        private val combiningMarks = "\\p{M}+".toRegex()
        private val repeatedWhitespace = "\\s+".toRegex()
        private val toSimplified by lazy {
            Transliterator.getInstance("Traditional-Simplified")
        }
        private val toTraditional by lazy {
            Transliterator.getInstance("Simplified-Traditional")
        }

        fun queryVariants(value: String): List<String> {
            val original = value.trim()
            return listOf(
                original,
                runCatching { toSimplified.transliterate(original) }.getOrDefault(original),
                runCatching { toTraditional.transliterate(original) }.getOrDefault(original),
            ).map(::fold).filter { it.isNotBlank() }.distinct()
        }

        fun fold(value: String): String {
            return Normalizer.normalize(
                value.trim().lowercase(Locale.ROOT),
                Normalizer.Form.NFD,
            ).replace(combiningMarks, "")
                .replace(repeatedWhitespace, " ")
        }
    }
}
