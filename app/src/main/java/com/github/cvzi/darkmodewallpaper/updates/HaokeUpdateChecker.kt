/*  DarkModeLiveWallpaper — Haoke Community Optimization
    Copyright © 2026 Haoke Tools
    Licensed under GNU GPL-3.0-or-later.
*/
package com.github.cvzi.darkmodewallpaper.updates

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.edit
import com.github.cvzi.darkmodewallpaper.AppLanguageHelper
import com.github.cvzi.darkmodewallpaper.BuildConfig
import com.github.cvzi.darkmodewallpaper.R
import com.github.cvzi.darkmodewallpaper.openExternalUrl
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection

/**
 * Signed version-update check client conforming to the Haoke Android v1 wire contract.
 * - HTTPS only, no redirects, 65536B envelope / 32768B payload / 12s timeout.
 * - Verifies pinned Ed25519 signature over exact decoded payload bytes before parsing payload.
 * - Validates schema, package, channel, signing certificate, minSdk, ABI, expiry, and monotonic revision.
 * - Enforces single-flight, 1-minute debounce, bounded 2-retry foreground budget, presentation-boundary
 *   acknowledgement, 24h Later snooze, and per-version Ignore.
 */
object HaokeUpdateChecker {
    private const val TAG = "HaokeUpdateChecker"

    const val SOFTWARE_ID = "01bf38cc0f869ab3"
    const val FEED_BASE_URL = "https://www.haoke.org/api/client-updates/v1"
    const val PINNED_KEY_ID = "haoke-updates-000ef7a45a5a58d5"
    const val PINNED_PUBLIC_KEY_B64 = "+8cSV1C+t+6GipgPi3a2zjZ4T3W/Z+tZDKzzO4tQXOY="

