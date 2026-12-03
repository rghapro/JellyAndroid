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
import kotlinx.serialization.json.Json

@Serializable
data class JellyCloudSetlistIndexEntry(
    val setlistId: String,
    val setlistName: String,
    val songCount: Int = 0,
    val chartedSongCount: Int = 0,
    val fileName: String,
)

@Serializable
data class JellyCloudIndex(
    val schemaVersion: Int = 1,
    val setlists: List<JellyCloudSetlistIndexEntry> = emptyList(),
)

class CloudFolderSyncManager(context: Context) {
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

    private val _cloudSetlists = MutableStateFlow<List<JellyCloudSetlistIndexEntry>>(emptyList())
    val cloudSetlists: StateFlow<List<JellyCloudSetlistIndexEntry>> = _cloudSetlists.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    init {
        val savedUri = prefs.getString("tree_uri", null)
        val savedName = prefs.getString("folder_name", "") ?: ""
        if (!savedUri.isNullOrEmpty()) {
            _isLinked.value = true
            _folderName.value = savedName.ifBlank { "Cloud Folder" }
        }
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
            .putString("tree_uri", uri.toString())
            .putString("folder_name", name)
            .apply()
        _isLinked.value = true
        _folderName.value = name
        _lastError.value = null
    }

    fun unlinkFolder() {
        prefs.edit().remove("tree_uri").remove("folder_name").apply()
        _isLinked.value = false
        _folderName.value = ""
        _cloudSetlists.value = emptyList()
        _lastError.value = null
    }

    private fun resolveJellyRoot(): DocumentFile? {
        val uriStr = prefs.getString("tree_uri", null) ?: return null
        val root = DocumentFile.fromTreeUri(appContext, Uri.parse(uriStr)) ?: return null
        val childJelly = root.findFile("Jelly")
        return if (childJelly != null && childJelly.isDirectory) childJelly else root
    }

    suspend fun syncNow() {
        if (!_isLinked.value) return
        _isSyncing.value = true
        _lastError.value = null
        try {
            val entries = withContext(Dispatchers.IO) {
                val root = resolveJellyRoot() ?: error("Linked folder unavailable")
                val indexDoc = root.findFile("index.json")
                if (indexDoc != null && indexDoc.isFile) {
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
            }
            _cloudSetlists.value = entries
        } catch (e: Exception) {
            _lastError.value = e.localizedMessage ?: "Cloud sync failed"
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun loadCloudBundle(entry: JellyCloudSetlistIndexEntry): JellySetlistBundle? = withContext(Dispatchers.IO) {
        val root = resolveJellyRoot() ?: return@withContext null
        val setlistsDir = root.findFile("Setlists")?.takeIf { it.isDirectory } ?: root
        val targetDoc = setlistsDir.findFile(entry.fileName)
            ?: root.findFile(entry.fileName)
            ?: return@withContext null
        val text = appContext.contentResolver.openInputStream(targetDoc.uri)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: return@withContext null
        runCatching { json.decodeFromString<JellySetlistBundle>(text) }.getOrNull()
    }
}
