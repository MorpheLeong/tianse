package com.tianse.skycolor.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 天色 · 定位封装
 *
 * 优先用系统最后一次已知位置（快），失败则请求一次新位置。
 * 反查城市名用 Android Geocoder。
 *
 * 设计稿基准默认上海（31.23°N, 121.47°E），无权限时回退。
 */
class LocationProvider(private val context: Context) {

    private val fused by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(cached: GeoLocation = shanghaiDefault()): GeoLocation {
        if (!hasPermission()) return cached

        return try {
            // lastLocation 通常立即返回，避免每次打开应用都等待一次主动定位。
            // 只有系统没有缓存时才请求新的低功耗位置。
            val loc = withTimeoutOrNull(3_000L) {
                fused.lastLocation.await() ?: fused.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    null,
                ).await()
            } ?: return cached

            val resolvedName = reverseGeocodeCity(loc.latitude, loc.longitude)
                ?: cached.name.takeUnless { it == localizedCurrentLocationLabel() }
                ?: localizedCurrentLocationLabel()
            GeoLocation(loc.latitude, loc.longitude, resolvedName)
        } catch (_: Exception) {
            cached
        }
    }

    private fun shanghaiDefault() = GeoLocation(
        latitude = 31.2304,
        longitude = 121.4737,
        name = localizedShanghaiName(),
    )

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocodeCity(latitude: Double, longitude: Double): String? =
        withTimeoutOrNull(2_500L) {
            withContext(Dispatchers.IO) {
                if (!Geocoder.isPresent()) return@withContext null
                val address = runCatching {
                    Geocoder(context, CityDisplayLocale.supportedLocale())
                        .getFromLocation(latitude, longitude, 1)
                        ?.firstOrNull()
                }.getOrNull() ?: return@withContext null
                sequenceOf(
                    address.locality,
                    address.subAdminArea,
                    address.adminArea,
                    address.countryName,
                ).firstOrNull { !it.isNullOrBlank() }
            }
        }
}
