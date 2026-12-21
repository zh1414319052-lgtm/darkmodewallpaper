/*  DarkModeLiveWallpaper github.com/cvzi/darkmodewallpaper
    Haoke Community Optimization additions Copyright © 2026 Haoke Tools

    This file is part of DarkModeLiveWallpaper.

    DarkModeLiveWallpaper is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    DarkModeLiveWallpaper is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with DarkModeLiveWallpaper.  If not, see <https://www.gnu.org/licenses/>.
*/
package com.github.cvzi.darkmodewallpaper

import android.content.Context
import android.content.res.Configuration
import android.os.PowerManager
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

data class SolarCity(
    val id: String,
    val nameRes: Int,
    val latitude: Double,
    val longitude: Double
)

data class SolarTimes(
    val sunrise: LocalTime,
    val sunset: LocalTime
)

/**
 * Pure offline astronomical sunrise/sunset calculator (NOAA approximation, zenith = 90.833 deg).
 * Requires zero network access and zero location permissions.
 */
object SolarCalculator {
    val PRESET_CITIES: List<SolarCity> = listOf(
        SolarCity("beijing", R.string.city_beijing, 39.9042, 116.4074),
        SolarCity("shanghai", R.string.city_shanghai, 31.2304, 121.4737),
        SolarCity("guangzhou", R.string.city_guangzhou, 23.1291, 113.2644),
        SolarCity("shenzhen", R.string.city_shenzhen, 22.5431, 114.0579),
        SolarCity("chengdu", R.string.city_chengdu, 30.5728, 104.0668),
        SolarCity("hangzhou", R.string.city_hangzhou, 30.2741, 120.1551),
        SolarCity("wuhan", R.string.city_wuhan, 30.5928, 114.3055),
        SolarCity("xian", R.string.city_xian, 34.3416, 108.9398),
        SolarCity("hongkong", R.string.city_hongkong, 22.3193, 114.1694),
        SolarCity("taipei", R.string.city_taipei, 25.0330, 121.5654),
        SolarCity("tokyo", R.string.city_tokyo, 35.6762, 139.6503),
        SolarCity("singapore", R.string.city_singapore, 1.3521, 103.8198),
        SolarCity("london", R.string.city_london, 51.5074, -0.1278),
        SolarCity("berlin", R.string.city_berlin, 52.5200, 13.4050),
        SolarCity("newyork", R.string.city_newyork, 40.7128, -74.0060),
        SolarCity("sanfrancisco", R.string.city_sanfrancisco, 37.7749, -122.4194),
        SolarCity("sydney", R.string.city_sydney, -33.8688, 151.2093),
        SolarCity("custom", R.string.city_custom, 39.9042, 116.4074)
    )

