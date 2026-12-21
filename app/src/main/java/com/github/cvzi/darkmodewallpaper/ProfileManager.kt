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
import android.util.Log
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class WallpaperProfile(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val imageCount: Int
)

data class BackupImportResult(
    val success: Boolean,
    val importedFiles: Int = 0,
    val errorReason: String? = null
)

/**
 * Manages named wallpaper profiles and local SAF ZIP backup/restore (schema v1).
 * Enforces strict filename allowlist, path-traversal checks, entry cap, and uncompressed byte limit.
 */
class ProfileManager(private val context: Context) {
    companion object {
        private const val TAG = "ProfileManager"
        private const val SCHEMA_VERSION = 1
        private const val MAX_ZIP_ENTRIES = 250
        private const val MAX_UNCOMPRESSED_BYTES = 128L * 1024L * 1024L

        private val SLOT_FILE_NAMES = setOf(
            "day.webp", "night.webp", "lock_day.webp", "lock_night.webp",
            "day.gif", "night.gif", "lock_day.gif", "lock_night.gif",
            "dawn.webp", "sunset.webp", "lock_dawn.webp", "lock_sunset.webp",
            "dawn.gif", "sunset.gif", "lock_dawn.gif", "lock_sunset.gif"
        )
        private val ALLOWED_SLIDESHOW_SUBDIRS = setOf("home_day", "home_night", "lock_day", "lock_night")
    }

    private val deviceContext = context.createDeviceProtectedStorageContext()
    private val profilesRoot = File(deviceContext.filesDir, "profiles")

    fun listProfiles(): List<WallpaperProfile> {
        if (!profilesRoot.exists() || !profilesRoot.isDirectory) return emptyList()
        val list = mutableListOf<WallpaperProfile>()
        profilesRoot.listFiles()?.forEach { dir ->
            if (!dir.isDirectory) return@forEach
            val metaFile = File(dir, "profile.json")
            if (!metaFile.exists()) return@forEach
            try {
                val json = JSONObject(metaFile.readText(Charsets.UTF_8))
                val id = json.optString("id", dir.name)
                val name = json.optString("name", dir.name)
                val createdAt = json.optLong("createdAtMs", dir.lastModified())
                val filesDir = File(dir, "files")
                val count = countFilesRecursive(filesDir)
                list.add(WallpaperProfile(id, name, createdAt, count))
            } catch (e: Exception) {
                Log.w(TAG, "Skipping corrupt profile in $dir", e)
            }
        }
        return list.sortedByDescending { it.createdAtMs }
    }

    fun saveCurrentAsProfile(rawName: String): WallpaperProfile? {
        val cleanName = rawName.trim().take(60)
        if (cleanName.isEmpty()) return null
        val id = "p_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val dir = File(profilesRoot, id)
        val filesOut = File(dir, "files")
        if (!filesOut.mkdirs()) return null

        return try {
            val prefsHome = Preferences(context, R.string.pref_file)
            val prefsLock = Preferences(context, R.string.pref_file_lock_screen)
            File(dir, "prefs_home.json").writeText(prefsHome.exportToJson().toString(2), Charsets.UTF_8)
            File(dir, "prefs_lock.json").writeText(prefsLock.exportToJson().toString(2), Charsets.UTF_8)

            var count = copyCurrentWallpaperFilesTo(filesOut)
            val now = System.currentTimeMillis()
            val meta = JSONObject().apply {
                put("schemaVersion", SCHEMA_VERSION)
                put("id", id)
                put("name", cleanName)
                put("createdAtMs", now)
            }
            File(dir, "profile.json").writeText(meta.toString(2), Charsets.UTF_8)
            WallpaperProfile(id, cleanName, now, count)
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving profile $cleanName", e)
            dir.deleteRecursively()
            null
        }
    }

