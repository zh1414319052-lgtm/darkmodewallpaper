/*  DarkModeLiveWallpaper github.com/cvzi/darkmodewallpaper
    Copyright © 2021 cuzi@openmail.cc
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
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale

/**
 * Resolves the app display language strictly from the FIRST item in the system preferred
 * language list:
 * - primary language subtag == "zh" (including zh-CN, zh-SG, zh-Hans, zh-Hant, zh-TW, zh-HK, zh-MO) -> Simplified Chinese
 * - "en" or any non-"zh" language, or empty/unavailable -> English
 *
 * Secondary fallback entries in the system locale list are never consulted.
 * Configuration overrides leave uiMode/orientation/fontScale/densityDpi untouched (0) so Android
 * DayNight dark/light theme, orientation, and display scaling inherit dynamically from the system.
 */
object AppLanguageHelper {

    fun getSystemPrimaryLocale(): Locale? {
        val sysConfig = Resources.getSystem()?.configuration ?: return null
        val list = sysConfig.locales
        return if (!list.isEmpty) list[0] else null
    }

    fun resolveTargetLocale(preferredLocales: List<Locale>?): Locale {
        if (preferredLocales.isNullOrEmpty()) {
            return Locale.ENGLISH
        }
        return resolveTargetLocale(preferredLocales[0])
    }

    fun resolveTargetLocale(primaryLocale: Locale?): Locale {
        if (primaryLocale == null) {
            return Locale.ENGLISH
        }
        val lang = primaryLocale.language
        val candidate = if (!lang.isNullOrBlank()) lang else primaryLocale.toLanguageTag()
        if (candidate.isNullOrBlank()) {
            return Locale.ENGLISH
        }
        val normalized = candidate.trim().lowercase(Locale.ROOT).replace('_', '-')
        val sep = normalized.indexOf('-')
        val subtag = if (sep > 0) normalized.substring(0, sep) else normalized
        return if (subtag == "zh") Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
    }

    fun resolveSystemTargetLocale(): Locale {
        val primary = getSystemPrimaryLocale()
        return resolveTargetLocale(primary)
    }

    fun isChinesePrimary(): Boolean {
        return resolveSystemTargetLocale().language == "zh"
    }

    fun wrap(base: Context): Context {
        val target = resolveSystemTargetLocale()
        val override = Configuration().apply {
            setLocales(LocaleList(target))
            setLayoutDirection(target)
        }
        return base.createConfigurationContext(override)
    }

    fun applyToDefaultLocale() {
        val target = resolveSystemTargetLocale()
        if (target != Locale.getDefault()) {
            Locale.setDefault(target)
        }
    }

    /**
     * Lightweight per-service cache for localized Resources, keeping a WallpaperService's own
     * Context/Resources untouched so live uiMode/orientation remain exact while service strings
     * still follow the system primary language.
     */
    class LocalizedResourcesCache {
        private var lastKey: String? = null
        private var cachedResources: Resources? = null

        @Synchronized
        fun get(baseContext: Context, fallbackResources: Resources): Resources {
            val target = resolveSystemTargetLocale()
            val baseCfg = fallbackResources.configuration
            val key = buildString {
                append(target.toLanguageTag())
                append('|')
                append(baseCfg.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                append('|')
                append(baseCfg.densityDpi)
                append('|')
                append(baseCfg.fontScale)
            }
            val current = cachedResources
            if (current != null && key == lastKey) {
                return current
            }
            val override = Configuration(baseCfg).apply {
                setLocales(LocaleList(target))
                setLayoutDirection(target)
            }
            val localized = baseContext.createConfigurationContext(override)
            val res = localized.resources
            cachedResources = res
            lastKey = key
            return res
        }
    }
}
