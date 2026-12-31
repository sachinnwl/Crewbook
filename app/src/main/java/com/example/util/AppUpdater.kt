package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UpdateConfig(
    val repoInput: String = AppUpdater.DEFAULT_GITHUB_REPO,
    val branch: String = AppUpdater.DEFAULT_GITHUB_BRANCH,
    val githubToken: String = "",
    val autoCheckOnLaunch: Boolean = true,
    val lastCheckedAtMs: Long = 0L
) {
    val normalizedRepo: String?
        get() = AppUpdater.normalizeGitHubRepo(repoInput)

    val cleanBranch: String
        get() = branch.trim().ifBlank { "main" }

    val isConfigured: Boolean
        get() = normalizedRepo != null
}

data class ReleaseChangelogSection(
    val title: String,
    val items: List<String>
)

data class UpdateMetadata(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val publishedAt: String,
    val changes: List<String> = emptyList(),
    val sourceLabel: String = "Branch Manifest",
    val releaseTag: String = "",
    val assetApiUrl: String = "",
    val changelogSections: List<ReleaseChangelogSection> = emptyList()
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object NotConfigured : UpdateState
    data class Checking(val manual: Boolean) : UpdateState
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val checkedAtMs: Long,
        val sourceLabel: String = "GitHub"
    ) : UpdateState
    data class UpdateAvailable(
        val metadata: UpdateMetadata,
        val resolvedApkUrl: String
    ) : UpdateState
    data class Downloading(
        val metadata: UpdateMetadata,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : UpdateState
    data class ReadyToInstall(
        val metadata: UpdateMetadata,
        val apkFile: File,
        val needsInstallPermission: Boolean
    ) : UpdateState
    data class Error(val message: String, val manual: Boolean) : UpdateState
}

object AppUpdater {
    const val DEFAULT_GITHUB_REPO = "sachinnwl/Crewbook"
    const val DEFAULT_GITHUB_BRANCH = "main"
    const val DEFAULT_PAGES_URL = "https://sachinnwl.github.io/Crewbook/"

    private const val PREFS_NAME = "crewbook_updater_prefs"
    private const val KEY_REPO = "github_repo"
    private const val KEY_BRANCH = "github_branch"
    private const val KEY_TOKEN = "github_token"
    private const val KEY_AUTO_CHECK = "auto_check"
    private const val KEY_LAST_CHECK = "last_check_ms"

    private const val UPDATES_SUBDIR = "updates"
    private const val UPDATE_APK_NAME = "CrewBook-update.apk"
    private const val UPDATE_PART_NAME = "CrewBook-update.apk.part"
    private const val MAX_REDIRECTS = 6
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MANIFEST_CONNECT_TIMEOUT_MS = 10_000
    private const val MANIFEST_READ_TIMEOUT_MS = 12_000
    private const val MANIFEST_TOTAL_TIMEOUT_MS = 28_000L

    private val GITHUB_AUTH_HOSTS = setOf(
        "raw.githubusercontent.com",
        "api.github.com",
        "github.com"
    )

    val currentVersionCode: Int
        get() = BuildConfig.VERSION_CODE

    val currentVersionName: String
        get() = BuildConfig.VERSION_NAME

