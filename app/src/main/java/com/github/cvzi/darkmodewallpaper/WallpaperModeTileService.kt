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

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings Tile to cycle wallpaper manual override:
 * Auto -> Force Daytime -> Force Nighttime -> Auto
 */
class WallpaperModeTileService : TileService() {
    private val localizedResources = AppLanguageHelper.LocalizedResourcesCache()

    private fun localizedString(resId: Int): String {
        return localizedResources.get(this, resources).getString(resId)
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = Preferences(this, R.string.pref_file)
        prefs.manualOverrideMode = prefs.manualOverrideMode.next()
        DarkWallpaperService.updateNightMode()
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val prefs = Preferences(this, R.string.pref_file)
        val mode = prefs.manualOverrideMode
        tile.label = localizedString(R.string.qs_tile_label)
        tile.subtitle = when (mode) {
            ManualOverrideMode.AUTO -> localizedString(R.string.override_auto)
            ManualOverrideMode.FORCE_DAY -> localizedString(R.string.override_force_day)
            ManualOverrideMode.FORCE_NIGHT -> localizedString(R.string.override_force_night)
        }
        tile.state = when (mode) {
            ManualOverrideMode.AUTO -> Tile.STATE_INACTIVE
            ManualOverrideMode.FORCE_DAY, ManualOverrideMode.FORCE_NIGHT -> Tile.STATE_ACTIVE
        }
        tile.updateTile()
    }
}
