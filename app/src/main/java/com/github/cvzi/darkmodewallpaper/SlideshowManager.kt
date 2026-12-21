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
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import java.io.File
import java.util.Locale
import kotlin.random.Random

/**
 * Local multi-image slideshow manager stored in Device Protected Storage (Direct Boot compatible).
 * Imports images via Android Photo Picker / SAF without requiring broad storage permissions.
 */
class SlideshowManager(context: Context) {
    companion object {
        private const val TAG = "SlideshowManager"
        private const val PREF_NAME = "haoke_slideshow_state"
        private const val MAX_IMAGES_PER_IMPORT = 50
        private const val MAX_IMAGES_PER_SLOT = 100
    }

    private val deviceContext = context.createDeviceProtectedStorageContext()
    private val appContext = context.applicationContext
    private val statePref = deviceContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun slotKey(dayOrNight: DayOrNight, isLockScreen: Boolean): String {
        val screen = if (isLockScreen) "lock" else "home"
        val period = if (dayOrNight == NIGHT) "night" else "day"
        return "${screen}_${period}"
    }

    fun slotDir(dayOrNight: DayOrNight, isLockScreen: Boolean): File {
        return File(File(deviceContext.filesDir, "slideshow"), slotKey(dayOrNight, isLockScreen))
    }

    fun rootDir(): File = File(deviceContext.filesDir, "slideshow")

    fun listFiles(dayOrNight: DayOrNight, isLockScreen: Boolean): List<File> {
        val dir = slotDir(dayOrNight, isLockScreen)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles { f ->
            f.isFile && !f.name.endsWith(".tmp") &&
                (f.extension.equals("webp", true) || f.extension.equals("gif", true) || f.extension.equals("png", true))
        }?.sortedBy { it.name } ?: emptyList()
    }

    fun count(dayOrNight: DayOrNight, isLockScreen: Boolean): Int = listFiles(dayOrNight, isLockScreen).size

    fun isAnimatedFile(file: File): Boolean = file.extension.equals("gif", ignoreCase = true)

    fun getCurrentFile(dayOrNight: DayOrNight, isLockScreen: Boolean): File? {
        val files = listFiles(dayOrNight, isLockScreen)
        if (files.isEmpty()) return null
        val key = slotKey(dayOrNight, isLockScreen)
        val idx = statePref.getInt("idx_$key", 0).coerceIn(0, files.lastIndex)
        return files[idx]
    }

    fun advance(dayOrNight: DayOrNight, isLockScreen: Boolean, randomOrder: Boolean): File? {
        val files = listFiles(dayOrNight, isLockScreen)
        if (files.isEmpty()) return null
        val key = slotKey(dayOrNight, isLockScreen)
        val cur = statePref.getInt("idx_$key", 0).coerceIn(0, files.lastIndex)
        val next = if (files.size == 1) {
            0
        } else if (randomOrder) {
            var candidate = Random.nextInt(files.size)
            if (candidate == cur) {
                candidate = (cur + 1) % files.size
            }
            candidate
        } else {
            (cur + 1) % files.size
        }
        statePref.edit {
            putInt("idx_$key", next)
            putLong("ts_$key", System.currentTimeMillis())
        }
        return files[next]
    }

    fun advanceIfDue(
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        intervalMinutes: Int,
        randomOrder: Boolean
    ): Boolean {
        if (intervalMinutes <= 0) return false
        val files = listFiles(dayOrNight, isLockScreen)
        if (files.size < 2) return false
        val key = slotKey(dayOrNight, isLockScreen)
        val lastMs = statePref.getLong("ts_$key", 0L)
        val now = System.currentTimeMillis()
        if (lastMs == 0L) {
            statePref.edit { putLong("ts_$key", now) }
            return false
        }
        val intervalMs = intervalMinutes.toLong() * 60_000L
        if (now - lastMs >= intervalMs) {
            advance(dayOrNight, isLockScreen, randomOrder)
            return true
        }
        return false
    }

    fun addImagesFromUris(
        uris: List<Uri>,
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        maximumSize: Int
    ): Int {
        val dir = slotDir(dayOrNight, isLockScreen)
        if (!dir.exists() && !dir.mkdirs()) {
            return 0
        }
        val existingCount = listFiles(dayOrNight, isLockScreen).size
        val remainingCapacity = (MAX_IMAGES_PER_SLOT - existingCount).coerceAtLeast(0)
        if (remainingCapacity == 0) return 0

        var imported = 0
        val limit = minOf(uris.size, MAX_IMAGES_PER_IMPORT, remainingCapacity)
        val baseStamp = System.currentTimeMillis()
        for (i in 0 until limit) {
            val uri = uris[i]
            val tmpTarget = File(dir, String.format(Locale.ROOT, "slide_%d_%03d.tmp", baseStamp, i))
            try {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    val res = storeFile(tmpTarget, stream, maximumSize)
                    if (res.success && tmpTarget.exists()) {
                        val ext = if (res.isAnimated) "gif" else "webp"
                        val finalFile = File(dir, String.format(Locale.ROOT, "slide_%d_%03d.%s", baseStamp, i, ext))
                        if (tmpTarget.renameTo(finalFile)) {
                            imported++
                        } else {
                            tmpTarget.delete()
                        }
                    } else {
                        tmpTarget.delete()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed importing slideshow uri $uri", e)
                tmpTarget.delete()
            }
        }
        return imported
    }

    fun addImagesFromTreeUri(
        treeUri: Uri,
        dayOrNight: DayOrNight,
        isLockScreen: Boolean,
        maximumSize: Int
    ): Int {
        val childUris = mutableListOf<Uri>()
        try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext() && childUris.size < MAX_IMAGES_PER_IMPORT) {
                    val childId = cursor.getString(0) ?: continue
                    val mime = cursor.getString(1) ?: ""
                    if (mime.startsWith("image/")) {
                        childUris.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying SAF tree $treeUri", e)
        }
        if (childUris.isEmpty()) return 0
        return addImagesFromUris(childUris, dayOrNight, isLockScreen, maximumSize)
    }

    fun clearSlot(dayOrNight: DayOrNight, isLockScreen: Boolean) {
        val dir = slotDir(dayOrNight, isLockScreen)
        dir.listFiles()?.forEach { it.delete() }
        val key = slotKey(dayOrNight, isLockScreen)
        statePref.edit {
            remove("idx_$key")
            remove("ts_$key")
        }
    }
}