    fun applyProfile(profileId: String): Boolean {
        val safeId = File(profileId).name
        if (safeId != profileId || safeId.contains("..")) return false
        val dir = File(profilesRoot, safeId)
        val homeJsonFile = File(dir, "prefs_home.json")
        val lockJsonFile = File(dir, "prefs_lock.json")
        val filesIn = File(dir, "files")
        if (!dir.isDirectory || !homeJsonFile.exists() || !lockJsonFile.exists()) return false

        return try {
            val homeJson = JSONObject(homeJsonFile.readText(Charsets.UTF_8))
            val lockJson = JSONObject(lockJsonFile.readText(Charsets.UTF_8))
            replaceActiveWallpaperFilesFrom(filesIn)
            Preferences(context, R.string.pref_file).importFromJson(homeJson, clearExisting = true)
            Preferences(context, R.string.pref_file_lock_screen).importFromJson(lockJson, clearExisting = true)
            DarkWallpaperService.invalidate(forceReload = true)
            DarkWallpaperService.notifyColorsChanged()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed applying profile $profileId", e)
            false
        }
    }

    fun deleteProfile(profileId: String): Boolean {
        val safeId = File(profileId).name
        if (safeId != profileId || safeId.contains("..")) return false
        val dir = File(profilesRoot, safeId)
        return dir.exists() && dir.deleteRecursively()
    }

    fun exportBackupZip(outputStream: OutputStream): Boolean {
        return try {
            val prefsHome = Preferences(context, R.string.pref_file)
            val prefsLock = Preferences(context, R.string.pref_file_lock_screen)
            ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
                val manifest = JSONObject().apply {
                    put("schemaVersion", SCHEMA_VERSION)
                    put("app", "DarkModeLiveWallpaper-Haoke")
                    put("exportedAtMs", System.currentTimeMillis())
                }
                writeZipText(zos, "backup_manifest.json", manifest.toString(2))
                writeZipText(zos, "prefs_home.json", prefsHome.exportToJson().toString(2))
                writeZipText(zos, "prefs_lock.json", prefsLock.exportToJson().toString(2))

                for (name in SLOT_FILE_NAMES) {
                    val f = File(deviceContext.filesDir, name)
                    if (f.isFile && f.canRead()) {
                        writeZipFile(zos, "files/$name", f)
                    }
                }
                val slideshowRoot = File(deviceContext.filesDir, "slideshow")
                for (sub in ALLOWED_SLIDESHOW_SUBDIRS) {
                    val subDir = File(slideshowRoot, sub)
                    if (subDir.isDirectory) {
                        subDir.listFiles()?.forEach { f ->
                            if (f.isFile && isAllowedImageFileName(f.name)) {
                                writeZipFile(zos, "files/slideshow/$sub/${f.name}", f)
                            }
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed exporting backup zip", e)
            false
        }
    }

    fun importBackupZip(inputStream: InputStream): BackupImportResult {
        val staging = File(deviceContext.cacheDir, "backup_import_${System.currentTimeMillis()}")
        if (!staging.mkdirs()) {
            return BackupImportResult(false, errorReason = "staging_mkdir_failed")
        }
        return try {
            var entriesCount = 0
            var totalBytes = 0L
            val buf = ByteArray(8 * 1024)
            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entriesCount++
                    if (entriesCount > MAX_ZIP_ENTRIES) {
                        return BackupImportResult(false, errorReason = "too_many_entries")
                    }
                    if (entry.isDirectory) continue
                    val normName = entry.name.replace('\\', '/')
                    if (!isAllowedBackupEntry(normName)) {
                        return BackupImportResult(false, errorReason = "disallowed_entry:$normName")
                    }
                    val outFile = File(staging, normName)
                    val canonicalStaging = staging.canonicalPath + File.separator
                    if (!outFile.canonicalPath.startsWith(canonicalStaging)) {
                        return BackupImportResult(false, errorReason = "path_traversal")
                    }
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val read = zis.read(buf)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                                return BackupImportResult(false, errorReason = "size_limit_exceeded")
                            }
                            fos.write(buf, 0, read)
                        }
                    }
                    zis.closeEntry()
                }
            }

            val manifestFile = File(staging, "backup_manifest.json")
            val homeFile = File(staging, "prefs_home.json")
            val lockFile = File(staging, "prefs_lock.json")
            if (!manifestFile.exists() || !homeFile.exists() || !lockFile.exists()) {
                return BackupImportResult(false, errorReason = "missing_manifest_or_prefs")
            }
            val manifest = JSONObject(manifestFile.readText(Charsets.UTF_8))
            if (manifest.optInt("schemaVersion", -1) != SCHEMA_VERSION) {
                return BackupImportResult(false, errorReason = "unsupported_schema")
            }
            val homeJson = JSONObject(homeFile.readText(Charsets.UTF_8))
            val lockJson = JSONObject(lockFile.readText(Charsets.UTF_8))