    fun loadConfig(context: Context): UpdateConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawRepo = prefs.getString(KEY_REPO, null)?.trim().orEmpty()
        val normalized = normalizeGitHubRepo(rawRepo)
        val resolvedRepo = when {
            rawRepo.isBlank() || normalized == null -> DEFAULT_GITHUB_REPO
            normalized.equals("sachinnwl/LABOUR-", ignoreCase = true) -> DEFAULT_GITHUB_REPO
            else -> rawRepo
        }
        val resolvedBranch = prefs.getString(KEY_BRANCH, null)?.trim().orEmpty().ifBlank { DEFAULT_GITHUB_BRANCH }
        if (resolvedRepo != rawRepo) {
            prefs.edit().putString(KEY_REPO, resolvedRepo).putString(KEY_BRANCH, resolvedBranch).apply()
        }
        return UpdateConfig(
            repoInput = resolvedRepo,
            branch = resolvedBranch,
            githubToken = prefs.getString(KEY_TOKEN, "") ?: "",
            autoCheckOnLaunch = prefs.getBoolean(KEY_AUTO_CHECK, true),
            lastCheckedAtMs = prefs.getLong(KEY_LAST_CHECK, 0L)
        )
    }

    fun saveConfig(context: Context, config: UpdateConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_REPO, config.repoInput.trim())
            .putString(KEY_BRANCH, config.cleanBranch)
            .putString(KEY_TOKEN, config.githubToken.trim())
            .putBoolean(KEY_AUTO_CHECK, config.autoCheckOnLaunch)
            .putLong(KEY_LAST_CHECK, config.lastCheckedAtMs)
            .apply()
    }

    /**
     * Accepts "owner/repo", "https://github.com/owner/repo", ".git" suffixes,
     * or raw.githubusercontent.com links and returns "owner/repo".
     */
    fun normalizeGitHubRepo(rawInput: String): String? {
        val trimmed = rawInput.trim()
            .removeSuffix("/")
            .removeSuffix(".git")
        if (trimmed.isEmpty()) return null

        val cleanedPath = when {
            trimmed.startsWith("https://github.com/", ignoreCase = true) ->
                trimmed.substringAfter("github.com/", "")
            trimmed.startsWith("http://github.com/", ignoreCase = true) ->
                trimmed.substringAfter("github.com/", "")
            trimmed.startsWith("github.com/", ignoreCase = true) ->
                trimmed.substringAfter("github.com/", "")
            trimmed.startsWith("https://raw.githubusercontent.com/", ignoreCase = true) ->
                trimmed.substringAfter("raw.githubusercontent.com/", "")
            else -> trimmed
        }

        val parts = cleanedPath.split("/").filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1]
        val validSegment = Regex("^[A-Za-z0-9._-]+$")
        if (!validSegment.matches(owner) || !validSegment.matches(repo)) return null
        return "$owner/$repo"
    }

    fun latestReleaseApiUrl(config: UpdateConfig): String? {
        val repo = config.normalizedRepo ?: return null
        return "https://api.github.com/repos/$repo/releases/latest"
    }

    fun apiVersionManifestUrl(config: UpdateConfig): String? {
        val repo = config.normalizedRepo ?: return null
        val branch = Uri.encode(config.cleanBranch)
        return "https://api.github.com/repos/$repo/contents/version.json?ref=$branch"
    }

    fun versionManifestUrl(config: UpdateConfig): String? {
        val repo = config.normalizedRepo ?: return null
        val branch = Uri.encode(config.cleanBranch)
        val cacheBust = System.currentTimeMillis()
        return "https://raw.githubusercontent.com/$repo/$branch/version.json?t=$cacheBust"
    }

    fun resolveApkUrl(config: UpdateConfig, rawApkUrl: String): String? {
        val clean = rawApkUrl.trim()
        if (clean.isEmpty()) return null
        // Convert GitHub web "blob" URLs to direct raw URLs automatically.
        val blobRegex = Regex("^https?://github\\.com/([^/]+/[^/]+)/blob/(.+)$", RegexOption.IGNORE_CASE)
        val blobMatch = blobRegex.matchEntire(clean)
        if (blobMatch != null) {
            return "https://raw.githubusercontent.com/${blobMatch.groupValues[1]}/${blobMatch.groupValues[2]}"
        }
        return if (clean.startsWith("https://", ignoreCase = true)) {
            clean
        } else if (clean.startsWith("http://", ignoreCase = true)) {
            null // Enforce HTTPS only
        } else {
            val repo = config.normalizedRepo ?: return null
            val branch = Uri.encode(config.cleanBranch)
            val relative = clean.removePrefix("/")
            "https://raw.githubusercontent.com/$repo/$branch/$relative"
        }
    }

    /**
     * Parses version name and build code from CrewBook release tags like:
     * "v3.7-b25", "v4.0-b26-a1b2c3d", "v4.0-build26".
     */
    fun parseTagVersion(tagName: String): Pair<String, Int>? {
        val clean = tagName.trim()
        if (clean.isEmpty()) return null
        val match = Regex("^v?([0-9]+(?:\\.[0-9]+)*)[-_](?:b|build)([0-9]+)(?:[-_].*)?$", RegexOption.IGNORE_CASE)
            .matchEntire(clean)
            ?: return null
        val versionName = match.groupValues[1]
        val versionCode = match.groupValues[2].toIntOrNull() ?: return null
        return if (versionCode > 0) versionName to versionCode else null
    }

    private fun stripInlineMarkdown(raw: String): String {
        return raw
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
            .trim()
    }

    /**
     * Converts GitHub Release markdown changelog bodies produced by release.yml into
     * structured sections (Highlights, New Features, Bug Fixes, Improvements & Maintenance).
     */
    fun parseMarkdownChangelogSections(markdown: String): List<ReleaseChangelogSection> {
        if (markdown.isBlank()) return emptyList()
        val sections = mutableListOf<ReleaseChangelogSection>()
        var currentTitle: String? = null
        var currentItems = mutableListOf<String>()

        fun flush() {
            val title = currentTitle
            if (!title.isNullOrBlank() && currentItems.isNotEmpty()) {
                sections += ReleaseChangelogSection(title = title, items = currentItems.toList())
            }
            currentItems = mutableListOf()
        }

        markdown.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("|") || line.startsWith("---")) return@forEach
            if (line.startsWith("**Full Changelog:**", ignoreCase = true) ||
                line.startsWith("Full Changelog:", ignoreCase = true) ||
                line.startsWith("**Downloads:**", ignoreCase = true)
            ) {
                flush()
                currentTitle = null
                return@forEach
            }
            if (line.startsWith("### ")) {
                flush()
                currentTitle = stripInlineMarkdown(line.removePrefix("### ").trim())
                return@forEach
            }
            if (line.startsWith("## ")) {
                flush()
                currentTitle = null
                return@forEach
            }
            if (currentTitle != null && (line.startsWith("- ") || line.startsWith("* "))) {
                val clean = stripInlineMarkdown(line.substring(2))
                if (clean.isNotEmpty()) currentItems += clean
            }
        }
        flush()
        return sections
    }

    fun parseVersionJson(
        body: String,
        sourceLabel: String = "Branch Manifest",
        releaseTag: String = "",
        assetApiUrl: String = "",
        changelogSections: List<ReleaseChangelogSection> = emptyList(),
        apkUrlOverride: String? = null
    ): Result<UpdateMetadata> {
        return try {
            val json = JSONObject(body)
            val versionCode = json.optInt("versionCode", -1)
            val versionName = json.optString("versionName", "").trim()
            val apkUrl = (apkUrlOverride ?: json.optString("apkUrl", "CrewBook.apk")).trim()
            val releaseNotes = json.optString("releaseNotes", "").trim()
            val publishedAt = json.optString("publishedAt", "").trim()
            val changesArray = json.optJSONArray("changes")
            val changes = buildList {
                if (changesArray != null) {
                    for (i in 0 until changesArray.length()) {
                        val item = changesArray.optString(i, "").trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            }
            if (versionCode <= 0 || versionName.isEmpty()) {
                return Result.failure(IllegalStateException("Invalid version.json format on GitHub."))
            }
            Result.success(
                UpdateMetadata(
                    versionCode = versionCode,
                    versionName = versionName,
                    apkUrl = apkUrl,
                    releaseNotes = releaseNotes,
                    publishedAt = publishedAt,
                    changes = changes,
                    sourceLabel = sourceLabel,
                    releaseTag = releaseTag,
                    assetApiUrl = assetApiUrl,
                    changelogSections = changelogSections
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Invalid version.json format on GitHub."))
        }
    }

    /**
     * Parses GitHub's `/releases/latest` JSON payload. Prefers `version.json` asset for exact
     * build numbers, falling back to `tag_name` (`v<name>-b<code>`). Requires an `.apk` asset.
     */
    fun parseReleaseJson(
        releaseJson: String,
        config: UpdateConfig,
        versionJsonFromAsset: String? = null
    ): Result<UpdateMetadata> {
        return try {
            val json = JSONObject(releaseJson)
            val tagName = json.optString("tag_name", "").trim()
            val publishedAt = json.optString("published_at", "").take(10).trim()
            val bodyMd = json.optString("body", "")
            val assets = json.optJSONArray("assets")
                ?: return Result.failure(IllegalStateException("Latest GitHub Release has no attached APK."))

            var apkBrowserUrl = ""
            var apkApiUrl = ""
            var exactMatchFound = false
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "").trim()
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                val isExact = name.equals("CrewBook.apk", ignoreCase = true)
                if (isExact || !exactMatchFound) {
                    apkBrowserUrl = asset.optString("browser_download_url", "").trim()
                    apkApiUrl = asset.optString("url", "").trim()
                    if (isExact) exactMatchFound = true
                }
            }

            if (apkBrowserUrl.isBlank() && apkApiUrl.isBlank()) {
                return Result.failure(IllegalStateException("Latest GitHub Release has no APK asset."))
            }

            val useApiAsset = config.githubToken.isNotBlank() && apkApiUrl.isNotBlank()
            val chosenApkUrl = if (useApiAsset) apkApiUrl else apkBrowserUrl.ifBlank { apkApiUrl }
            val sections = parseMarkdownChangelogSections(bodyMd)
            val flatBullets = sections.flatMap { s -> s.items }

            if (!versionJsonFromAsset.isNullOrBlank()) {
                val parsed = parseVersionJson(
                    body = versionJsonFromAsset,
                    sourceLabel = "GitHub Release",
                    releaseTag = tagName,
                    assetApiUrl = apkApiUrl,
                    changelogSections = sections,
                    apkUrlOverride = chosenApkUrl
                )
                if (parsed.isSuccess) {
                    val m = parsed.getOrThrow()
                    return Result.success(
                        m.copy(
                            publishedAt = m.publishedAt.ifBlank { publishedAt },
                            changes = m.changes.ifEmpty { flatBullets },
                            releaseNotes = m.releaseNotes.ifBlank { bodyMd.take(600).trim() }
                        )
                    )
                }
            }

            val tagVersion = parseTagVersion(tagName)
                ?: return Result.failure(IllegalStateException("Release tag \"$tagName\" missing version/build info."))

            Result.success(
                UpdateMetadata(
                    versionCode = tagVersion.second,
                    versionName = tagVersion.first,
                    apkUrl = chosenApkUrl,
                    releaseNotes = bodyMd.take(600).trim(),
                    publishedAt = publishedAt,
                    changes = flatBullets,
                    sourceLabel = "GitHub Release",
                    releaseTag = tagName,
                    assetApiUrl = apkApiUrl,
                    changelogSections = sections
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not parse GitHub Release metadata."))
        }
    }

    private fun withCacheBusterIfRawGitHub(urlString: String): String {
        return try {
            val host = URL(urlString).host.lowercase(Locale.US)
            if (host == "raw.githubusercontent.com" && !urlString.contains("t=")) {
                val sep = if (urlString.contains("?")) "&" else "?"
                "$urlString${sep}t=${System.currentTimeMillis()}"
            } else {
                urlString
            }
        } catch (_: Exception) {
            urlString
        }
    }

    suspend fun checkForUpdates(config: UpdateConfig): Result<UpdateMetadata> =
        withContext(Dispatchers.IO) {
            try {
                val releaseUrl = latestReleaseApiUrl(config)
                    ?: return@withContext Result.failure(
                        IllegalArgumentException("Enter a valid GitHub repository (e.g., username/CrewBook).")
                    )
                val apiUrl = apiVersionManifestUrl(config)!!
                val rawUrl = versionManifestUrl(config)!!

                withTimeout(MANIFEST_TOTAL_TIMEOUT_MS) {
                    // 1. Try GitHub Releases (Latest) first so CI-built APKs & categorized changelogs sync directly.
                    val relRes = fetchManifestJson(
                        urlString = releaseUrl,
                        token = config.githubToken,
                        acceptHeader = "application/vnd.github+json",
                        branch = config.cleanBranch
                    )
                    if (relRes.isSuccess) {
                        val relBody = relRes.getOrThrow()
                        val versionAssetBody = fetchReleaseVersionJsonAsset(relBody, config)
                        val parsedRelease = parseReleaseJson(relBody, config, versionAssetBody)
                        if (parsedRelease.isSuccess) {
                            return@withTimeout parsedRelease
                        }
                    } else if (relRes.exceptionOrNull()?.message?.contains("Access denied", ignoreCase = true) == true) {
                        // Only abort immediately on explicit auth errors if raw fallback would also fail.
                        val fallbackCheck = fetchManifestJson(
                            urlString = rawUrl,
                            token = config.githubToken,
                            acceptHeader = "*/*",
                            branch = config.cleanBranch
                        )
                        if (fallbackCheck.isFailure) {
                            return@withTimeout Result.failure(relRes.exceptionOrNull()!!)
                        }
                    }

                    // 2. Fallback to branch version.json (Contents API -> raw.githubusercontent.com)
                    val apiResult = fetchManifestJson(
                        urlString = apiUrl,
                        token = config.githubToken,
                        acceptHeader = "application/vnd.github.raw+json",
                        branch = config.cleanBranch
                    )
                    val body = if (apiResult.isSuccess) {
                        apiResult.getOrThrow()
                    } else {
                        val rawResult = fetchManifestJson(
                            urlString = rawUrl,
                            token = config.githubToken,
                            acceptHeader = "*/*",
                            branch = config.cleanBranch
                        )
                        if (rawResult.isSuccess) {
                            rawResult.getOrThrow()
                        } else {
                            val apiErr = apiResult.exceptionOrNull()
                            val rawErr = rawResult.exceptionOrNull()
                            val preferred = if (apiErr?.message?.contains("Access denied", ignoreCase = true) == true) {
                                apiErr
                            } else {
                                rawErr ?: apiErr
                            }
                            throw preferred ?: IllegalStateException("Could not reach GitHub.")
                        }
                    }
                    parseVersionJson(body, sourceLabel = "Branch (${config.cleanBranch})")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException(
                        e.message?.takeIf { it.isNotBlank() }
                            ?: "Could not reach GitHub. Check your internet connection."
                    )
                )
            }
        }

    private fun fetchReleaseVersionJsonAsset(releaseJson: String, config: UpdateConfig): String? {
        return try {
            val assets = JSONObject(releaseJson).optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                if (!asset.optString("name", "").equals("version.json", ignoreCase = true)) continue
                val apiUrl = asset.optString("url", "").trim()
                val browserUrl = asset.optString("browser_download_url", "").trim()
                val target = if (config.githubToken.isNotBlank() && apiUrl.isNotBlank()) apiUrl else browserUrl
                if (target.isBlank()) continue
                val accept = if (target == apiUrl && config.githubToken.isNotBlank()) "application/octet-stream" else "*/*"
                val res = fetchManifestJson(target, config.githubToken, accept, config.cleanBranch)
                if (res.isSuccess) return res.getOrThrow()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchManifestJson(
        urlString: String,
        token: String,
        acceptHeader: String,
        branch: String
    ): Result<String> {
        val conn = openHttpsConnection(
            urlString = urlString,
            token = token,
            noCache = true,
            acceptHeader = acceptHeader,
            connectTimeoutMs = MANIFEST_CONNECT_TIMEOUT_MS,
            readTimeoutMs = MANIFEST_READ_TIMEOUT_MS
        )
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return Result.failure(
                    IllegalStateException(
                        "version.json not found on branch \"$branch\". Push the repo update first, or add a token if the repo is private."
                    )
                )
            }
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                return Result.failure(
                    IllegalStateException("Access denied (HTTP $code). Add a valid GitHub token if this repo is private.")
                )
            }
            if (code !in 200..299) {
                return Result.failure(
                    IllegalStateException("GitHub returned HTTP $code while checking for updates.")
                )
            }
            Result.success(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        config: UpdateConfig,
        metadata: UpdateMetadata,
        apkUrl: String,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
        val partFile = File(updatesDir, UPDATE_PART_NAME)
        val finalFile = File(updatesDir, UPDATE_APK_NAME)
        if (partFile.exists()) partFile.delete()

        fun attemptStream(urlToFetch: String, useOctetStream: Boolean): Int {
            val freshUrl = withCacheBusterIfRawGitHub(urlToFetch)
            val conn = openHttpsConnection(
                urlString = freshUrl,
                token = config.githubToken,
                noCache = true,
                acceptHeader = if (useOctetStream) "application/octet-stream" else "*/*"
            )
            return try {
                val code = conn.responseCode
                if (code !in 200..299) return code
                val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    conn.contentLengthLong
                } else {
                    conn.contentLength.toLong()
                }
                var downloaded = 0L
                var lastEmitMs = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 120L) {
                                lastEmitMs = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, totalBytes)
                code
            } finally {
                conn.disconnect()
            }
        }

        try {
            val isApiAssetUrl = metadata.assetApiUrl.isNotBlank() && apkUrl == metadata.assetApiUrl
            var httpCode = attemptStream(apkUrl, useOctetStream = isApiAssetUrl)
            // Retry via GitHub API asset endpoint for private repos if browser_download_url was blocked.
            if (httpCode in listOf(401, 403, 404) &&
                config.githubToken.isNotBlank() &&
                metadata.assetApiUrl.isNotBlank() &&
                !isApiAssetUrl
            ) {
                if (partFile.exists()) partFile.delete()
                httpCode = attemptStream(metadata.assetApiUrl, useOctetStream = true)
            }
            if (httpCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Download failed (HTTP $httpCode). Verify CrewBook.apk is published on GitHub.")
                )
            }

            if (!partFile.exists() || partFile.length() < 10_000L) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Downloaded file is incomplete or invalid.")
                )
            }

            if (!isZipHeaderValid(partFile)) {
                val snippet = runCatching {
                    partFile.inputStream().use { input ->
                        val buf = ByteArray(64)
                        val count = input.read(buf)
                        if (count > 0) String(buf, 0, count, Charsets.UTF_8) else ""
                    }
                }.getOrDefault("")
                partFile.delete()
                val msg = if (snippet.contains("git-lfs.github.com", ignoreCase = true)) {
                    "CrewBook.apk is stored as a Git LFS pointer. Attach the binary APK directly to the GitHub Release."
                } else {
                    "Downloaded file is not a valid APK. Make sure CrewBook.apk is attached to the GitHub Release."
                }
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val archiveInfo = readArchivePackageInfo(context, partFile)
            if (archiveInfo != null) {
                if (archiveInfo.first != context.packageName) {
                    partFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException("APK package mismatch (${archiveInfo.first}). Update aborted for safety.")
                    )
                }
                if (archiveInfo.second in 1 until metadata.versionCode) {
                    partFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException(
                            "GitHub is still serving an older APK (Build ${archiveInfo.second} instead of ${metadata.versionCode}). Wait 1–2 minutes and try again."
                        )
                    )
                }
                if (archiveInfo.second in 1..currentVersionCode) {
                    partFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Downloaded APK (Build ${archiveInfo.second}) is not newer than installed Build $currentVersionCode. Aborted to prevent Android downgrade failure."
                        )
                    )
                }
            }

            // Pre-verify signing certificate so Android never shows a cryptic "App not installed" error.
            val installedSig = getInstalledSignatureSha256(context)
            val archiveSig = getArchiveSignatureSha256(context, partFile)
            if (installedSig != null && archiveSig != null && !installedSig.equals(archiveSig, ignoreCase = true)) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException(
                        "Signing key mismatch (installed ${formatShortFingerprint(installedSig)} vs update ${formatShortFingerprint(archiveSig)}). " +
                            "Save a Local Backup in More → App, uninstall once, then install v${metadata.versionName} from GitHub Releases."
                    )
                )
            }

            val usableBytes = partFile.parentFile?.usableSpace ?: Long.MAX_VALUE
            val minNeeded = maxOf(120L * 1024L * 1024L, partFile.length() * 3L)
            if (usableBytes < minNeeded) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Low storage space (${formatBytes(usableBytes)} free). Free at least ${formatBytes(minNeeded)} and try again.")
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            Result.success(finalFile)
        } catch (e: CancellationException) {
            if (partFile.exists()) partFile.delete()
            throw e
        } catch (e: Exception) {
            if (partFile.exists()) partFile.delete()
            Result.failure(
                IllegalStateException(
                    e.message?.takeIf { it.isNotBlank() } ?: "APK download failed."
                )
            )
        }
    }

    private fun openHttpsConnection(
        urlString: String,
        token: String,
        noCache: Boolean,
        acceptHeader: String = "*/*",
        connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = READ_TIMEOUT_MS
    ): HttpURLConnection {
        var currentUrl = urlString
        var redirects = 0
        while (redirects < MAX_REDIRECTS) {
            val url = URL(currentUrl)
            require(url.protocol.equals("https", ignoreCase = true)) {
                "Only HTTPS update URLs are allowed."
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("User-Agent", "CrewBook-Android/${BuildConfig.VERSION_NAME}")
                if (noCache) {
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("Pragma", "no-cache")
                    useCaches = false
                }
                val cleanToken = token.trim()
                // Never forward GitHub tokens to third-party/CDN redirect targets.
                if (cleanToken.isNotEmpty() && url.host.lowercase(Locale.US) in GITHUB_AUTH_HOSTS) {
                    setRequestProperty("Authorization", "Bearer $cleanToken")
                }
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header.")
                }
                currentUrl = URL(url, location).toString()
                redirects++
                continue
            }
            return conn
        }
        throw IllegalStateException("Too many redirects while contacting update server.")
    }

    private fun isZipHeaderValid(file: File): Boolean {
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() && // P
                    header[1] == 0x4B.toByte() && // K
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun readArchivePackageInfo(context: Context, apkFile: File): Pair<String, Int>? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            if (info == null) return null
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                info.versionCode
            }
            info.packageName to vCode
        } catch (_: Exception) {
            null
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun getInstalledSignatureSha256(context: Context): String? = try {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNATURES
            )
        }
        extractSha256FromPackageInfo(pkgInfo)
    } catch (_: Exception) {
        null
    }

    @Suppress("DEPRECATION")
    fun getArchiveSignatureSha256(context: Context, apkFile: File): String? = try {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            context.packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNATURES
            )
        }
        if (pkgInfo != null) extractSha256FromPackageInfo(pkgInfo) else null
    } catch (_: Exception) {
        null
    }

    @Suppress("DEPRECATION")
    private fun extractSignatureBytes(info: android.content.pm.PackageInfo): ByteArray? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                val list = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                list?.firstOrNull()?.toByteArray()
            }
        } else {
            info.signatures?.firstOrNull()?.toByteArray()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSha256FromPackageInfo(info: android.content.pm.PackageInfo): String? {
        val sigBytes = extractSignatureBytes(info) ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(sigBytes)
        return digest.joinToString("") { "%02X".format(it) }
    }

    @Suppress("DEPRECATION")
    fun getInstalledSignatureSha1(context: Context): String? = try {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNATURES
            )
        }
        val sigBytes = extractSignatureBytes(pkgInfo) ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(sigBytes)
        digest.joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
        null
    }

    fun formatShortFingerprint(sha256Hex: String?): String {
        if (sha256Hex.isNullOrBlank()) return "Unknown"
        val clean = sha256Hex.replace(":", "").uppercase(Locale.US)
        return if (clean.length >= 8) "${clean.take(4)}:${clean.substring(4, 8)}" else clean
    }

    fun getInstalledShortKeyFingerprint(context: Context): String =
        formatShortFingerprint(getInstalledSignatureSha256(context))

    fun launchInstaller(context: Context, apkFile: File): Result<Unit> {
        return try {
            val installedSig = getInstalledSignatureSha256(context)
            val archiveSig = getArchiveSignatureSha256(context, apkFile)
            if (installedSig != null && archiveSig != null && !installedSig.equals(archiveSig, ignoreCase = true)) {
                return Result.failure(
                    IllegalStateException(
                        "Signing key mismatch (${formatShortFingerprint(installedSig)} vs ${formatShortFingerprint(archiveSig)}). Back up locally first, uninstall once, then install the APK from GitHub Releases."
                    )
                )
            }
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
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    e.message?.takeIf { it.isNotBlank() } ?: "Unable to launch package installer."
                )
            )
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatTimestamp(ms: Long): String {
        if (ms <= 0L) return "Never"
        return SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(ms))
    }
}