    fun calculate(
        latitude: Double,
        longitude: Double,
        date: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SolarTimes {
        val offsetHours = ZonedDateTime.of(date, LocalTime.NOON, zoneId).offset.totalSeconds / 3600.0
        val sunriseMinutes = calcEventMinutes(date.dayOfYear, latitude, longitude, offsetHours, isSunrise = true)
        val sunsetMinutes = calcEventMinutes(date.dayOfYear, latitude, longitude, offsetHours, isSunrise = false)
        val sunrise = sunriseMinutes?.let { minutesToLocalTime(it) } ?: LocalTime.of(6, 30)
        val sunset = sunsetMinutes?.let { minutesToLocalTime(it) } ?: LocalTime.of(18, 30)
        return SolarTimes(sunrise, sunset)
    }

    private fun calcEventMinutes(
        dayOfYear: Int,
        latDeg: Double,
        lonDeg: Double,
        tzOffsetHours: Double,
        isSunrise: Boolean
    ): Double? {
        val zenithDeg = 90.833
        val lngHour = lonDeg / 15.0
        val t = if (isSunrise) {
            dayOfYear + ((6.0 - lngHour) / 24.0)
        } else {
            dayOfYear + ((18.0 - lngHour) / 24.0)
        }

        val m = (0.9856 * t) - 3.289
        var l = m + (1.916 * sin(Math.toRadians(m))) + (0.020 * sin(Math.toRadians(2.0 * m))) + 282.634
        l = normalizeDegrees(l)

        var ra = Math.toDegrees(kotlin.math.atan(0.91764 * tan(Math.toRadians(l))))
        ra = normalizeDegrees(ra)
        val lQuadrant = floor(l / 90.0) * 90.0
        val raQuadrant = floor(ra / 90.0) * 90.0
        ra = (ra + (lQuadrant - raQuadrant)) / 15.0

        val sinDec = 0.39782 * sin(Math.toRadians(l))
        val cosDec = cos(asin(sinDec))

        val cosH = (cos(Math.toRadians(zenithDeg)) - (sinDec * sin(Math.toRadians(latDeg)))) /
            (cosDec * cos(Math.toRadians(latDeg)))
        if (cosH > 1.0 || cosH < -1.0) {
            return null // polar day or polar night
        }

        val hDeg = if (isSunrise) {
            360.0 - Math.toDegrees(acos(cosH))
        } else {
            Math.toDegrees(acos(cosH))
        }
        val hHours = hDeg / 15.0
        val localMeanTime = hHours + ra - (0.06571 * t) - 6.622
        var utcHours = (localMeanTime - lngHour) % 24.0
        if (utcHours < 0.0) utcHours += 24.0
        var localHours = (utcHours + tzOffsetHours) % 24.0
        if (localHours < 0.0) localHours += 24.0
        return localHours * 60.0
    }

    private fun normalizeDegrees(deg: Double): Double {
        var r = deg % 360.0
        if (r < 0.0) r += 360.0
        return r
    }

    private fun minutesToLocalTime(totalMinutes: Double): LocalTime {
        val clamped = totalMinutes.toInt().coerceIn(0, 23 * 60 + 59)
        return LocalTime.of(clamped / 60, clamped % 60)
    }

    fun resolveFourSlotTimes(preferences: Preferences): List<LocalTime> {
        return if (preferences.fourSlotUseSolar) {
            val solar = calculate(preferences.solarLatitude, preferences.solarLongitude)
            val dawnStart = solar.sunrise.minusMinutes(45)
            val dayStart = solar.sunrise.plusMinutes(60)
            val sunsetStart = solar.sunset.minusMinutes(60)
            val nightStart = solar.sunset.plusMinutes(45)
            listOf(dawnStart, dayStart, sunsetStart, nightStart)
        } else {
            listOf(
                parseTimeOrDefault(preferences.fourSlotDawnStart, LocalTime.of(5, 30)),
                parseTimeOrDefault(preferences.fourSlotDayStart, LocalTime.of(8, 0)),
                parseTimeOrDefault(preferences.fourSlotSunsetStart, LocalTime.of(17, 30)),
                parseTimeOrDefault(preferences.fourSlotNightStart, LocalTime.of(20, 0))
            )
        }
    }

    private fun parseTimeOrDefault(value: String, fallback: LocalTime): LocalTime {
        return try {
            LocalTime.parse(value.trim())
        } catch (_: Exception) {
            fallback
        }
    }

    /**
     * Unified decision engine shared by DarkWallpaperService, MainActivity, and WallpaperModeTileService.
     */
    fun resolveActiveTimeSlot(
        context: Context,
        preferences: Preferences,
        now: LocalTime = LocalTime.now()
    ): TimeSlot {
        when (preferences.manualOverrideMode) {
            ManualOverrideMode.FORCE_DAY -> return TimeSlot.DAY
            ManualOverrideMode.FORCE_NIGHT -> return TimeSlot.NIGHT
            ManualOverrideMode.AUTO -> Unit
        }

        if (preferences.powerSaveNightMode) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isPowerSaveMode == true) {
                return TimeSlot.NIGHT
            }
        }

        return when (preferences.nightModeTrigger) {
            NightModeTrigger.TIMERANGE -> {
                if (timeIsInTimeRange(preferences.nightModeTimeRange, now)) TimeSlot.NIGHT else TimeSlot.DAY
            }
            NightModeTrigger.SOLAR -> {
                val solar = calculate(preferences.solarLatitude, preferences.solarLongitude)
                val isDay = !now.isBefore(solar.sunrise) && now.isBefore(solar.sunset)
                if (isDay) TimeSlot.DAY else TimeSlot.NIGHT
            }
            NightModeTrigger.FOUR_SLOT -> {
                val (dawnStart, dayStart, sunsetStart, nightStart) = resolveFourSlotTimes(preferences)
                when {
                    isBetween(now, dawnStart, dayStart) -> TimeSlot.DAWN
                    isBetween(now, dayStart, sunsetStart) -> TimeSlot.DAY
                    isBetween(now, sunsetStart, nightStart) -> TimeSlot.SUNSET
                    else -> TimeSlot.NIGHT
                }
            }
            NightModeTrigger.SYSTEM -> {
                val isNight = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                    Configuration.UI_MODE_NIGHT_YES
                if (isNight) TimeSlot.NIGHT else TimeSlot.DAY
            }
        }
    }

    private fun isBetween(now: LocalTime, start: LocalTime, end: LocalTime): Boolean {
        return when {
            start == end -> false
            start.isBefore(end) -> !now.isBefore(start) && now.isBefore(end)
            else -> !now.isBefore(start) || now.isBefore(end)
        }
    }
}