            val stagedFiles = File(staging, "files")
            val importedFiles = replaceActiveWallpaperFilesFrom(stagedFiles)
            Preferences(context, R.string.pref_file).importFromJson(homeJson, clearExisting = true)
            Preferences(context, R.string.pref_file_lock_screen).importFromJson(lockJson, clearExisting = true)
            DarkWallpaperService.invalidate(forceReload = true)
            DarkWallpaperService.notifyColorsChanged()
            BackupImportResult(true, importedFiles = importedFiles)
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing backup zip", e)
            BackupImportResult(false, errorReason = e.javaClass.simpleName)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun isAllowedBackupEntry(path: String): Boolean {
        if (path.isEmpty() || path.startsWith("/") || path.contains("..")) return false
        if (path == "backup_manifest.json" || path == "prefs_home.json" || path == "prefs_lock.json") {
            return true
        }
        if (path.startsWith("files/")) {
            val rel = path.removePrefix("files/")
            if (rel in SLOT_FILE_NAMES) return true
            if (rel.startsWith("slideshow/")) {
                val parts = rel.removePrefix("slideshow/").split("/")
                if (parts.size == 2 && parts[0] in ALLOWED_SLIDESHOW_SUBDIRS && isAllowedImageFileName(parts[1])) {
                    return true
                }
            }
        }
        return false
    }

    private fun isAllowedImageFileName(name: String): Boolean {
        if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")) return false
        val low = name.lowercase(Locale.ROOT)
        return low.endsWith(".webp") || low.endsWith(".gif") || low.endsWith(".png")
    }

    private fun copyCurrentWallpaperFilesTo(destDir: File): Int {
        var count = 0
        for (name in SLOT_FILE_NAMES) {
            val src = File(deviceContext.filesDir, name)
            if (src.isFile && src.canRead()) {
                src.copyTo(File(destDir, name), overwrite = true)
                count++
            }
        }
        val slideshowSrc = File(deviceContext.filesDir, "slideshow")
        for (sub in ALLOWED_SLIDESHOW_SUBDIRS) {
            val subSrc = File(slideshowSrc, sub)
            if (subSrc.isDirectory) {
                val subDst = File(File(destDir, "slideshow"), sub)
                subDst.mkdirs()
                subSrc.listFiles()?.forEach { f ->
                    if (f.isFile && isAllowedImageFileName(f.name)) {
                        f.copyTo(File(subDst, f.name), overwrite = true)
                        count++
                    }
                }
            }
        }
        return count
    }

    private fun replaceActiveWallpaperFilesFrom(srcDir: File): Int {
        // Clear current slot files
        for (name in SLOT_FILE_NAMES) {
            File(deviceContext.filesDir, name).delete()
        }
        val slideshowRoot = File(deviceContext.filesDir, "slideshow")
        for (sub in ALLOWED_SLIDESHOW_SUBDIRS) {
            File(slideshowRoot, sub).deleteRecursively()
        }

        var restored = 0
        if (!srcDir.isDirectory) return 0
        for (name in SLOT_FILE_NAMES) {
            val f = File(srcDir, name)
            if (f.isFile && f.canRead()) {
                f.copyTo(File(deviceContext.filesDir, name), overwrite = true)
                restored++
            }
        }
        val slideshowSrc = File(srcDir, "slideshow")
        for (sub in ALLOWED_SLIDESHOW_SUBDIRS) {
            val subSrc = File(slideshowSrc, sub)
            if (subSrc.isDirectory) {
                val subDst = File(slideshowRoot, sub)
                subDst.mkdirs()
                subSrc.listFiles()?.forEach { f ->
                    if (f.isFile && isAllowedImageFileName(f.name)) {
                        f.copyTo(File(subDst, f.name), overwrite = true)
                        restored++
                    }
                }
            }
        }
        return restored
    }

    private fun writeZipText(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun writeZipFile(zos: ZipOutputStream, name: String, file: File) {
        zos.putNextEntry(ZipEntry(name))
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                zos.write(buf, 0, read)
            }
        }
        zos.closeEntry()
    }

    private fun countFilesRecursive(dir: File): Int {
        if (!dir.exists()) return 0
        var c = 0
        dir.walkTopDown().forEach { if (it.isFile) c++ }
        return c
    }
}
