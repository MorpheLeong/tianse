package com.tianse.skycolor.data

import android.content.res.Resources
import android.icu.text.Transliterator
import kotlinx.serialization.Serializable
import java.util.Locale

enum class CityDisplayLanguage {
    SIMPLIFIED_CHINESE,
    TRADITIONAL_CHINESE,
    ENGLISH,
    JAPANESE,
    KOREAN,
}

object CityDisplayLocale {
    fun systemLocale(): Locale = Resources.getSystem().configuration.locales[0] ?: Locale.ENGLISH

    fun language(locale: Locale = systemLocale()): CityDisplayLanguage = when (locale.language) {
        "zh" -> when {
            locale.script.equals("Hans", ignoreCase = true) -> CityDisplayLanguage.SIMPLIFIED_CHINESE
            locale.script.equals("Hant", ignoreCase = true) -> CityDisplayLanguage.TRADITIONAL_CHINESE
            locale.country.uppercase(Locale.ROOT) in setOf("TW", "HK", "MO") ->
                CityDisplayLanguage.TRADITIONAL_CHINESE
            else -> CityDisplayLanguage.SIMPLIFIED_CHINESE
        }
        "en" -> CityDisplayLanguage.ENGLISH
        "ja" -> CityDisplayLanguage.JAPANESE
        "ko" -> CityDisplayLanguage.KOREAN
        else -> CityDisplayLanguage.ENGLISH
    }

    fun supportedLocale(locale: Locale = systemLocale()): Locale = when (language(locale)) {
        CityDisplayLanguage.SIMPLIFIED_CHINESE -> Locale.SIMPLIFIED_CHINESE
        CityDisplayLanguage.TRADITIONAL_CHINESE -> Locale.TRADITIONAL_CHINESE
        CityDisplayLanguage.ENGLISH -> Locale.ENGLISH
        CityDisplayLanguage.JAPANESE -> Locale.JAPANESE
        CityDisplayLanguage.KOREAN -> Locale.KOREAN
    }
}

@Serializable
data class LocalizedCityNames(
    val english: String = "",
    val chinese: String = "",
    val simplifiedChinese: String = "",
    val traditionalChinese: String = "",
    val japanese: String = "",
    val korean: String = "",
) {
    fun displayName(locale: Locale = CityDisplayLocale.systemLocale(), fallback: String = english): String {
        val value = when (CityDisplayLocale.language(locale)) {
            CityDisplayLanguage.SIMPLIFIED_CHINESE -> {
                simplifiedChinese.ifBlank {
                    toSimplified.transliterate(chinese.ifBlank { traditionalChinese })
                }
            }
            CityDisplayLanguage.TRADITIONAL_CHINESE -> {
                traditionalChinese.ifBlank {
                    toTraditional.transliterate(chinese.ifBlank { simplifiedChinese })
                }
            }
            CityDisplayLanguage.ENGLISH -> english
            CityDisplayLanguage.JAPANESE -> japanese
            CityDisplayLanguage.KOREAN -> korean
        }
        return value.ifBlank { english }.ifBlank { fallback }
    }

    private companion object {
        val toSimplified by lazy { Transliterator.getInstance("Traditional-Simplified") }
        val toTraditional by lazy { Transliterator.getInstance("Simplified-Traditional") }
    }
}

fun localizedCountryName(countryCode: String, locale: Locale = CityDisplayLocale.systemLocale()): String {
    if (countryCode.isBlank()) return ""
    val displayLocale = CityDisplayLocale.supportedLocale(locale)
    return Locale("", countryCode).getDisplayCountry(displayLocale).ifBlank { countryCode }
}

fun shanghaiNames() = LocalizedCityNames(
    english = "Shanghai",
    simplifiedChinese = "上海",
    traditionalChinese = "上海",
    japanese = "上海",
    korean = "상하이",
)

fun localizedShanghaiName(locale: Locale = CityDisplayLocale.systemLocale()): String =
    shanghaiNames().displayName(locale)

fun localizedCurrentLocationLabel(locale: Locale = CityDisplayLocale.systemLocale()): String =
    when (CityDisplayLocale.language(locale)) {
        CityDisplayLanguage.SIMPLIFIED_CHINESE -> "当前位置"
        CityDisplayLanguage.TRADITIONAL_CHINESE -> "目前位置"
        CityDisplayLanguage.ENGLISH -> "Current location"
        CityDisplayLanguage.JAPANESE -> "現在地"
        CityDisplayLanguage.KOREAN -> "현재 위치"
    }
