package com.rohit.voicepause.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun semVerComparesStablePreReleaseAndMetadata() {
        assertTrue(UpdateManager.isNewerVersion("v1.2.0", "1.0.0"))
        assertTrue(UpdateManager.isNewerVersion("1.0.1", "1.0"))
        assertTrue(UpdateManager.isNewerVersion("1.0.0", "1.0.0-beta.1"))
        assertTrue(UpdateManager.isNewerVersion("v2.0.0+build12", "1.9.9"))

        // Downgrade & equal versions must never prompt
        assertFalse(UpdateManager.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("0.9.9", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.0.0-alpha.1", "1.0.0"))
    }

    @Test
    fun malformedVersionsReturnFalseInsteadOfStringInequality() {
        assertFalse(UpdateManager.isNewerVersion("nightly", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("v1.a.0", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("", "1.0.0"))
        assertNull(UpdateManager.parseSemVer("dev-snapshot"))
    }

    @Test
    fun selectApkAssetPrefersMatchingAbiThenUniversalThenFirst() {
        val assets = listOf(
            ApkAssetCandidate("pausify-universal.apk", "https://example/u.apk", 10, null),
            ApkAssetCandidate("pausify-armeabi-v7a.apk", "https://example/v7.apk", 8, null),
            ApkAssetCandidate("pausify-arm64-v8a.apk", "https://example/v8.apk", 9, "abc"),
            ApkAssetCandidate("checksums.sha256", "https://example/sums", 1, null)
        )

        assertEquals("pausify-arm64-v8a.apk", UpdateManager.selectApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))?.name)
        assertEquals("pausify-universal.apk", UpdateManager.selectApkAsset(assets, listOf("x86_64"))?.name)
        assertNull(UpdateManager.selectApkAsset(listOf(assets.last()), listOf("arm64-v8a")))
    }
}
