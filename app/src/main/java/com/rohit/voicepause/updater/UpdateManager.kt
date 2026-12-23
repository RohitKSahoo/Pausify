package com.rohit.voicepause.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import android.util.Log
import androidx.core.content.FileProvider
import com.rohit.voicepause.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val hasUpdate: Boolean,
    val latestVersion: String,
    val currentVersion: String,
    val downloadUrl: String?,
    val releaseNotes: String,
    val releasePageUrl: String,
    val assetSizeBytes: Long,
    val sha256Expected: String? = null
)

data class ApkAssetCandidate(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256Digest: String?
)

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        return when {
            preRelease == null && other.preRelease != null -> 1
            preRelease != null && other.preRelease == null -> -1
            preRelease == null && other.preRelease == null -> 0
            else -> preRelease!!.compareTo(other.preRelease!!)
        }
    }
}

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: UpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Skipped(val latestVersion: String) : UpdateCheckResult()
    data class Cooldown(val remainingMs: Long) : UpdateCheckResult()
    data class Error(val message: String, val rateLimited: Boolean = false) : UpdateCheckResult()
}

object UpdateManager {
    private const val TAG = "VoicePause/Updater"
    const val GITHUB_OWNER = "RohitKSahoo"
    const val GITHUB_REPO = "Pausify"
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    private const val PREFS_NAME = "pausify_updater_prefs"
    private const val KEY_ETAG = "etag"
    private const val KEY_CACHED_JSON = "cached_json"
    private const val KEY_LAST_CHECKED_AT = "last_checked_at"
    private const val KEY_SKIPPED_VERSION = "skipped_version"
    private const val KEY_NOTIFIED_VERSION = "notified_version"

    private const val SILENT_COOLDOWN_MS = 6L * 60L * 60L * 1_000L // 6 hours
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val UPDATES_SUBDIR = "updates"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ======================
    // PURE SEMVER & ASSET SELECTION (JVM-testable)
    // ======================

    fun normalizeVersion(raw: String): String {
        var v = raw.trim()
        if (v.startsWith("v", ignoreCase = true)) v = v.substring(1)
        val plusIdx = v.indexOf('+')
        if (plusIdx >= 0) v = v.substring(0, plusIdx)
        return v.trim()
    }

    fun parseSemVer(raw: String): SemVer? {
        val cleaned = normalizeVersion(raw)
        if (cleaned.isEmpty()) return null
        val dashIdx = cleaned.indexOf('-')
        val core = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
        val pre = if (dashIdx >= 0) cleaned.substring(dashIdx + 1).ifBlank { null } else null

        val parts = core.split('.')
        if (parts.isEmpty() || parts.size > 3) return null
        val major = parts[0].toIntOrNull() ?: return null
        val minor = if (parts.size >= 2) parts[1].toIntOrNull() ?: return null else 0
        val patch = if (parts.size >= 3) parts[2].toIntOrNull() ?: return null else 0
        if (major < 0 || minor < 0 || patch < 0) return null
        return SemVer(major, minor, patch, pre)
    }

