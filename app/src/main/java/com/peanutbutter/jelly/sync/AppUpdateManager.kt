package com.peanutbutter.jelly.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val buildNumber: Int?,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
)

sealed class AppUpdateState {
    data object Idle : AppUpdateState()
    data object Checking : AppUpdateState()
    data object UpToDate : AppUpdateState()
    data class Available(val release: GitHubReleaseInfo) : AppUpdateState()
    data class Downloading(val release: GitHubReleaseInfo, val progress: Float) : AppUpdateState()
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFile: File) : AppUpdateState()
    data class Error(val message: String) : AppUpdateState()
}

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

class AppUpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    fun checkForUpdates(silent: Boolean) {
        if (_state.value is AppUpdateState.Checking || _state.value is AppUpdateState.Downloading) return
        if (!silent) {
            _state.value = AppUpdateState.Checking
        }

        scope.launch {
            try {
                val release = withContext(Dispatchers.IO) { fetchLatestRelease() }
                if (release == null) {
                    _state.value = if (silent) AppUpdateState.Idle else AppUpdateState.UpToDate
                    return@launch
                }

                val pkgInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                val installedVersion = pkgInfo.versionName ?: "1.0.0"
                val installedBuild = PackageInfoCompat.getLongVersionCode(pkgInfo).toInt()

                if (isRemoteNewer(release.versionName, release.buildNumber, installedVersion, installedBuild)) {
                    _state.value = AppUpdateState.Available(release)
                } else {
                    _state.value = if (silent) AppUpdateState.Idle else AppUpdateState.UpToDate
                }
            } catch (e: Exception) {
                _state.value = if (silent) {
                    AppUpdateState.Idle
                } else {
                    AppUpdateState.Error(e.localizedMessage ?: "Failed to check for updates")
                }
            }
        }
    }

    fun downloadAndInstall(context: Context, release: GitHubReleaseInfo) {
        if (_state.value is AppUpdateState.Downloading) return
        _state.value = AppUpdateState.Downloading(release, 0f)

        scope.launch {
            try {
                val apkFile = withContext(Dispatchers.IO) {
                    val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                    updatesDir.listFiles()?.forEach { old ->
                        if (old.name != release.apkName) old.delete()
                    }
                    val target = File(updatesDir, release.apkName)
                    val req = Request.Builder()
                        .url(release.apkUrl)
                        .header("User-Agent", "JellyAndroid")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            error("Download failed (HTTP ${resp.code})")
                        }
                        val body = resp.body ?: error("Empty download body")
                        val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                        var downloaded = 0L
                        body.byteStream().use { input ->
                            FileOutputStream(target).use { output ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    if (totalBytes > 0) {
                                        val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                        _state.value = AppUpdateState.Downloading(release, pct)
                                    }
                                }
                            }
                        }
                    }
                    target
                }

                _state.value = AppUpdateState.ReadyToInstall(release, apkFile)
                launchInstaller(context, apkFile)
            } catch (e: Exception) {
                _state.value = AppUpdateState.Error(e.localizedMessage ?: "Download failed")
            }
        }
    }

    fun launchInstaller(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            _state.value = AppUpdateState.Error("Downloaded APK file missing")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    private fun fetchLatestRelease(): GitHubReleaseInfo? {
        val req = Request.Builder()
            .url(LATEST_RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "JellyAndroid")
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) error("GitHub returned HTTP ${resp.code}")
            val body = resp.body?.string() ?: return null
            val dto = json.decodeFromString<GitHubReleaseDto>(body)
            if (dto.draft || dto.prerelease) return null

            val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: return null

            val (versionName, buildNumber) = parseTag(dto.tagName)
            return GitHubReleaseInfo(
                tagName = dto.tagName,
                versionName = versionName,
                buildNumber = buildNumber,
                notes = dto.body?.trim().orEmpty(),
                apkUrl = apkAsset.browserDownloadUrl,
                apkName = apkAsset.name,
                apkSizeBytes = apkAsset.size,
                htmlUrl = dto.htmlUrl,
            )
        }
    }

    companion object {
        private const val LATEST_RELEASE_API_URL =
            "https://api.github.com/repos/rghapro/JellyAndroid/releases/latest"

        internal fun parseTag(rawTag: String): Pair<String, Int?> {
            val cleaned = rawTag.trim().removePrefix("v").removePrefix("V")
            val match = Regex("""^(\d+(?:\.\d+)*)(?:-b(\d+))?""").find(cleaned)
            val version = match?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: cleaned
            val build = match?.groupValues?.getOrNull(2)?.takeIf { it.isNotEmpty() }?.toIntOrNull()
            return version to build
        }

        internal fun isRemoteNewer(
            remoteVersion: String,
            remoteBuild: Int?,
            installedVersion: String,
            installedBuild: Int,
        ): Boolean {
            val remoteParts = remoteVersion.split(".").map { it.toIntOrNull() ?: 0 }
            val localParts = installedVersion.split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r != l) return r > l
            }
            if (remoteBuild != null) {
                return remoteBuild > installedBuild
            }
            return false
        }
    }
}
