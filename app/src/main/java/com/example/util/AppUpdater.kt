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
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UpdateConfig(
    val repoInput: String = "",
    val branch: String = "main",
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

data class UpdateMetadata(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val publishedAt: String,
    val changes: List<String> = emptyList()
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object NotConfigured : UpdateState
    data class Checking(val manual: Boolean) : UpdateState
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val checkedAtMs: Long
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
        return UpdateConfig(
            repoInput = prefs.getString(KEY_REPO, "") ?: "",
            branch = prefs.getString(KEY_BRANCH, "main")?.ifBlank { "main" } ?: "main",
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

    fun versionManifestUrl(config: UpdateConfig): String? {
        val repo = config.normalizedRepo ?: return null
        val branch = Uri.encode(config.cleanBranch)
        val cacheBust = System.currentTimeMillis()
        return "https://raw.githubusercontent.com/$repo/$branch/version.json?t=$cacheBust"
    }

    fun resolveApkUrl(config: UpdateConfig, rawApkUrl: String): String? {
        val clean = rawApkUrl.trim()
        if (clean.isEmpty()) return null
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

    suspend fun checkForUpdates(config: UpdateConfig): Result<UpdateMetadata> =
        withContext(Dispatchers.IO) {
            try {
                val manifestUrl = versionManifestUrl(config)
                    ?: return@withContext Result.failure(
                        IllegalArgumentException("Enter a valid GitHub repository (e.g., username/CrewBook).")
                    )
                val conn = openHttpsConnection(
                    urlString = manifestUrl,
                    token = config.githubToken,
                    noCache = true
                )
                try {
                    val code = conn.responseCode
                    if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                "version.json not found on branch \"${config.cleanBranch}\". Push the repo update first, or add a token if the repo is private."
                            )
                        )
                    }
                    if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                        return@withContext Result.failure(
                            IllegalStateException("Access denied (HTTP $code). Add a valid GitHub token if this repo is private.")
                        )
                    }
                    if (code !in 200..299) {
                        return@withContext Result.failure(
                            IllegalStateException("GitHub returned HTTP $code while checking for updates.")
                        )
                    }
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(body)
                    val versionCode = json.optInt("versionCode", -1)
                    val versionName = json.optString("versionName", "").trim()
                    val apkUrl = json.optString("apkUrl", "CrewBook.apk").trim()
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
                        return@withContext Result.failure(
                            IllegalStateException("Invalid version.json format on GitHub.")
                        )
                    }
                    Result.success(
                        UpdateMetadata(
                            versionCode = versionCode,
                            versionName = versionName,
                            apkUrl = apkUrl,
                            releaseNotes = releaseNotes,
                            publishedAt = publishedAt,
                            changes = changes
                        )
                    )
                } finally {
                    conn.disconnect()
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

        try {
            val conn = openHttpsConnection(
                urlString = apkUrl,
                token = config.githubToken,
                noCache = false
            )
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("Download failed (HTTP $code). Verify CrewBook.apk is pushed to GitHub.")
                    )
                }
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
            } finally {
                conn.disconnect()
            }

            if (!partFile.exists() || partFile.length() < 10_000L) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Downloaded file is incomplete or invalid.")
                )
            }

            if (!isZipHeaderValid(partFile)) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Downloaded file is not a valid APK. Make sure CrewBook.apk is committed directly on GitHub.")
                )
            }

            val archivePkg = readArchivePackageName(context, partFile)
            if (archivePkg != null && archivePkg != context.packageName) {
                partFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("APK package mismatch ($archivePkg). Update aborted for safety.")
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
        noCache: Boolean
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
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "*/*")
                setRequestProperty("User-Agent", "CrewBook-Android/${BuildConfig.VERSION_NAME}")
                if (noCache) {
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("Pragma", "no-cache")
                    useCaches = false
                }
                val cleanToken = token.trim()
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
    private fun readArchivePackageName(context: Context, apkFile: File): String? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            info?.packageName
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

    fun launchInstaller(context: Context, apkFile: File): Result<Unit> {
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
        val updated = _config.value.copy(
            repoInput = repoInput.trim(),
            branch = branch.trim().ifBlank { "main" },
            githubToken = githubToken.trim(),
            autoCheckOnLaunch = autoCheckOnLaunch
        )
        AppUpdater.saveConfig(appContext, updated)
        _config.value = updated
        if (!updated.isConfigured) {
            _state.value = UpdateState.NotConfigured
            return
        }
        if (checkAfterSave) {
            checkForUpdates(manual = true)
        } else if (_state.value is UpdateState.NotConfigured) {
            _state.value = UpdateState.Idle
        }
    }

    fun autoCheckIfEnabled() {
        val cfg = _config.value
        if (cfg.isConfigured && cfg.autoCheckOnLaunch) {
            checkForUpdates(manual = false)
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
        if (_state.value is UpdateState.Checking || _state.value is UpdateState.Downloading) return

        activeJob?.cancel()
        activeJob = scope.launch {
            _state.value = UpdateState.Checking(manual = manual)
            val result = AppUpdater.checkForUpdates(cfg)
            val nowMs = System.currentTimeMillis()
            val stampedCfg = cfg.copy(lastCheckedAtMs = nowMs)
            AppUpdater.saveConfig(appContext, stampedCfg)
            _config.value = stampedCfg

            result.fold(
                onSuccess = { metadata ->
                    if (metadata.versionCode > AppUpdater.currentVersionCode) {
                        val resolvedUrl = AppUpdater.resolveApkUrl(stampedCfg, metadata.apkUrl)
                        if (resolvedUrl == null) {
                            _state.value = UpdateState.Error(
                                "version.json has an invalid APK download URL.",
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
                            checkedAtMs = nowMs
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
