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
 * Quick Settings Tile to advance immediately to the next slideshow wallpaper.
 */
class NextWallpaperTileService : TileService() {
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
        DarkWallpaperService.nextSlideshowWallpaper(this)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val prefs = Preferences(this, R.string.pref_file)
        val manager = SlideshowManager(this)
        val total = manager.count(DAY, false) + manager.count(NIGHT, false)
        tile.label = localizedString(R.string.qs_tile_next_label)
        tile.subtitle = if (prefs.slideshowEnabled && total > 0) {
            localizedString(R.string.qs_tile_next_ready)
        } else {
            localizedString(R.string.qs_tile_next_empty)
        }
        tile.state = if (prefs.slideshowEnabled && total > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