class AppUpdaterController(
    private val appContext: Context,
    private val scope: CoroutineScope
) {
    private val _config = MutableStateFlow(AppUpdater.loadConfig(appContext))
    val config: StateFlow<UpdateConfig> = _config.asStateFlow()

    private val _state = MutableStateFlow<UpdateState>(
        if (_config.value.isConfigured) UpdateState.Idle else UpdateState.NotConfigured
    )
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _showDialog = MutableStateFlow(false)
    val showDialog: StateFlow<Boolean> = _showDialog.asStateFlow()

    private var activeJob: Job? = null

    fun saveConfig(
        repoInput: String,
        branch: String,
        githubToken: String,
        autoCheckOnLaunch: Boolean,
        checkAfterSave: Boolean = false
    ) {
        val previous = _config.value
        val updated = previous.copy(
            repoInput = repoInput.trim(),
            branch = branch.trim().ifBlank { "main" },
            githubToken = githubToken.trim(),
            autoCheckOnLaunch = autoCheckOnLaunch
        )
        AppUpdater.saveConfig(appContext, updated)
        _config.value = updated
        if (!updated.isConfigured) {
            activeJob?.cancel()
            activeJob = null
            _state.value = UpdateState.NotConfigured
            return
        }
        val turnedAutoCheckOn = autoCheckOnLaunch && !previous.autoCheckOnLaunch
        if (checkAfterSave) {
            checkForUpdates(manual = true)
        } else if (turnedAutoCheckOn) {
            checkForUpdates(manual = false)
        } else if (_state.value is UpdateState.NotConfigured) {
            _state.value = UpdateState.Idle
        }
    }

    fun resetToDefaultRepo(checkAfterReset: Boolean = false) {
        val current = _config.value
        saveConfig(
            repoInput = AppUpdater.DEFAULT_GITHUB_REPO,
            branch = AppUpdater.DEFAULT_GITHUB_BRANCH,
            githubToken = current.githubToken,
            autoCheckOnLaunch = current.autoCheckOnLaunch,
            checkAfterSave = checkAfterReset
        )
    }

    fun autoCheckIfEnabled() {
        val cfg = _config.value
        if (cfg.isConfigured && cfg.autoCheckOnLaunch) {
            checkForUpdates(manual = false)
        }
    }

    fun cancelCheck() {
        if (_state.value is UpdateState.Checking) {
            activeJob?.cancel()
            activeJob = null
            _state.value = if (_config.value.isConfigured) UpdateState.Idle else UpdateState.NotConfigured
        }
    }

    fun checkForUpdates(manual: Boolean) {
        val cfg = _config.value
        if (!cfg.isConfigured) {
            _state.value = if (manual) {
                UpdateState.Error("Enter your GitHub repository (username/repo) first.", manual = true)
            } else {
                UpdateState.NotConfigured
            }
            return
        }
        if (_state.value is UpdateState.Downloading) return
        if (!manual && _state.value is UpdateState.Checking) return

        activeJob?.cancel()
        activeJob = scope.launch {
            _state.value = UpdateState.Checking(manual = manual)
            try {
                val result = AppUpdater.checkForUpdates(cfg)
                val nowMs = System.currentTimeMillis()
                val stampedCfg = _config.value.copy(lastCheckedAtMs = nowMs)
                AppUpdater.saveConfig(appContext, stampedCfg)
                _config.value = stampedCfg

                result.fold(
                    onSuccess = { metadata ->
                        if (metadata.versionCode > AppUpdater.currentVersionCode) {
                            val resolvedUrl = AppUpdater.resolveApkUrl(stampedCfg, metadata.apkUrl)
                            if (resolvedUrl == null) {
                                _state.value = UpdateState.Error(
                                    "Release has an invalid APK download URL.",
                                    manual = manual
                                )
                            } else {
                                _state.value = UpdateState.UpdateAvailable(metadata, resolvedUrl)
                                _showDialog.value = true
                            }
                        } else {
                            _state.value = UpdateState.UpToDate(
                                currentVersionName = AppUpdater.currentVersionName,
                                currentVersionCode = AppUpdater.currentVersionCode,
                                checkedAtMs = nowMs,
                                sourceLabel = metadata.sourceLabel
                            )
                        }
                    },
                    onFailure = { err ->
                        _state.value = UpdateState.Error(
                            message = err.message ?: "Failed to check for updates.",
                            manual = manual
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UpdateState.Error(
                    message = e.message?.takeIf { it.isNotBlank() } ?: "Failed to check for updates.",
                    manual = manual
                )
            }
        }
    }

    fun startDownload() {
        val current = _state.value as? UpdateState.UpdateAvailable ?: return
        val cfg = _config.value
        activeJob?.cancel()
        activeJob = scope.launch {
            _state.value = UpdateState.Downloading(current.metadata, 0L, -1L)
            val res = AppUpdater.downloadUpdateApk(
                context = appContext,
                config = cfg,
                metadata = current.metadata,
                apkUrl = current.resolvedApkUrl,
                onProgress = { downloaded, total ->
                    _state.value = UpdateState.Downloading(current.metadata, downloaded, total)
                }
            )
            res.fold(
                onSuccess = { file ->
                    val needsPerm = !AppUpdater.canInstallPackages(appContext)
                    _state.value = UpdateState.ReadyToInstall(
                        metadata = current.metadata,
                        apkFile = file,
                        needsInstallPermission = needsPerm
                    )
                    _showDialog.value = true
                    if (!needsPerm) {
                        AppUpdater.launchInstaller(appContext, file)
                    }
                },
                onFailure = { err ->
                    _state.value = UpdateState.Error(
                        message = err.message ?: "Failed to download update.",
                        manual = true
                    )
                }
            )
        }
    }

    fun cancelDownload() {
        activeJob?.cancel()
        activeJob = null
        _state.value = UpdateState.Idle
        _showDialog.value = false
    }

    fun installOrGrantPermission(activityContext: Context) {
        val ready = _state.value as? UpdateState.ReadyToInstall ?: return
        if (!AppUpdater.canInstallPackages(activityContext)) {
            _state.value = ready.copy(needsInstallPermission = true)
            AppUpdater.openUnknownAppsSettings(activityContext)
        } else {
            _state.value = ready.copy(needsInstallPermission = false)
            val res = AppUpdater.launchInstaller(activityContext, ready.apkFile)
            res.onFailure { err ->
                _state.value = UpdateState.Error(
                    message = err.message ?: "Unable to start installer.",
                    manual = true
                )
            }
        }
    }

    fun refreshInstallPermission() {
        val ready = _state.value as? UpdateState.ReadyToInstall ?: return
        val needsPerm = !AppUpdater.canInstallPackages(appContext)
        if (ready.needsInstallPermission != needsPerm) {
            _state.value = ready.copy(needsInstallPermission = needsPerm)
        }
    }

    fun reopenDialog() {
        if (_state.value is UpdateState.UpdateAvailable ||
            _state.value is UpdateState.Downloading ||
            _state.value is UpdateState.ReadyToInstall
        ) {
            _showDialog.value = true
        }
    }

    fun dismissDialog() {
        if (_state.value !is UpdateState.Downloading) {
            _showDialog.value = false
        }
    }
}