    private const val MAX_ENVELOPE_BYTES = 65_536
    private const val MAX_PAYLOAD_BYTES = 32_768
    private const val TIMEOUT_MS = 12_000
    private const val MAX_LIFETIME_HOURS = 48L
    private const val MAX_CLOCK_SKEW_MINUTES = 5L
    private const val DEBOUNCE_MS = 60_000L
    private const val SNOOZE_MS = 24L * 60L * 60L * 1000L
    private val RETRY_DELAYS_MS = longArrayOf(60_000L, 300_000L)

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "HaokeUpdateChecker").apply { isDaemon = true }
    }
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val inFlight = AtomicBoolean(false)
    private val generation = AtomicInteger(0)

    @Volatile
    private var lastAttemptMs: Long = 0L
    private var retryCount: Int = 0
    private var pendingRetryRunnable: Runnable? = null

    data class UpdateRelease(
        val releaseId: String,
        val softwareId: String,
        val versionCode: Long,
        val versionName: String,
        val notesZh: String,
        val notesEn: String,
        val versionPageUrl: String,
        val artifactSha256: String,
        val artifactSize: Long
    )

    sealed class CheckOutcome {
        data class UpdateAvailable(val release: UpdateRelease) : CheckOutcome()
        data object UpToDate : CheckOutcome()
        data class Failed(val reason: String) : CheckOutcome()
    }

    data class InstalledIdentity(
        val applicationId: String,
        val channel: String,
        val versionCode: Long,
        val signingCertSha256: String,
        val sdkInt: Int,
        val supportedAbis: List<String>
    )

    data class StoredCheckpoints(
        val lastRevision: Long = -1L,
        val lastRevisionDigest: String = "",
        val ignoredVersionCode: Long = -1L,
        val snoozedVersionCode: Long = -1L,
        val snoozeUntilMs: Long = 0L
    )

    fun expectedChannel(): String = if (BuildConfig.DEBUG) "qa" else "stable"

    fun feedUrl(applicationId: String, channel: String): String =
        "$FEED_BASE_URL/$applicationId/$channel"

    fun resolveInstalledIdentity(context: Context): InstalledIdentity {
        val pm = context.packageManager
        val pkgName = context.packageName
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        }
        val certSha = extractCertSha256(pkgInfo)
        return InstalledIdentity(
            applicationId = pkgName,
            channel = expectedChannel(),
            versionCode = pkgInfo.longVersionCode,
            signingCertSha256 = certSha,
            sdkInt = Build.VERSION.SDK_INT,
            supportedAbis = Build.SUPPORTED_ABIS.toList()
        )
    }

    private fun extractCertSha256(pkgInfo: android.content.pm.PackageInfo): String {
        val signingInfo = pkgInfo.signingInfo ?: return ""
        val signers = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        val first = signers?.firstOrNull()?.toByteArray() ?: return ""
        return sha256Hex(first)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    private fun prefsFor(context: Context, identity: InstalledIdentity) =
        context.applicationContext.getSharedPreferences(
            "haoke_upd_${sha256Hex("${identity.applicationId}|${identity.channel}|${identity.signingCertSha256}".toByteArray()).take(16)}",
            Context.MODE_PRIVATE
        )

    private fun loadCheckpoints(context: Context, identity: InstalledIdentity): StoredCheckpoints {
        val p = prefsFor(context, identity)
        return StoredCheckpoints(
            lastRevision = p.getLong("last_revision", -1L),
            lastRevisionDigest = p.getString("last_revision_digest", "") ?: "",
            ignoredVersionCode = p.getLong("ignored_version", -1L),
            snoozedVersionCode = p.getLong("snoozed_version", -1L),
            snoozeUntilMs = p.getLong("snooze_until_ms", 0L)
        )
    }

    private fun saveRevisionCheckpoint(context: Context, identity: InstalledIdentity, revision: Long, digestHex: String): Boolean {
        return try {
            prefsFor(context, identity).edit(commit = true) {
                putLong("last_revision", revision)
                putString("last_revision_digest", digestHex)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Pure deterministic verification of a signed envelope JSON against identity, pinned public key,
     * current UTC clock, and anti-rollback checkpoints. Unit-tested directly on JVM.
     */
    fun verifyEnvelope(
        envelopeBytes: ByteArray,
        identity: InstalledIdentity,
        checkpoints: StoredCheckpoints,
        nowUtc: Instant = Instant.now(),
        pinnedKeyId: String = PINNED_KEY_ID,
        pinnedPublicKeyBase64: String = PINNED_PUBLIC_KEY_B64,
        expectedSoftwareId: String = SOFTWARE_ID
    ): Pair<CheckOutcome, Pair<Long, String>?> {
        if (envelopeBytes.isEmpty() || envelopeBytes.size > MAX_ENVELOPE_BYTES) {
            return CheckOutcome.Failed("envelope_size") to null
        }
        val envJson = try {
            JSONObject(String(envelopeBytes, StandardCharsets.UTF_8))
        } catch (_: Exception) {
            return CheckOutcome.Failed("envelope_json") to null
        }

        if (envJson.optString("algorithm") != "Ed25519") {
            return CheckOutcome.Failed("bad_algorithm") to null
        }
        if (envJson.optString("keyId") != pinnedKeyId) {
            return CheckOutcome.Failed("unknown_key_id") to null
        }
        val payloadB64 = envJson.optString("payload", "")
        val sigB64 = envJson.optString("signature", "")
        if (payloadB64.isEmpty() || sigB64.isEmpty()) {
            return CheckOutcome.Failed("missing_fields") to null
        }

        val payloadBytes = try {
            Base64.getDecoder().decode(payloadB64)
        } catch (_: Exception) {
            return CheckOutcome.Failed("bad_payload_b64") to null
        }
        val sigBytes = try {
            Base64.getDecoder().decode(sigB64)
        } catch (_: Exception) {
            return CheckOutcome.Failed("bad_sig_b64") to null
        }
        val pubKeyBytes = try {
            Base64.getDecoder().decode(pinnedPublicKeyBase64)
        } catch (_: Exception) {
            return CheckOutcome.Failed("bad_pub_key") to null
        }

        if (payloadBytes.isEmpty() || payloadBytes.size > MAX_PAYLOAD_BYTES) {
            return CheckOutcome.Failed("payload_size") to null
        }
        if (!Ed25519Verifier.verify(pubKeyBytes, payloadBytes, sigBytes)) {
            return CheckOutcome.Failed("signature_invalid") to null
        }

        val payloadDigest = sha256Hex(payloadBytes)
        val payload = try {
            JSONObject(String(payloadBytes, StandardCharsets.UTF_8))
        } catch (_: Exception) {
            return CheckOutcome.Failed("payload_json") to null
        }

        if (payload.optInt("schemaVersion", -1) != 1) {
            return CheckOutcome.Failed("schema_unsupported") to null
        }
        if (payload.optString("applicationId") != identity.applicationId) {
            return CheckOutcome.Failed("package_mismatch") to null
        }
        if (payload.optString("channel") != identity.channel) {
            return CheckOutcome.Failed("channel_mismatch") to null
        }

        val revision = payload.optLong("revision", -1L)
        if (revision < 0L) {
            return CheckOutcome.Failed("bad_revision") to null
        }
        if (checkpoints.lastRevision >= 0L) {
            if (revision < checkpoints.lastRevision) {
                return CheckOutcome.Failed("rollback_detected") to null
            }
            if (revision == checkpoints.lastRevision &&
                checkpoints.lastRevisionDigest.isNotEmpty() &&
                checkpoints.lastRevisionDigest != payloadDigest
            ) {
                return CheckOutcome.Failed("equivocation_detected") to null
            }
        }

        val issuedAt = try {
            Instant.parse(payload.optString("issuedAt"))
        } catch (_: Exception) {
            return CheckOutcome.Failed("bad_issued_at") to null
        }
        val expiresAt = try {
            Instant.parse(payload.optString("expiresAt"))
        } catch (_: Exception) {
            return CheckOutcome.Failed("bad_expires_at") to null
        }
        if (!expiresAt.isAfter(nowUtc)) {
            return CheckOutcome.Failed("envelope_expired") to null
        }
        if (issuedAt.isAfter(nowUtc.plus(Duration.ofMinutes(MAX_CLOCK_SKEW_MINUTES)))) {
            return CheckOutcome.Failed("issued_in_future") to null
        }
        val lifetime = Duration.between(issuedAt, expiresAt)
        if (lifetime.isNegative || lifetime.isZero || lifetime > Duration.ofHours(MAX_LIFETIME_HOURS)) {
            return CheckOutcome.Failed("invalid_lifetime") to null
        }

        val status = payload.optString("status")
        val releaseObj = payload.optJSONObject("release")
        val newCheckpoint = revision to payloadDigest

        when (status) {
            "none", "withdrawn" -> {
                if (releaseObj != null) {
                    return CheckOutcome.Failed("non_null_release_on_$status") to null
                }
                return CheckOutcome.UpToDate to newCheckpoint
            }
            "published" -> {
                if (releaseObj == null) {
                    return CheckOutcome.Failed("missing_release") to null
                }
                val swId = releaseObj.optString("softwareId")
                if (swId != expectedSoftwareId) {
                    return CheckOutcome.Failed("software_id_mismatch") to null
                }
                val relVersionCode = releaseObj.optLong("versionCode", -1L)
                val relVersionName = releaseObj.optString("versionName", "").trim()
                if (relVersionCode <= 0L || relVersionName.isEmpty()) {
                    return CheckOutcome.Failed("invalid_version") to null
                }
                val certSha = releaseObj.optString("certificateSha256", "")
                    .ifBlank { releaseObj.optString("signingCertificateSha256", "") }
                    .lowercase(Locale.ROOT).replace(":", "").trim()
                if (identity.signingCertSha256.isEmpty() || certSha != identity.signingCertSha256.lowercase(Locale.ROOT)) {
                    return CheckOutcome.Failed("signing_cert_mismatch") to null
                }
                val minSdk = releaseObj.optInt("minSdk", 0)
                if (minSdk > identity.sdkInt) {
                    return CheckOutcome.UpToDate to newCheckpoint
                }
                val abisJson = releaseObj.optJSONArray("abis")
                if (abisJson != null && abisJson.length() > 0) {
                    val allowed = (0 until abisJson.length()).mapNotNull { abisJson.optString(it, null) }.toSet()
                    if (identity.supportedAbis.none { it in allowed }) {
                        return CheckOutcome.UpToDate to newCheckpoint
                    }
                }
                val pageUrl = releaseObj.optString("pageUrl", "")
                    .ifBlank { releaseObj.optString("versionPageUrl", "") }
                    .trim()
                if (!isTrustedHaokeUrl(pageUrl)) {
                    return CheckOutcome.Failed("untrusted_url") to null
                }
                if (relVersionCode <= identity.versionCode) {
                    return CheckOutcome.UpToDate to newCheckpoint
                }
                val notesObj = releaseObj.optJSONObject("notes")
                val notesZh = notesObj?.optString("zh", "") ?: releaseObj.optString("releaseNotes", "")
                val notesEn = notesObj?.optString("en", "") ?: releaseObj.optString("releaseNotesEn", notesZh)
                val artifactSha = releaseObj.optString("apkSha256", "")
                    .ifBlank { releaseObj.optString("artifactSha256", "") }
                val artifactSize = releaseObj.optLong("sizeBytes", -1L)
                    .let { if (it >= 0L) it else releaseObj.optLong("artifactSize", 0L) }
                val release = UpdateRelease(
                    releaseId = releaseObj.optString("releaseId", relVersionName),
                    softwareId = swId,
                    versionCode = relVersionCode,
                    versionName = relVersionName,
                    notesZh = notesZh,
                    notesEn = notesEn,
                    versionPageUrl = pageUrl,
                    artifactSha256 = artifactSha,
                    artifactSize = artifactSize
                )
                return CheckOutcome.UpdateAvailable(release) to newCheckpoint
            }
            else -> return CheckOutcome.Failed("unknown_status") to null
        }
    }

    fun isTrustedHaokeUrl(urlStr: String): Boolean {
        if (urlStr.isBlank() || urlStr.any { it.isISOControl() || it.isWhitespace() }) return false
        return try {
            val uri = URI(urlStr)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val host = uri.host?.lowercase(Locale.ROOT)
            scheme == "https" &&
                uri.userInfo == null &&
                (host == "haoke.org" || host == "www.haoke.org") &&
                (uri.port == -1 || uri.port == 443)
        } catch (_: Exception) {
            false
        }
    }

    fun shouldAutoPrompt(release: UpdateRelease, checkpoints: StoredCheckpoints, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (checkpoints.ignoredVersionCode >= release.versionCode) return false
        if (checkpoints.snoozedVersionCode == release.versionCode && nowMs < checkpoints.snoozeUntilMs) return false
        return true
    }

    fun cancelForegroundWork() {
        generation.incrementAndGet()
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
    }

    fun checkQuietlyOnForeground(activity: Activity, isRouteSafe: () -> Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastAttemptMs < DEBOUNCE_MS) return
        runCheck(activity, manual = false, isRouteSafe = isRouteSafe)
    }

    fun checkManually(activity: Activity, onProgress: (Boolean) -> Unit = {}) {
        cancelForegroundWork()
        retryCount = 0
        runCheck(activity, manual = true, isRouteSafe = { !activity.isDestroyed && !activity.isFinishing }, onProgress = onProgress)
    }

    private fun runCheck(
        activity: Activity,
        manual: Boolean,
        isRouteSafe: () -> Boolean,
        onProgress: (Boolean) -> Unit = {}
    ) {
        if (!inFlight.compareAndSet(false, true)) return
        val gen = generation.incrementAndGet()
        lastAttemptMs = System.currentTimeMillis()
        val appContext = activity.applicationContext
        if (manual) onProgress(true)

        executor.execute {
            val outcome: CheckOutcome = try {
                val identity = resolveInstalledIdentity(appContext)
                val checkpoints = loadCheckpoints(appContext, identity)
                val raw = fetchFeedBytes(feedUrl(identity.applicationId, identity.channel))
                if (raw == null) {
                    CheckOutcome.Failed("network_error")
                } else {
                    val (verified, newCp) = verifyEnvelope(raw, identity, checkpoints)
                    if (newCp != null) {
                        val saved = saveRevisionCheckpoint(appContext, identity, newCp.first, newCp.second)
                        if (!saved) {
                            CheckOutcome.Failed("checkpoint_write_failed")
                        } else {
                            verified
                        }
                    } else {
                        verified
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed: ${e.javaClass.simpleName}")
                CheckOutcome.Failed("exception")
            } finally {
                inFlight.set(false)
            }

            mainHandler.post {
                if (manual) onProgress(false)
                if (gen != generation.get() || activity.isDestroyed || activity.isFinishing) return@post

                when (outcome) {
                    is CheckOutcome.UpdateAvailable -> {
                        retryCount = 0
                        val identity = resolveInstalledIdentity(appContext)
                        val checkpoints = loadCheckpoints(appContext, identity)
                        if (manual || (isRouteSafe() && shouldAutoPrompt(outcome.release, checkpoints))) {
                            presentUpdateDialog(activity, identity, outcome.release, manual)
                        }
                    }
                    is CheckOutcome.UpToDate -> {
                        retryCount = 0
                        if (manual) {
                            MaterialAlertDialogBuilder(activity)
                                .setTitle(R.string.haoke_update_title)
                                .setMessage(
                                    activity.getString(
                                        R.string.haoke_update_up_to_date,
                                        BuildConfig.VERSION_NAME
                                    )
                                )
                                .setPositiveButton(android.R.string.ok, null)
                                .show()
                        }
                    }
                    is CheckOutcome.Failed -> {
                        if (manual) {
                            MaterialAlertDialogBuilder(activity)
                                .setTitle(R.string.haoke_update_title)
                                .setMessage(R.string.haoke_update_check_failed)
                                .setPositiveButton(android.R.string.ok, null)
                                .show()
                        } else if (retryCount < RETRY_DELAYS_MS.size && isRouteSafe()) {
                            val delay = RETRY_DELAYS_MS[retryCount++]
                            val r = Runnable {
                                if (!activity.isDestroyed && !activity.isFinishing && isRouteSafe()) {
                                    runCheck(activity, manual = false, isRouteSafe = isRouteSafe)
                                }
                            }
                            pendingRetryRunnable = r
                            mainHandler.postDelayed(r, delay)
                        }
                    }
                }
            }
        }
    }

    private fun presentUpdateDialog(
        activity: Activity,
        identity: InstalledIdentity,
        release: UpdateRelease,
        manual: Boolean
    ) {
        if (activity.isDestroyed || activity.isFinishing) return
        // Presentation-boundary persistence: commit a 24h snooze before showing auto-prompt
        // so forced dismissal/crash cannot re-spam within 24h, while "Later" naturally reminds after 24h.
        val persisted = try {
            prefsFor(activity, identity).edit(commit = true) {
                putLong("snoozed_version", release.versionCode)
                putLong("snooze_until_ms", System.currentTimeMillis() + SNOOZE_MS)
            }
            true
        } catch (_: Exception) {
            false
        }
        if (!manual && !persisted) return

        val notes = if (AppLanguageHelper.isChinesePrimary()) {
            release.notesZh.ifBlank { release.notesEn }
        } else {
            release.notesEn.ifBlank { release.notesZh }
        }
        val body = buildString {
            append(activity.getString(R.string.haoke_update_available_message, release.versionName))
            if (notes.isNotBlank()) {
                append("\n\n")
                append(notes)
            }
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.haoke_update_title)
            .setMessage(body)
            .setPositiveButton(R.string.haoke_update_open_page) { _, _ ->
                activity.openExternalUrl(release.versionPageUrl)
            }
            .setNeutralButton(R.string.haoke_update_later) { _, _ ->
                prefsFor(activity, identity).edit(commit = true) {
                    putLong("snoozed_version", release.versionCode)
                    putLong("snooze_until_ms", System.currentTimeMillis() + SNOOZE_MS)
                }
            }
            .setNegativeButton(R.string.haoke_update_ignore) { _, _ ->
                prefsFor(activity, identity).edit(commit = true) {
                    putLong("ignored_version", release.versionCode)
                }
            }
            .show()
    }

    private fun fetchFeedBytes(urlStr: String): ByteArray? {
        if (!urlStr.startsWith("https://")) return null
        val conn = (URL(urlStr).openConnection() as? HttpsURLConnection) ?: return null
        return try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode != 200) return null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_ENVELOPE_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }
}
