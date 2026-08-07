package com.tianse.skycolor.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class CitySearchRepositoryTest {
    private val repository = CitySearchRepository(
        InstrumentationRegistry.getInstrumentation().targetContext,
    )

    @Test
    fun fiveSupportedLanguagesResolveToTheSameCity() = runBlocking {
        val queries = listOf("纽约", "紐約", "New York", "ニューヨーク", "뉴욕")
        queries.forEach { query ->
            assertEquals("query=$query", 5128581L, repository.search(query).first().id)
        }
    }

    @Test
    fun cityNamesFollowSystemLanguageRules() = runBlocking {
        val names = repository.search("New York").first().names
        assertEquals("New York", names.displayName(Locale.ENGLISH))
        assertTrue(names.displayName(Locale.SIMPLIFIED_CHINESE).contains("纽约"))
        assertTrue(names.displayName(Locale.TRADITIONAL_CHINESE).contains("紐約"))
        assertTrue(names.displayName(Locale.JAPANESE).contains("ニューヨーク"))
        assertTrue(names.displayName(Locale.KOREAN).contains("뉴욕"))
        assertEquals("New York", names.displayName(Locale.FRENCH))
    }

    @Test
    fun chineseScriptTakesPriorityOverRegion() {
        assertEquals(
            CityDisplayLanguage.SIMPLIFIED_CHINESE,
            CityDisplayLocale.language(Locale.forLanguageTag("zh-Hans-HK")),
        )
        assertEquals(
            CityDisplayLanguage.TRADITIONAL_CHINESE,
            CityDisplayLocale.language(Locale.forLanguageTag("zh-Hant-CN")),
        )
        // Region remains a fallback for legacy locale tags that omit the script.
        assertEquals(
            CityDisplayLanguage.TRADITIONAL_CHINESE,
            CityDisplayLocale.language(Locale.forLanguageTag("zh-HK")),
        )
    }

    @Test
    fun currentLocationFallbacksFollowSupportedSystemLanguage() {
        assertEquals("上海", localizedShanghaiName(Locale.SIMPLIFIED_CHINESE))
        assertEquals("Shanghai", localizedShanghaiName(Locale.ENGLISH))
        assertEquals("상하이", localizedShanghaiName(Locale.KOREAN))
        assertEquals("Shanghai", localizedShanghaiName(Locale.FRENCH))
        assertEquals("Current location", localizedCurrentLocationLabel(Locale.ENGLISH))
        assertEquals("現在地", localizedCurrentLocationLabel(Locale.JAPANESE))
    }
}
