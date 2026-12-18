package com.peanutbutter.jelly.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.peanutbutter.jelly.chartkit.JellySetlistBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

@Serializable
data class JellyCloudSetlistIndexEntry(
    val setlistId: String,
    val setlistName: String,
    val songCount: Int = 0,
    val chartedSongCount: Int = 0,
    val fileName: String,
    val scheduledDate: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class JellyCloudIndex(
    val schemaVersion: Int = 1,
    val setlists: List<JellyCloudSetlistIndexEntry> = emptyList(),
)

@Serializable
data class JellyCloudPracticeBundleEntry(
    val id: String,
    val fileName: String,
    val displayName: String,
    val sizeBytes: Long? = null,
    val gdriveFileId: String? = null,
)

@Serializable
private data class CloudIndexCacheSnapshot(
    val setlists: List<JellyCloudSetlistIndexEntry> = emptyList(),
    val practiceBundles: List<JellyCloudPracticeBundleEntry> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
    val lastManifestSignature: String? = null,
)

@Serializable
private data class GDriveFileEntry(
    val id: String,
    val name: String,
    val modifiedTime: String? = null,
    val size: Long? = null,
)

@Serializable
private data class GDriveManifest(
    val folderId: String,
    val folderName: String = "Google Drive",
    val jellyRootId: String = "",
    val indexFileId: String? = null,
    val indexModifiedTime: String? = null,
    val setlists: Map<String, GDriveFileEntry> = emptyMap(),
    val charts: Map<String, GDriveFileEntry> = emptyMap(),
    val practice: Map<String, GDriveFileEntry> = emptyMap(),
)

@Serializable
private data class GDriveErrorPayload(
    val error: String? = null,
)

class CloudFolderSyncManager(context: Context) {
    companion object {
        const val GDRIVE_PROXY_BASE_URL = "https://jelly-gdrive-proxy.rghapro.workers.dev"
        private val DRIVE_ID_REGEX = Regex("^[A-Za-z0-9_-]{10,128}$")
        private val FOLDERS_PATH_REGEX = Regex("/folders/([A-Za-z0-9_-]{10,128})")

        fun extractGoogleDriveFolderId(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (DRIVE_ID_REGEX.matches(trimmed)) return trimmed

            runCatching {
                val uri = Uri.parse(trimmed)
                val folderParam = uri.getQueryParameter("folder")
                if (!folderParam.isNullOrBlank()) {
                    if (DRIVE_ID_REGEX.matches(folderParam)) return folderParam
                    extractGoogleDriveFolderId(folderParam)?.let { return it }
                }
                val idParam = uri.getQueryParameter("id")
                if (!idParam.isNullOrBlank() && DRIVE_ID_REGEX.matches(idParam)) {
                    return idParam
                }
            }

            val match = FOLDERS_PATH_REGEX.find(trimmed)
            if (match != null) {
                return match.groupValues[1]
            }
            return null
        }

        private fun buildJoinUrl(folderId: String, folderName: String?): String {
            val encodedId = URLEncoder.encode(folderId, "UTF-8")
            val cleanName = folderName?.trim().orEmpty()
            return if (cleanName.isNotEmpty()) {
                val encodedName = URLEncoder.encode(cleanName, "UTF-8")
                "$GDRIVE_PROXY_BASE_URL/join?folder=$encodedId&name=$encodedName"
            } else {
                "$GDRIVE_PROXY_BASE_URL/join?folder=$encodedId"
            }
        }

        private fun normalizedMatchKey(raw: String): String =
            raw.lowercase().filter { it.isLetterOrDigit() }

        private val TITLE_ISO_DATE_REGEX = Regex("\\b(20\\d{2})[./-](\\d{1,2})[./-](\\d{1,2})\\b")
        private val TITLE_US_DATE_REGEX = Regex("\\b(\\d{1,2})[./-](\\d{1,2})[./-](\\d{2,4})\\b")

        fun parseIsoDateMillis(iso: String?): Long? {
            if (iso.isNullOrBlank()) return null
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSSX",
                "yyyy-MM-dd'T'HH:mm:ssX",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd",
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.parse(iso)?.time
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return null
        }

        private fun parseDateFromTitleMillis(title: String): Long? {
            val cal = Calendar.getInstance()
            TITLE_ISO_DATE_REGEX.find(title)?.let { m ->
                val year = m.groupValues[1].toIntOrNull()
                val month = m.groupValues[2].toIntOrNull()
                val day = m.groupValues[3].toIntOrNull()
                if (year != null && month in 1..12 && day in 1..31) {
                    cal.set(year, month!! - 1, day!!, 12, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    return cal.timeInMillis
                }
            }
            TITLE_US_DATE_REGEX.find(title)?.let { m ->
                val month = m.groupValues[1].toIntOrNull()
                val day = m.groupValues[2].toIntOrNull()
                val rawYear = m.groupValues[3].toIntOrNull()
                if (month in 1..12 && day in 1..31 && rawYear != null) {
                    val year = if (rawYear < 100) 2000 + rawYear else rawYear
                    cal.set(year, month!! - 1, day!!, 12, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    return cal.timeInMillis
                }
            }
            return null
        }

        fun effectiveSetlistDateMillis(
            scheduledDateIso: String?,
            setlistName: String,
            fallbackMillis: Long,
        ): Long {
            parseIsoDateMillis(scheduledDateIso)?.let { return it }
            parseDateFromTitleMillis(setlistName)?.let { return it }
            return fallbackMillis
        }

        fun startOfTodayMillis(): Long {
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }

        fun isUpcoming(effectiveMillis: Long): Boolean = effectiveMillis >= startOfTodayMillis()
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("jelly_cloud_prefs", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _isLinked = MutableStateFlow(false)
    val isLinked: StateFlow<Boolean> = _isLinked.asStateFlow()

    private val _folderName = MutableStateFlow("")
    val folderName: StateFlow<String> = _folderName.asStateFlow()

    private val _isGoogleDriveLinked = MutableStateFlow(false)
    val isGoogleDriveLinked: StateFlow<Boolean> = _isGoogleDriveLinked.asStateFlow()

    private val _googleDriveJoinUrl = MutableStateFlow<String?>(null)
    val googleDriveJoinUrl: StateFlow<String?> = _googleDriveJoinUrl.asStateFlow()

    private val _cloudSetlists = MutableStateFlow<List<JellyCloudSetlistIndexEntry>>(emptyList())
    val cloudSetlists: StateFlow<List<JellyCloudSetlistIndexEntry>> = _cloudSetlists.asStateFlow()

    private val _cloudPracticeBundles = MutableStateFlow<List<JellyCloudPracticeBundleEntry>>(emptyList())
    val cloudPracticeBundles: StateFlow<List<JellyCloudPracticeBundleEntry>> = _cloudPracticeBundles.asStateFlow()

    private val _downloadingPracticeId = MutableStateFlow<String?>(null)
    val downloadingPracticeId: StateFlow<String?> = _downloadingPracticeId.asStateFlow()

    private val _practiceDownloadProgress = MutableStateFlow<Float?>(null)
    val practiceDownloadProgress: StateFlow<Float?> = _practiceDownloadProgress.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var cachedManifest: GDriveManifest? = null
    private var lastSyncedAtMs: Long = 0L
    private var lastSessionSyncAtMs: Long = 0L
    private var lastManifestSignature: String? = null

    private val cloudCacheDir: File by lazy { File(appContext.filesDir, "JellyCloudCache") }
    private val cloudIndexCacheFile: File by lazy { File(cloudCacheDir, "cloud_index_cache.json") }
    private val cachedBundlesDir: File by lazy { File(cloudCacheDir, "bundles") }

    init {
        val linkMode = prefs.getString("link_mode", null)
        val gdriveId = prefs.getString("gdrive_folder_id", null)
        val savedUri = prefs.getString("tree_uri", null)
        val savedName = prefs.getString("folder_name", "") ?: ""

        if (linkMode == "googleDrive" && !gdriveId.isNullOrEmpty()) {
            val resolvedName = savedName.ifBlank { "Google Drive" }
            _isLinked.value = true
            _isGoogleDriveLinked.value = true
            _folderName.value = resolvedName
            _googleDriveJoinUrl.value = buildJoinUrl(gdriveId, resolvedName)
        } else if (!savedUri.isNullOrEmpty()) {
            _isLinked.value = true
            _isGoogleDriveLinked.value = false
            _folderName.value = savedName.ifBlank { "Cloud Folder" }
            _googleDriveJoinUrl.value = null
        }
        if (_isLinked.value) {
            loadCloudCache()
        }
    }

    private fun loadCloudCache() {
        if (!cloudIndexCacheFile.exists()) return
        runCatching {
            val snapshot = json.decodeFromString<CloudIndexCacheSnapshot>(cloudIndexCacheFile.readText(Charsets.UTF_8))
            _cloudSetlists.value = snapshot.setlists
            _cloudPracticeBundles.value = snapshot.practiceBundles
            lastSyncedAtMs = snapshot.lastSyncedAtMs
            lastManifestSignature = snapshot.lastManifestSignature
        }
    }

    private fun saveCloudCache() {
        runCatching {
            cloudCacheDir.mkdirs()
            val snapshot = CloudIndexCacheSnapshot(
                setlists = _cloudSetlists.value,
                practiceBundles = _cloudPracticeBundles.value,
                lastSyncedAtMs = lastSyncedAtMs,
                lastManifestSignature = lastManifestSignature,
            )
            cloudIndexCacheFile.writeText(json.encodeToString(snapshot), Charsets.UTF_8)
        }
    }

    private fun clearCloudCache() {
        runCatching { cloudCacheDir.deleteRecursively() }
    }

    private fun saveCachedBundle(bundle: JellySetlistBundle) {
        runCatching {
            cachedBundlesDir.mkdirs()
            File(cachedBundlesDir, "${bundle.setlistId}.jellyset")
                .writeText(json.encodeToString(bundle), Charsets.UTF_8)
        }
    }

    private fun loadCachedBundle(setlistId: String): JellySetlistBundle? {
        val file = File(cachedBundlesDir, "$setlistId.jellyset")
        if (!file.exists()) return null
        return runCatching { json.decodeFromString<JellySetlistBundle>(file.readText(Charsets.UTF_8)) }.getOrNull()
    }

    fun linkFolder(uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val doc = DocumentFile.fromTreeUri(appContext, uri)
        val name = doc?.name ?: "Cloud Folder"
        prefs.edit()
            .putString("link_mode", "saf")
            .remove("gdrive_folder_id")
            .putString("tree_uri", uri.toString())
            .putString("folder_name", name)
            .apply()
        cachedManifest = null
        lastSyncedAtMs = 0L
        lastSessionSyncAtMs = 0L
        lastManifestSignature = null
        clearCloudCache()
        _isLinked.value = true
        _isGoogleDriveLinked.value = false
        _googleDriveJoinUrl.value = null
        _folderName.value = name
        _lastError.value = null
    }

    fun linkGoogleDriveFolder(input: String, displayName: String? = null): Boolean {
        val folderId = extractGoogleDriveFolderId(input)
        if (folderId == null) {
            _lastError.value = "Could not find a valid Google Drive folder ID in that link."
            return false
        }
        val cleanName = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "Google Drive"
        prefs.edit()
            .putString("link_mode", "googleDrive")
            .putString("gdrive_folder_id", folderId)
            .remove("tree_uri")
            .putString("folder_name", cleanName)
            .apply()
        cachedManifest = null
        lastSyncedAtMs = 0L
        lastSessionSyncAtMs = 0L
        lastManifestSignature = null
        clearCloudCache()
        _isLinked.value = true
        _isGoogleDriveLinked.value = true
        _folderName.value = cleanName
        _googleDriveJoinUrl.value = buildJoinUrl(folderId, cleanName)
        _cloudSetlists.value = emptyList()
        _cloudPracticeBundles.value = emptyList()
        _lastError.value = null
        return true
    }

    fun unlinkFolder() {
        prefs.edit()
            .remove("link_mode")
            .remove("gdrive_folder_id")
            .remove("tree_uri")
            .remove("folder_name")
            .apply()
        cachedManifest = null
        lastSyncedAtMs = 0L
        lastSessionSyncAtMs = 0L
        lastManifestSignature = null
        clearCloudCache()
        _isLinked.value = false
        _isGoogleDriveLinked.value = false
        _googleDriveJoinUrl.value = null
        _folderName.value = ""
        _cloudSetlists.value = emptyList()
        _cloudPracticeBundles.value = emptyList()
        _downloadingPracticeId.value = null
        _practiceDownloadProgress.value = null
        _lastError.value = null
    }

    fun matchingPracticeBundle(entry: JellyCloudSetlistIndexEntry): JellyCloudPracticeBundleEntry? {
        val bundles = _cloudPracticeBundles.value
        if (bundles.isEmpty()) return null
        val idLower = entry.setlistId.lowercase()
        val fileStemLower = entry.fileName.substringBeforeLast('.').lowercase()
        val normName = normalizedMatchKey(entry.setlistName)

        bundles.firstOrNull {
            it.fileName.substringBeforeLast('.').lowercase() == idLower
        }?.let { return it }

        if (fileStemLower.isNotEmpty()) {
            bundles.firstOrNull {
                it.fileName.substringBeforeLast('.').lowercase() == fileStemLower
            }?.let { return it }
        }

        if (normName.isNotEmpty()) {
            bundles.firstOrNull {
                normalizedMatchKey(it.fileName.substringBeforeLast('.')) == normName
            }?.let { return it }
        }
        return null
    }

    private fun resolveJellyRoot(): DocumentFile? {
        val uriStr = prefs.getString("tree_uri", null) ?: return null
        val root = DocumentFile.fromTreeUri(appContext, Uri.parse(uriStr)) ?: return null
        val childJelly = root.findFile("Jelly")
        return if (childJelly != null && childJelly.isDirectory) childJelly else root
    }

    private fun scanSafPracticeBundles(root: DocumentFile): List<JellyCloudPracticeBundleEntry> {
        val dirs = listOfNotNull(
            root.findFile("Practice")?.takeIf { it.isDirectory },
            root.findFile("Setlists")?.takeIf { it.isDirectory },
            root,
        )
        val seen = HashSet<String>()
        val result = mutableListOf<JellyCloudPracticeBundleEntry>()
        for (dir in dirs) {
            for (doc in dir.listFiles()) {
                val name = doc.name ?: continue
                if (!doc.isFile || !name.endsWith(".jellypractice", ignoreCase = true)) continue
                if (!seen.add(name.lowercase())) continue
                val stem = name.substringBeforeLast('.')
                result.add(
                    JellyCloudPracticeBundleEntry(
                        id = name,
                        fileName = name,
                        displayName = stem.ifBlank { name },
                        sizeBytes = doc.length().takeIf { it > 0L },
                        gdriveFileId = null,
                    )
                )
            }
        }
        return result
    }

    private fun httpGetString(urlString: String, readTimeoutMs: Int = 20_000): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val parsedErr = runCatching { json.decodeFromString<GDriveErrorPayload>(body).error }.getOrNull()
                error(parsedErr?.takeIf { it.isNotBlank() } ?: "Google Drive proxy error (HTTP $code)")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchGDriveManifest(folderId: String, forceRefresh: Boolean): GDriveManifest {
        val suffix = if (forceRefresh) "?refresh=1" else ""
        val body = httpGetString("$GDRIVE_PROXY_BASE_URL/v1/folder/$folderId/manifest$suffix")
        return json.decodeFromString<GDriveManifest>(body)
    }

    private fun fetchGDriveFileText(fileId: String): String {
        return httpGetString("$GDRIVE_PROXY_BASE_URL/v1/file/$fileId", readTimeoutMs = 30_000)
    }

    private fun manifestSignature(manifest: GDriveManifest): String {
        val sSig = manifest.setlists.values.sortedBy { it.id }
            .joinToString(",") { "${it.id}:${it.modifiedTime.orEmpty()}" }
        val pSig = manifest.practice.values.sortedBy { it.id }
            .joinToString(",") { "${it.id}:${it.modifiedTime.orEmpty()}" }
        return "${manifest.indexModifiedTime.orEmpty()}|$sSig|$pSig"
    }

    suspend fun syncNow(forceRefresh: Boolean = false, silent: Boolean = false) {
        if (!_isLinked.value || _isSyncing.value) return
        if (silent && !forceRefresh && lastSessionSyncAtMs > 0L && (System.currentTimeMillis() - lastSessionSyncAtMs) < 60_000L) {
            return
        }
        _isSyncing.value = true
        lastSessionSyncAtMs = System.currentTimeMillis()
        if (!silent) {
            _lastError.value = null
        }
        try {
            if (_isGoogleDriveLinked.value) {
                val folderId = prefs.getString("gdrive_folder_id", null)
                    ?: error("Google Drive folder ID missing")
                val manifest = withContext(Dispatchers.IO) {
                    fetchGDriveManifest(folderId, forceRefresh)
                }
                val sig = manifestSignature(manifest)
                cachedManifest = manifest
                if (manifest.folderName.isNotBlank()) {
                    _folderName.value = manifest.folderName
                    _googleDriveJoinUrl.value = buildJoinUrl(folderId, manifest.folderName)
                    prefs.edit().putString("folder_name", manifest.folderName).apply()
                }
                if (silent && !forceRefresh && sig == lastManifestSignature && _cloudSetlists.value.isNotEmpty()) {
                    lastSyncedAtMs = System.currentTimeMillis()
                    saveCloudCache()
                    return
                }
                val entries = withContext(Dispatchers.IO) {
                    if (manifest.indexFileId != null) {
                        val indexText = fetchGDriveFileText(manifest.indexFileId)
                        json.decodeFromString<JellyCloudIndex>(indexText).setlists
                    } else {
                        manifest.setlists.values.mapNotNull { file ->
                            val text = runCatching { fetchGDriveFileText(file.id) }.getOrNull() ?: return@mapNotNull null
                            val bundle = runCatching { json.decodeFromString<JellySetlistBundle>(text) }.getOrNull()
                            JellyCloudSetlistIndexEntry(
                                setlistId = bundle?.setlistId ?: file.name,
                                setlistName = bundle?.setlistName ?: file.name.substringBeforeLast('.'),
                                songCount = bundle?.songs?.size ?: 0,
                                chartedSongCount = bundle?.charts?.size ?: 0,
                                fileName = file.name,
                            )
                        }
                    }
                }
                lastManifestSignature = sig
                _cloudPracticeBundles.value = manifest.practice.values.map { file ->
                    val stem = file.name.substringBeforeLast('.')
                    JellyCloudPracticeBundleEntry(
                        id = file.id,
                        fileName = file.name,
                        displayName = stem.ifBlank { file.name },
                        sizeBytes = file.size,
                        gdriveFileId = file.id,
                    )
                }
                _cloudSetlists.value = entries
                lastSyncedAtMs = System.currentTimeMillis()
                saveCloudCache()
                return
            }

            val (entries, practice) = withContext(Dispatchers.IO) {
                val root = resolveJellyRoot() ?: error("Linked folder unavailable")
                val practiceList = scanSafPracticeBundles(root)
                val indexDoc = root.findFile("index.json")
                val setlistList = if (indexDoc != null && indexDoc.isFile) {
                    val text = appContext.contentResolver.openInputStream(indexDoc.uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Could not read index.json")
                    json.decodeFromString<JellyCloudIndex>(text).setlists
                } else {
                    val setlistsDir = root.findFile("Setlists")?.takeIf { it.isDirectory } ?: root
                    setlistsDir.listFiles()
                        .filter { it.isFile && (it.name?.endsWith(".jellyset", ignoreCase = true) == true) }
                        .mapNotNull { doc ->
                            val name = doc.name ?: return@mapNotNull null
                            JellyCloudSetlistIndexEntry(
                                setlistId = name,
                                setlistName = name.substringBeforeLast('.'),
                                fileName = name,
                            )
                        }
                }
                setlistList to practiceList
            }
            _cloudPracticeBundles.value = practice
            _cloudSetlists.value = entries
            lastSyncedAtMs = System.currentTimeMillis()
            saveCloudCache()
        } catch (e: Exception) {
            if (!silent) {
                _lastError.value = e.localizedMessage ?: "Cloud sync failed"
            }
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun downloadCloudPracticeBundle(
        bundle: JellyCloudPracticeBundleEntry,
        onImportStream: (InputStream) -> Unit,
    ) {
        if (!_isLinked.value) error("No cloud folder is linked.")
        if (_downloadingPracticeId.value != null) error("Another practice download is already in progress.")

        _downloadingPracticeId.value = bundle.id
        _practiceDownloadProgress.value = 0f
        val tempFile = File(appContext.cacheDir, "${UUID.randomUUID()}-${bundle.fileName}")
        try {
            withContext(Dispatchers.IO) {
                if (_isGoogleDriveLinked.value) {
                    val fileId = bundle.gdriveFileId ?: error("Missing Google Drive file ID")
                    val conn = (URL("$GDRIVE_PROXY_BASE_URL/v1/file/$fileId").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15_000
                        readTimeout = 300_000
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) {
                            val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                            val msg = runCatching { json.decodeFromString<GDriveErrorPayload>(errBody).error }.getOrNull()
                            error(msg?.takeIf { it.isNotBlank() } ?: "Practice download failed (HTTP $code)")
                        }
                        val expected = maxOf(conn.contentLengthLong, bundle.sizeBytes ?: 0L)
                        conn.inputStream.use { input ->
                            FileOutputStream(tempFile).use { output ->
                                val buffer = ByteArray(65_536)
                                var downloaded = 0L
                                var lastPct = -1
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    if (expected > 0L) {
                                        val pct = ((downloaded.toFloat() / expected.toFloat()) * 100f).toInt().coerceIn(0, 100)
                                        if (pct != lastPct) {
                                            lastPct = pct
                                            _practiceDownloadProgress.value = (downloaded.toFloat() / expected.toFloat()).coerceIn(0f, 1f)
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                } else {
                    val root = resolveJellyRoot() ?: error("Linked folder unavailable")
                    val doc = root.findFile("Practice")?.takeIf { it.isDirectory }?.findFile(bundle.fileName)
                        ?: root.findFile("Setlists")?.takeIf { it.isDirectory }?.findFile(bundle.fileName)
                        ?: root.findFile(bundle.fileName)
                        ?: error("Could not find ${bundle.fileName}")
                    appContext.contentResolver.openInputStream(doc.uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output, bufferSize = 65_536)
                        }
                    } ?: error("Could not read ${bundle.fileName}")
                }
                _practiceDownloadProgress.value = 1f
                FileInputStream(tempFile).use { stream ->
                    onImportStream(stream)
                }
            }
        } finally {
            runCatching { tempFile.delete() }
            _downloadingPracticeId.value = null
            _practiceDownloadProgress.value = null
        }
    }

    suspend fun loadCloudBundle(entry: JellyCloudSetlistIndexEntry): JellySetlistBundle? = withContext(Dispatchers.IO) {
        if (_isGoogleDriveLinked.value) {
            val folderId = prefs.getString("gdrive_folder_id", null)
                ?: return@withContext loadCachedBundle(entry.setlistId)
            val manifest = cachedManifest?.takeIf { it.folderId == folderId }
                ?: runCatching { fetchGDriveManifest(folderId, forceRefresh = false) }.getOrNull()?.also {
                    cachedManifest = it
                }
                ?: return@withContext loadCachedBundle(entry.setlistId)
            val file = manifest.setlists[entry.fileName]
                ?: manifest.setlists.values.firstOrNull { it.name.equals(entry.fileName, ignoreCase = true) }
                ?: return@withContext loadCachedBundle(entry.setlistId)
            val text = runCatching { fetchGDriveFileText(file.id) }.getOrNull()
                ?: return@withContext loadCachedBundle(entry.setlistId)
            val bundle = runCatching { json.decodeFromString<JellySetlistBundle>(text) }.getOrNull()
                ?: return@withContext loadCachedBundle(entry.setlistId)
            saveCachedBundle(bundle)
            return@withContext bundle
        }

        val root = resolveJellyRoot() ?: return@withContext loadCachedBundle(entry.setlistId)
        val setlistsDir = root.findFile("Setlists")?.takeIf { it.isDirectory } ?: root
        val targetDoc = setlistsDir.findFile(entry.fileName)
            ?: root.findFile(entry.fileName)
            ?: return@withContext loadCachedBundle(entry.setlistId)
        val text = appContext.contentResolver.openInputStream(targetDoc.uri)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: return@withContext loadCachedBundle(entry.setlistId)
        val bundle = runCatching { json.decodeFromString<JellySetlistBundle>(text) }.getOrNull()
            ?: return@withContext loadCachedBundle(entry.setlistId)
        saveCachedBundle(bundle)
        bundle
    }
}
