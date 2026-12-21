/*  DarkModeLiveWallpaper — Haoke Community Optimization
    Copyright © 2026 Haoke Tools
    Licensed under GNU GPL-3.0-or-later.
*/
package com.github.cvzi.darkmodewallpaper

import com.github.cvzi.darkmodewallpaper.updates.Ed25519Verifier
import com.github.cvzi.darkmodewallpaper.updates.HaokeUpdateChecker
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64

class HaokeFormalReleaseUnitTest {

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    @Test
    fun ed25519_rfc8032_vector1_emptyMessage() {
        val pub = hexToBytes("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val msg = ByteArray(0)
        val sig = hexToBytes(
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
                "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"
        )
        assertTrue(Ed25519Verifier.verify(pub, msg, sig))
        val badSig = sig.clone().apply { this[0] = (this[0].toInt() xor 0x01).toByte() }
        assertFalse(Ed25519Verifier.verify(pub, msg, badSig))
        assertFalse(Ed25519Verifier.verify(pub, byteArrayOf(0x00), sig))
    }

    @Test
    fun ed25519_rfc8032_vector2_singleByte() {
        val pub = hexToBytes("3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c")
        val msg = hexToBytes("72")
        val sig = hexToBytes(
            "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da" +
                "085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"
        )
        assertTrue(Ed25519Verifier.verify(pub, msg, sig))
    }

    @Test
    fun ed25519_rfc8032_vector3_twoBytes() {
        val pub = hexToBytes("fc51cd8e6218a1a38da47ed00230f0580816ed13ba3303ac5deb911548908025")
        val msg = hexToBytes("af82")
        val sig = hexToBytes(
            "6291d657deec24024827e69c3abe01a30ce548a284743a445e3680d7db5ac3ac" +
                "18ff9b538d16f290ae67f760984dc6594a7c15e9716ed28dc027beceea1ec40a"
        )
        assertTrue(Ed25519Verifier.verify(pub, msg, sig))
    }

    private fun generateEd25519TestKeyPair(): Pair<ByteArray, java.security.PrivateKey> {
        val kpg = KeyPairGenerator.getInstance("Ed25519")
        val kp = kpg.generateKeyPair()
        val encoded = kp.public.encoded
        // X.509 SubjectPublicKeyInfo for Ed25519 ends with the raw 32-byte public key
        val rawPub = encoded.copyOfRange(encoded.size - 32, encoded.size)
        return rawPub to kp.private
    }

    private fun signEnvelope(
        payloadJson: JSONObject,
        privKey: java.security.PrivateKey,
        keyId: String = "haoke-updates-testkey"
    ): ByteArray {
        val payloadBytes = payloadJson.toString().toByteArray(StandardCharsets.UTF_8)
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(privKey)
        signer.update(payloadBytes)
        val sigBytes = signer.sign()
        val env = JSONObject().apply {
            put("algorithm", "Ed25519")
            put("keyId", keyId)
            put("payload", Base64.getEncoder().encodeToString(payloadBytes))
            put("signature", Base64.getEncoder().encodeToString(sigBytes))
        }
        return env.toString().toByteArray(StandardCharsets.UTF_8)
    }

    private fun sampleIdentity() = HaokeUpdateChecker.InstalledIdentity(
        applicationId = "com.github.cvzi.darkmodewallpaper.haoke",
        channel = "stable",
        versionCode = 70L,
        signingCertSha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        sdkInt = 34,
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a")
    )

    private fun publishedPayload(
        now: Instant,
        revision: Long = 10L,
        versionCode: Long = 71L,
        certSha: String = sampleIdentity().signingCertSha256,
        pageUrl: String = "https://haoke.org/software/01bf38cc0f869ab3",
        minSdk: Int = 29,
        abis: List<String> = listOf("arm64-v8a"),
        status: String = "published",
        includeRelease: Boolean = true
    ): JSONObject {
        return JSONObject().apply {
            put("schemaVersion", 1)
            put("applicationId", sampleIdentity().applicationId)
            put("channel", "stable")
            put("revision", revision)
            put("issuedAt", now.minusSeconds(60).toString())
            put("expiresAt", now.plusSeconds(3600).toString())
            put("status", status)
            if (includeRelease) {
                put("release", JSONObject().apply {
                    put("releaseId", "rel-$versionCode")
                    put("softwareId", HaokeUpdateChecker.SOFTWARE_ID)
                    put("versionCode", versionCode)
                    put("versionName", "1.9.3-haoke.4")
                    put("signingCertificateSha256", certSha)
                    put("minSdk", minSdk)
                    put("abis", JSONArray(abis))
                    put("versionPageUrl", pageUrl)
                    put("notes", JSONObject().apply {
                        put("zh", "修复若干问题")
                        put("en", "Bug fixes")
                    })
                })
            }
        }
    }

    @Test
    fun haokeUpdateChecker_verifiesValidPublishedAndRejectsTampering() {
        val (pub, priv) = generateEd25519TestKeyPair()
        val pubB64 = Base64.getEncoder().encodeToString(pub)
        val now = Instant.parse("2026-12-21T08:00:00Z")
        val id = sampleIdentity()
        val emptyCp = HaokeUpdateChecker.StoredCheckpoints()

        // 1. Valid newer published release
        val validEnv = signEnvelope(publishedPayload(now, revision = 10, versionCode = 71), priv)
        val (outcome, cp) = HaokeUpdateChecker.verifyEnvelope(
            validEnv, id, emptyCp, now, "haoke-updates-testkey", pubB64
        )
        assertTrue("Expected UpdateAvailable, got $outcome", outcome is HaokeUpdateChecker.CheckOutcome.UpdateAvailable)
        val release = (outcome as HaokeUpdateChecker.CheckOutcome.UpdateAvailable).release
        assertEquals(71L, release.versionCode)
        assertEquals("1.9.3-haoke.4", release.versionName)
        assertNotNull(cp)
        assertEquals(10L, cp!!.first)

        // 2. Rollback revision rejected
        val olderRevEnv = signEnvelope(publishedPayload(now, revision = 9, versionCode = 72), priv)
        val (rollbackOut, _) = HaokeUpdateChecker.verifyEnvelope(
            olderRevEnv, id, HaokeUpdateChecker.StoredCheckpoints(lastRevision = 10L, lastRevisionDigest = cp.second),
            now, "haoke-updates-testkey", pubB64
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.Failed("rollback_detected"), rollbackOut)

        // 3. Equivocation (same revision, different payload bytes) rejected
        val equivEnv = signEnvelope(publishedPayload(now, revision = 10, versionCode = 72), priv)
        val (equivOut, _) = HaokeUpdateChecker.verifyEnvelope(
            equivEnv, id, HaokeUpdateChecker.StoredCheckpoints(lastRevision = 10L, lastRevisionDigest = cp.second),
            now, "haoke-updates-testkey", pubB64
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.Failed("equivocation_detected"), equivOut)

        // 4. Signing cert mismatch rejected
        val badCertEnv = signEnvelope(publishedPayload(now, certSha = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"), priv)
        val (badCertOut, _) = HaokeUpdateChecker.verifyEnvelope(
            badCertEnv, id, emptyCp, now, "haoke-updates-testkey", pubB64
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.Failed("signing_cert_mismatch"), badCertOut)

        // 5. Untrusted redirect / userInfo URL spoofing rejected
        val spoofUrlEnv = signEnvelope(publishedPayload(now, pageUrl = "https://haoke.org@evil.example/apk"), priv)
        val (spoofOut, _) = HaokeUpdateChecker.verifyEnvelope(
            spoofUrlEnv, id, emptyCp, now, "haoke-updates-testkey", pubB64
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.Failed("untrusted_url"), spoofOut)

        // 6. Expired envelope rejected
        val expiredPayload = publishedPayload(now).apply {
            put("issuedAt", now.minusSeconds(7200).toString())
            put("expiresAt", now.minusSeconds(1).toString())
        }
        val (expOut, _) = HaokeUpdateChecker.verifyEnvelope(
            signEnvelope(expiredPayload, priv), id, emptyCp, now, "haoke-updates-testkey", pubB64
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.Failed("envelope_expired"), expOut)

        // 7. Status withdrawn with null release -> UpToDate
        val withdrawnPayload = publishedPayload(now, revision = 11, status = "withdrawn", includeRelease = false)
        val (wdOut, wdCp) = HaokeUpdateChecker.verifyEnvelope(
            signEnvelope(withdrawnPayload, priv), id, emptyCp, now, "haoke-updates-testkey", pubB64
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.UpToDate, wdOut)
        assertEquals(11L, wdCp?.first)

        // 8. Incompatible minSdk -> UpToDate (silent no-op)
        val highSdkEnv = signEnvelope(publishedPayload(now, minSdk = 35), priv)
        val (sdkOut, _) = HaokeUpdateChecker.verifyEnvelope(
            highSdkEnv, id, emptyCp, now, "haoke-updates-testkey", pubB64
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.UpToDate, sdkOut)

        // 9. Snooze 24h & Ignore prompt policy
        val nowMs = 1_000_000L
        assertTrue(HaokeUpdateChecker.shouldAutoPrompt(release, emptyCp, nowMs))
        val snoozedCp = HaokeUpdateChecker.StoredCheckpoints(snoozedVersionCode = 71L, snoozeUntilMs = nowMs + 60_000L)
        assertFalse(HaokeUpdateChecker.shouldAutoPrompt(release, snoozedCp, nowMs))
        assertTrue(HaokeUpdateChecker.shouldAutoPrompt(release, snoozedCp, nowMs + 60_001L))
        val ignoredCp = HaokeUpdateChecker.StoredCheckpoints(ignoredVersionCode = 71L)
        assertFalse(HaokeUpdateChecker.shouldAutoPrompt(release, ignoredCp, nowMs + 999_999_999L))
        assertTrue(HaokeUpdateChecker.shouldAutoPrompt(release.copy(versionCode = 72L), ignoredCp, nowMs))
    }

    @Test
    fun haokeUpdateChecker_verifiesRealLiveServerEnvelopeInterop() {
        val liveEnvelope = """{"algorithm":"Ed25519","keyId":"haoke-updates-000ef7a45a5a58d5","payload":"eyJzY2hlbWFWZXJzaW9uIjoxLCJhcHBsaWNhdGlvbklkIjoiY29tLmdpdGh1Yi5jdnppLmRhcmttb2Rld2FsbHBhcGVyLmhhb2tlIiwiY2hhbm5lbCI6InN0YWJsZSIsInJldmlzaW9uIjoxLCJpc3N1ZWRBdCI6IjIwMjYtMTItMjFUMTA6MTE6MTAuMjU0WiIsImV4cGlyZXNBdCI6IjIwMjYtMTItMjJUMTA6MTE6MTAuMjU0WiIsInN0YXR1cyI6InB1Ymxpc2hlZCIsInJlbGVhc2UiOnsicmVsZWFzZUlkIjoiYW5kcm9pZC0xLTktMy1oYW9rZS0zLXZjNzAiLCJzb2Z0d2FyZUlkIjoiMDFiZjM4Y2MwZjg2OWFiMyIsInZlcnNpb25Db2RlIjo3MCwidmVyc2lvbk5hbWUiOiIxLjkuMy1oYW9rZS4zIiwicHVibGlzaGVkQXQiOiIyMDI2LTEyLTIxVDEwOjExOjEwLjI1NFoiLCJub3RlcyI6eyJ6aCI6IjEuOS4zLWhhb2tlLjMg5q2j5byP54mI77ya5YWo5paw44CM5p6B566A5pm056m644CN5Y6f55SfIE1hdGVyaWFsIDMg55WM6Z2i5LiO6YWN5aWX6Ieq6YCC5bqU5Zu+5qCH77yM5a6M5pW05Lit6Iux5Y+M6K+t77yM5paw5aKe5aSc6Ze05oqk55y86aKE6K6+44CB56a757q/5aSp5paH5pel5Ye65pel6JC944CB5Zub5pe25q615aSp6Imy44CB5aSa5Zu+6L2u5pKt44CB5Y+M5b+r5o2356OB6LS044CB6Kej6ZSB5Yqo5pWI5LiO5pys5ZywIFpJUCDlpIfku73mgaLlpI3vvIzlubbmjqXlhaXmtannp5EgRWQyNTUxOSDnrb7lkI3mm7TmlrDmo4Dmn6XjgIIiLCJlbiI6IjEuOS4zLWhhb2tlLjMgRm9ybWFsIFJlbGVhc2U6IE5ldyBEYXlsaWdodCBFZGl0b3JpYWwgTWluaW1hbCBNYXRlcmlhbCAzIFVJICYgYWRhcHRpdmUgaWNvbiwgZnVsbCBDaGluZXNlL0VuZ2xpc2ggVUksIDkgb2ZmbGluZSBmZWF0dXJlcyAobmlnaHQgcHJlc2V0cywgb2ZmbGluZSBzb2xhciBzdW5yaXNlL3N1bnNldCwgNC1wZXJpb2Qgc2t5LCBtdWx0aS1pbWFnZSBzbGlkZXNob3csIGR1YWwgUXVpY2sgU2V0dGluZ3MgdGlsZXMsIHVubG9jayBhbmltYXRpb25zICYgbG9jYWwgWklQIGJhY2t1cC9yZXN0b3JlKSwgcGx1cyBzaWduZWQgSGFva2UgRWQyNTUxOSB1cGRhdGUgY2hlY2suIn0sInBhZ2VVcmwiOiJodHRwczovL2hhb2tlLm9yZy9zb2Z0d2FyZS8wMWJmMzhjYzBmODY5YWIzL3JlbGVhc2VzL2FuZHJvaWQtMS05LTMtaGFva2UtMy12YzcwIiwiYXBrU2hhMjU2IjoiM2Q4YTg4NDE2NDZhNmU5NWNlYjZkODAyNjhmOGVmYzVmMWUyZDdjYjU0MjFlMjU3ZDcyZDI1MTQ4Nzg1MjY5OSIsImNlcnRpZmljYXRlU2hhMjU2IjoiYmQ2NThlNDFkYWE1YTRkZWYxODE1ZjdiOGZhZjMwZTdlMTQyMzJmOTdmMDExMjhjYTkzMjcxYWQ2YmE1ODBkZiIsInNpemVCeXRlcyI6MzA0NzA3MCwibWluU2RrIjoyOSwiYWJpcyI6WyJhcm02NC12OGEiLCJhcm1lYWJpLXY3YSIsIng4NiIsIng4Nl82NCJdfX0=","signature":"KdomUG6s6Y5golTDzMdGiyuQurzqryEd/Z5TiR/urVuBk4Hah4CHpn8RRWUrLn/rWaQKMWJZqAR6gDQUpbJJDg=="}""".toByteArray(StandardCharsets.UTF_8)

        val now = Instant.parse("2026-12-21T10:30:00Z")
        val realCert = "bd658e41daa5a4def1815f7b8faf30e7e14232f97f01128ca93271ad6ba580df"
        val olderInstalled = HaokeUpdateChecker.InstalledIdentity(
            applicationId = "com.github.cvzi.darkmodewallpaper.haoke",
            channel = "stable",
            versionCode = 69L,
            signingCertSha256 = realCert,
            sdkInt = 31,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a")
        )
        val (outOlder, cpOlder) = HaokeUpdateChecker.verifyEnvelope(
            envelopeBytes = liveEnvelope,
            identity = olderInstalled,
            checkpoints = HaokeUpdateChecker.StoredCheckpoints(),
            nowUtc = now
        )
        assertTrue("Expected UpdateAvailable for live server envelope, got $outOlder", outOlder is HaokeUpdateChecker.CheckOutcome.UpdateAvailable)
        val rel = (outOlder as HaokeUpdateChecker.CheckOutcome.UpdateAvailable).release
        assertEquals(70L, rel.versionCode)
        assertEquals("1.9.3-haoke.3", rel.versionName)
        assertEquals("https://haoke.org/software/01bf38cc0f869ab3/releases/android-1-9-3-haoke-3-vc70", rel.versionPageUrl)
        assertEquals(3047070L, rel.artifactSize)
        assertEquals(1L, cpOlder?.first)

        val currentInstalled = olderInstalled.copy(versionCode = 71L)
        val (outCurrent, _) = HaokeUpdateChecker.verifyEnvelope(
            envelopeBytes = liveEnvelope,
            identity = currentInstalled,
            checkpoints = HaokeUpdateChecker.StoredCheckpoints(),
            nowUtc = now
        )
        assertEquals(HaokeUpdateChecker.CheckOutcome.UpToDate, outCurrent)
    }

    @Test
    fun solarCalculator_beijingWinterSolsticeAndSydneySummerSanity() {
        val date = LocalDate.of(2026, 12, 21)
        val beijing = SolarCalculator.calculate(39.9042, 116.4074, date, ZoneId.of("Asia/Shanghai"))
        // Beijing winter solstice sunrise ~07:33, sunset ~16:53
        assertTrue("Beijing sunrise out of range: ${beijing.sunrise}", beijing.sunrise.hour in 7..8)
        assertTrue("Beijing sunset out of range: ${beijing.sunset}", beijing.sunset.hour in 16..17)

        val sydney = SolarCalculator.calculate(-33.8688, 151.2093, date, ZoneId.of("Australia/Sydney"))
        // Sydney summer solstice sunrise ~05:40, sunset ~20:05
        assertTrue("Sydney sunrise out of range: ${sydney.sunrise}", sydney.sunrise.hour in 5..6)
        assertTrue("Sydney sunset out of range: ${sydney.sunset}", sydney.sunset.hour in 19..20)
    }
}
