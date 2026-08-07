package com.tianse.skycolor.widget

import android.content.Context
import android.content.SharedPreferences
import com.tianse.skycolor.data.CityStore
import com.tianse.skycolor.data.LocalizedCityNames
import com.tianse.skycolor.data.SavedCity

/** 每一个桌面 Widget 实例独立保存一份完整城市快照。 */
class WidgetCityStore(context: Context) {
    private val prefs = context.getSharedPreferences("widget_cities", Context.MODE_PRIVATE)

    fun cityId(appWidgetId: Int): String =
        prefs.getString(key(appWidgetId), CityStore.CURRENT_ID) ?: CityStore.CURRENT_ID

    fun city(appWidgetId: Int, savedCities: List<SavedCity>): SavedCity {
        val prefix = key(appWidgetId)
        val id = cityId(appWidgetId)
        val snapshotName = prefs.getString("${prefix}_name", null)
        if (snapshotName != null) {
            // Older snapshots only contain one frozen display name. Prefer the newly migrated
            // SavedCity so a system-language change can immediately select another translation.
            if (!prefs.contains("${prefix}_city_names_en")) {
                savedCities.firstOrNull { it.id == id }?.let { return it }
            }
            return SavedCity(
                id = id,
                name = snapshotName,
                latitude = prefs.getString("${prefix}_latitude", null)?.toDoubleOrNull() ?: 31.2304,
                longitude = prefs.getString("${prefix}_longitude", null)?.toDoubleOrNull() ?: 121.4737,
                zoneId = prefs.getString("${prefix}_zone", "Asia/Shanghai") ?: "Asia/Shanghai",
                country = prefs.getString("${prefix}_country", "").orEmpty(),
                isCurrent = prefs.getBoolean("${prefix}_current", id == CityStore.CURRENT_ID),
                names = readNames("${prefix}_city_names", snapshotName),
                admin1Names = readNames("${prefix}_admin_names", ""),
                countryCode = prefs.getString("${prefix}_country_code", "").orEmpty(),
            )
        }
        // Migrate widgets created by older builds that only stored an ID.
        return savedCities.firstOrNull { it.id == id } ?: savedCities.first { it.isCurrent }
    }

    fun setCity(appWidgetId: Int, city: SavedCity): Boolean {
        val prefix = key(appWidgetId)
        // Configuration immediately triggers Glance. One synchronous transaction guarantees
        // that the renderer sees either the entire old snapshot or the entire new snapshot.
        return prefs.edit()
            .putString(prefix, city.id)
            .putString("${prefix}_name", city.name)
            .putString("${prefix}_latitude", city.latitude.toString())
            .putString("${prefix}_longitude", city.longitude.toString())
            .putString("${prefix}_zone", city.zoneId)
            .putString("${prefix}_country", city.country)
            .putString("${prefix}_country_code", city.countryCode)
            .putBoolean("${prefix}_current", city.isCurrent)
            .putNames("${prefix}_city_names", city.names)
            .putNames("${prefix}_admin_names", city.admin1Names)
            .commit()
    }

    fun remove(appWidgetId: Int) {
        val prefix = key(appWidgetId)
        prefs.edit()
            .remove(prefix)
            .remove("${prefix}_name")
            .remove("${prefix}_latitude")
            .remove("${prefix}_longitude")
            .remove("${prefix}_zone")
            .remove("${prefix}_country")
            .remove("${prefix}_country_code")
            .remove("${prefix}_current")
            .removeNames("${prefix}_city_names")
            .removeNames("${prefix}_admin_names")
            .apply()
    }

    private fun readNames(prefix: String, fallbackEnglish: String) = LocalizedCityNames(
        english = prefs.getString("${prefix}_en", fallbackEnglish).orEmpty(),
        chinese = prefs.getString("${prefix}_zh", "").orEmpty(),
        simplifiedChinese = prefs.getString("${prefix}_zh_hans", "").orEmpty(),
        traditionalChinese = prefs.getString("${prefix}_zh_hant", "").orEmpty(),
        japanese = prefs.getString("${prefix}_ja", "").orEmpty(),
        korean = prefs.getString("${prefix}_ko", "").orEmpty(),
    )

    private fun SharedPreferences.Editor.putNames(prefix: String, names: LocalizedCityNames) =
        putString("${prefix}_en", names.english)
            .putString("${prefix}_zh", names.chinese)
            .putString("${prefix}_zh_hans", names.simplifiedChinese)
            .putString("${prefix}_zh_hant", names.traditionalChinese)
            .putString("${prefix}_ja", names.japanese)
            .putString("${prefix}_ko", names.korean)

    private fun SharedPreferences.Editor.removeNames(prefix: String) =
        remove("${prefix}_en")
            .remove("${prefix}_zh")
            .remove("${prefix}_zh_hans")
            .remove("${prefix}_zh_hant")
            .remove("${prefix}_ja")
            .remove("${prefix}_ko")

    private fun key(appWidgetId: Int) = "widget_$appWidgetId"
}