    /**
     * Strict SemVer comparison. Never falls back to string inequality so malformed
     * tags or local dev builds never trigger bogus downgrade prompts.
     */
    fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val latest = parseSemVer(latestRaw) ?: return false
        val current = parseSemVer(currentRaw) ?: return false
        return latest > current
    }

    fun selectApkAsset(
        candidates: List<ApkAssetCandidate>,
        supportedAbis: List<String>
    ): ApkAssetCandidate? {
        val apks = candidates.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        if (apks.size == 1) return apks.first()

        for (abi in supportedAbis) {
            apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }?.let { return it }
        }
        apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }?.let { return it }
        return apks.first()
    }

    // ======================
    // PREFERENCE HELPERS
    // ======================

    fun getSkippedVersion(context: Context): String? =
        prefs(context).getString(KEY_SKIPPED_VERSION, null)

    fun skipVersion(context: Context, version: String) {
        prefs(context).edit().putString(KEY_SKIPPED_VERSION, normalizeVersion(version)).apply()
    }

    fun getNotifiedVersion(context: Context): String? =
        prefs(context).getString(KEY_NOTIFIED_VERSION, null)

    fun markNotifiedVersion(context: Context, version: String) {
        prefs(context).edit().putString(KEY_NOTIFIED_VERSION, normalizeVersion(version)).apply()
    }

    // ======================
    // UPDATE CHECK (blocking — call from IO thread)
    // ======================

    fun checkForUpdates(
        context: Context,
        force: Boolean = false,
        ignoreSkipped: Boolean = false
    ): UpdateCheckResult {
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        val now = System.currentTimeMillis()

        if (!force) {
            val lastChecked = p.getLong(KEY_LAST_CHECKED_AT, 0L)
            val elapsed = now - lastChecked
            if (lastChecked > 0L && elapsed < SILENT_COOLDOWN_MS) {
                return UpdateCheckResult.Cooldown(SILENT_COOLDOWN_MS - elapsed)
            }
        }

        val savedEtag = p.getString(KEY_ETAG, null)
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Pausify/${BuildConfig.VERSION_NAME}")
                if (!savedEtag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", savedEtag)
                }
            }

            val code = conn.responseCode
            when (code) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    p.edit().putLong(KEY_LAST_CHECKED_AT, now).apply()
                    val cached = p.getString(KEY_CACHED_JSON, null)
                        ?: return UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                    evaluateReleaseJson(appCtx, cached, ignoreSkipped)
                }

                HttpURLConnection.HTTP_OK -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val newEtag = conn.getHeaderField("ETag")
                    p.edit()
                        .putLong(KEY_LAST_CHECKED_AT, now)
                        .putString(KEY_CACHED_JSON, body)
                        .apply {
                            if (!newEtag.isNullOrBlank()) putString(KEY_ETAG, newEtag)
                        }
                        .apply()
                    evaluateReleaseJson(appCtx, body, ignoreSkipped)
                }

                HttpURLConnection.HTTP_NOT_FOUND -> {
                    p.edit().putLong(KEY_LAST_CHECKED_AT, now).apply()
                    UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }

                403, 429 -> {
                    UpdateCheckResult.Error(
                        "GitHub rate limit reached. Try again later.",
                        rateLimited = true
                    )
                }

                else -> {
                    UpdateCheckResult.Error("Update check failed (HTTP $code)")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Update check error: ${e.message}")
            UpdateCheckResult.Error("Couldn't reach GitHub. Check your connection.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun evaluateReleaseJson(
        context: Context,
        rawJson: String,
        ignoreSkipped: Boolean
    ): UpdateCheckResult {
        return try {
            val json = JSONObject(rawJson)
            if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
                return UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }

            val tagName = json.optString("tag_name", "")
            val latestNormalized = normalizeVersion(tagName)
            val currentNormalized = normalizeVersion(BuildConfig.VERSION_NAME)

            if (!isNewerVersion(latestNormalized, currentNormalized)) {
                return UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }

            if (!ignoreSkipped && getSkippedVersion(context) == latestNormalized) {
                return UpdateCheckResult.Skipped(latestNormalized)
            }

            val assetsJson = json.optJSONArray("assets") ?: JSONArray()
            val apkCandidates = mutableListOf<ApkAssetCandidate>()
            val shaAssets = mutableMapOf<String, String>()

            for (i in 0 until assetsJson.length()) {
                val asset = assetsJson.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                val size = asset.optLong("size", 0L)
                val rawDigest = asset.optString("digest", "")
                val shaDigest = rawDigest
                    .takeIf { it.startsWith("sha256:", ignoreCase = true) }
                    ?.substringAfter(":")
                    ?.trim()
                    ?.lowercase()

                when {
                    name.endsWith(".apk", ignoreCase = true) && url.isNotBlank() -> {
                        apkCandidates += ApkAssetCandidate(name, url, size, shaDigest)
                    }
                    name.endsWith(".sha256", ignoreCase = true) && url.isNotBlank() -> {
                        shaAssets[name.removeSuffix(".sha256")] = url
                    }
                }
            }

            val selected = selectApkAsset(apkCandidates, Build.SUPPORTED_ABIS.toList())
            val expectedSha = selected?.sha256Digest ?: selected?.let { apk ->
                shaAssets[apk.name]?.let { fetchSha256Text(it) }
            }

            val info = UpdateInfo(
                hasUpdate = true,
                latestVersion = latestNormalized,
                currentVersion = currentNormalized,
                downloadUrl = selected?.downloadUrl,
                releaseNotes = json.optString("body", "").ifBlank { "Bug fixes and improvements." },
                releasePageUrl = json.optString(
                    "html_url",
                    "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
                ),
                assetSizeBytes = selected?.sizeBytes ?: 0L,
                sha256Expected = expectedSha
            )
            UpdateCheckResult.UpdateAvailable(info)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse release JSON: ${e.message}", e)
            UpdateCheckResult.Error("Invalid release metadata from GitHub.")
        }
    }

    private fun fetchSha256Text(urlString: String): String? {
        return try {
            val conn = openWithRedirects(urlString) ?: return null
            conn.use { c ->
                if (c.responseCode != HttpURLConnection.HTTP_OK) return null
                val text = c.inputStream.bufferedReader().use { it.readText() }.trim()
                val token = text.split(Regex("\\s+")).firstOrNull()?.lowercase()
                token?.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
            }
        } catch (_: Exception) {
            null
        }
    }

    // ======================
    // STREAMING DOWNLOAD + SHA-256 VERIFY
    // ======================

    fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> {
        val url = info.downloadUrl ?: return Result.failure(IllegalStateException("No APK asset in release"))
        val dir = File(context.applicationContext.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
        val finalFile = File(dir, "update-${info.latestVersion}.apk")
        val tmpFile = File(dir, "update-${info.latestVersion}.apk.tmp")

        return try {
            if (tmpFile.exists()) tmpFile.delete()
            val conn = openWithRedirects(url)
                ?: return Result.failure(IllegalStateException("Too many redirects"))

            conn.use { c ->
                if (c.responseCode != HttpURLConnection.HTTP_OK) {
                    return Result.failure(IllegalStateException("Download failed (HTTP ${c.responseCode})"))
                }

                val expectedLength = c.contentLengthLong.takeIf { it > 0L } ?: info.assetSizeBytes
                var downloaded = 0L
                var lastPct = -1
                var lastEmitMs = 0L
                val buffer = ByteArray(16 * 1024)

                c.inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (expectedLength > 0L) {
                                val pct = ((downloaded * 100L) / expectedLength).toInt().coerceIn(0, 100)
                                if (pct != lastPct || now - lastEmitMs >= 50L) {
                                    lastPct = pct
                                    lastEmitMs = now
                                    val fraction = pct / 100f
                                    mainHandler.post { onProgress(fraction) }
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (tmpFile.length() <= 0L) {
                    tmpFile.delete()
                    return Result.failure(IllegalStateException("Downloaded file is empty"))
                }
                if (expectedLength > 0L && tmpFile.length() != expectedLength) {
                    tmpFile.delete()
                    return Result.failure(IllegalStateException("Incomplete download (${tmpFile.length()}/$expectedLength bytes)"))
                }
            }

            // Verify SHA-256 checksum if provided by the release.
            val expectedSha = info.sha256Expected
            if (!expectedSha.isNullOrBlank()) {
                val actualSha = computeSha256(tmpFile)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    tmpFile.delete()
                    return Result.failure(SecurityException("Checksum mismatch — download discarded"))
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            mainHandler.post { onProgress(1f) }
            Result.success(finalFile)
        } catch (e: Exception) {
            tmpFile.delete()
            Log.e(TAG, "APK download failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun openWithRedirects(initialUrl: String): HttpURLConnection? {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "Pausify/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) return null
                currentUrl = location
            } else {
                return conn
            }
        }
        return null
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T {
        return try {
            block(this)
        } finally {
            disconnect()
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    // ======================
    // CLEANUP & INSTALLER
    // ======================

    fun cleanupOldApks(context: Context) {
        val dir = File(context.applicationContext.cacheDir, UPDATES_SUBDIR)
        if (!dir.exists()) return
        val current = BuildConfig.VERSION_NAME
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".tmp")) {
                file.delete()
                return@forEach
            }
            val match = Regex("""update-(.+)\.apk""").matchEntire(file.name)
            val fileVersion = match?.groupValues?.getOrNull(1)
            if (fileVersion == null || !isNewerVersion(fileVersion, current)) {
                file.delete()
            }
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch installer: ${e.message}", e)
            false
        }
    }

    fun openReleaseInBrowser(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot open browser: ${e.message}")
        }
    }
}
