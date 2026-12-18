package com.peanutbutter.jelly.practice

import android.content.Context
import android.text.format.Formatter
import com.peanutbutter.jelly.chartkit.JellySetlistBundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

data class PracticeArchiveImportResult(
    val bundle: JellySetlistBundle,
    val manifest: PracticeSetManifest,
    val pdfsBySongId: Map<String, ByteArray> = emptyMap(),
    val variantPdfsById: Map<String, ByteArray> = emptyMap(),
)

class PracticeAudioStore(context: Context) {
    private val appContext = context.applicationContext
    private val rootDir: File = File(appContext.filesDir, "JellyPracticeAudio").apply { mkdirs() }
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val manifestCache = ConcurrentHashMap<String, PracticeSetManifest>()

    private val _availableSetlistIds = MutableStateFlow<Set<String>>(emptySet())
    val availableSetlistIds: StateFlow<Set<String>> = _availableSetlistIds.asStateFlow()

    private val _totalDiskUsageBytes = MutableStateFlow(0L)
    val totalDiskUsageBytes: StateFlow<Long> = _totalDiskUsageBytes.asStateFlow()

    init {
        // Reclaim any legacy disk PCM cache from earlier builds
        runCatching { File(appContext.cacheDir, "JellyPracticePCM").deleteRecursively() }
        refreshIndex()
    }

    fun setlistDirectory(setlistId: String): File = File(rootDir, setlistId)

    fun manifestFile(setlistId: String): File = File(setlistDirectory(setlistId), "manifest.json")

    fun stemFile(setlistId: String, songId: String, stemId: String): File {
        val stemsDir = File(setlistDirectory(setlistId), "stems")
        val primary = File(File(stemsDir, songId), "$stemId.m4a")
        if (primary.exists()) return primary
        val lower = File(File(stemsDir, songId.lowercase()), "$stemId.m4a")
        if (lower.exists()) return lower
        val upper = File(File(stemsDir, songId.uppercase()), "$stemId.m4a")
        if (upper.exists()) return upper
        return primary
    }

    fun hasPracticeAudio(setlistId: String): Boolean = _availableSetlistIds.value.contains(setlistId)

    fun manifest(setlistId: String): PracticeSetManifest? {
        manifestCache[setlistId]?.let { return it }
        val file = manifestFile(setlistId)
        if (!file.exists()) return null
        val decoded = runCatching {
            json.decodeFromString<PracticeSetManifest>(file.readText(Charsets.UTF_8))
        }.getOrNull() ?: return null
        manifestCache[setlistId] = decoded
        return decoded
    }

    fun saveManifest(manifest: PracticeSetManifest) {
        val dir = setlistDirectory(manifest.setlistId).apply { mkdirs() }
        File(dir, "manifest.json").writeText(json.encodeToString(manifest), Charsets.UTF_8)
        manifestCache[manifest.setlistId] = manifest
        refreshIndex()
    }

    fun saveStemData(bytes: ByteArray, setlistId: String, songId: String, stemId: String) {
        val outFile = stemFile(setlistId, songId, stemId)
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(bytes)
    }

    fun saveStemStream(input: InputStream, setlistId: String, songId: String, stemId: String) {
        val outFile = stemFile(setlistId, songId, stemId)
        outFile.parentFile?.mkdirs()
        val tmpFile = File(outFile.parentFile, "$stemId.m4a.tmp")
        try {
            BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                }
                out.flush()
            }
            if (outFile.exists()) {
                outFile.delete()
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    fun diskUsageBytes(setlistId: String): Long = directorySize(setlistDirectory(setlistId))

    fun formattedDiskUsage(setlistId: String): String =
        Formatter.formatFileSize(appContext, diskUsageBytes(setlistId))

    fun totalDiskUsageBytes(): Long =
        _availableSetlistIds.value.sumOf { diskUsageBytes(it) }

    fun formattedTotalDiskUsage(): String =
        Formatter.formatFileSize(appContext, totalDiskUsageBytes())

    fun deletePracticeAudio(setlistId: String) {
        setlistDirectory(setlistId).deleteRecursively()
        manifestCache.remove(setlistId)
        refreshIndex()
    }

    fun deleteAllPracticeAudio() {
        rootDir.deleteRecursively()
        rootDir.mkdirs()
        manifestCache.clear()
        refreshIndex()
    }

    private fun mixStatesFile(setlistId: String): File = File(setlistDirectory(setlistId), "mix_states.json")

    fun loadMixState(setlistId: String, songId: String): PracticeSongMixState {
        val file = mixStatesFile(setlistId)
        if (!file.exists()) return PracticeSongMixState()
        val dict = runCatching {
            json.decodeFromString<Map<String, PracticeSongMixState>>(file.readText(Charsets.UTF_8))
        }.getOrNull() ?: return PracticeSongMixState()
        return dict[songId] ?: PracticeSongMixState()
    }

    fun saveMixState(state: PracticeSongMixState, setlistId: String, songId: String) {
        val dir = setlistDirectory(setlistId).apply { mkdirs() }
        val file = File(dir, "mix_states.json")
        val existing = if (file.exists()) {
            runCatching {
                json.decodeFromString<Map<String, PracticeSongMixState>>(file.readText(Charsets.UTF_8))
            }.getOrElse { emptyMap() }
        } else {
            emptyMap()
        }
        val updated = existing.toMutableMap().apply { put(songId, state) }
        runCatching {
            file.writeText(json.encodeToString(updated), Charsets.UTF_8)
        }
    }

    fun importJellyPracticeArchive(archiveBytes: ByteArray): PracticeArchiveImportResult =
        importJellyPracticeArchive(ByteArrayInputStream(archiveBytes))

    fun importJellyPracticeArchive(inputStream: InputStream): PracticeArchiveImportResult {
        val stagingDir = File(appContext.cacheDir, "jellypractice_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val canonicalStaging = stagingDir.canonicalPath
            ZipInputStream(inputStream.buffered()).use { zis ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val outFile = File(stagingDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalStaging + File.separator) &&
                        outFile.canonicalPath != canonicalStaging
                    ) {
                        zis.closeEntry()
                        continue
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { out ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }

            val setlistFile = File(stagingDir, "setlist.jellyset")
            val manifestStagingFile = File(stagingDir, "practice_manifest.json")
            if (!setlistFile.exists() || !manifestStagingFile.exists()) {
                error("Invalid .jellypractice bundle: missing setlist.jellyset or practice_manifest.json.")
            }

            val bundle = json.decodeFromString<JellySetlistBundle>(setlistFile.readText(Charsets.UTF_8))
            val manifestText = manifestStagingFile.readText(Charsets.UTF_8)
            val manifest = json.decodeFromString<PracticeSetManifest>(manifestText)

            val targetDir = setlistDirectory(manifest.setlistId)
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()

            manifestFile(manifest.setlistId).writeText(manifestText, Charsets.UTF_8)
            manifestCache[manifest.setlistId] = manifest

            val stagedStems = File(stagingDir, "stems")
            if (stagedStems.exists()) {
                val destStems = File(targetDir, "stems")
                if (!stagedStems.renameTo(destStems)) {
                    stagedStems.copyRecursively(destStems, overwrite = true)
                }
            }

            val pdfsBySongId = mutableMapOf<String, ByteArray>()
            File(stagingDir, "pdfs").listFiles()?.forEach { f ->
                if (f.isFile && f.extension.equals("pdf", ignoreCase = true)) {
                    pdfsBySongId[f.nameWithoutExtension.lowercase()] = f.readBytes()
                }
            }

            val variantPdfsById = mutableMapOf<String, ByteArray>()
            File(stagingDir, "variant_pdfs").listFiles()?.forEach { f ->
                if (f.isFile && f.extension.equals("pdf", ignoreCase = true)) {
                    variantPdfsById[f.nameWithoutExtension.lowercase()] = f.readBytes()
                }
            }

            refreshIndex()
            return PracticeArchiveImportResult(
                bundle = bundle,
                manifest = manifest,
                pdfsBySongId = pdfsBySongId,
                variantPdfsById = variantPdfsById,
            )
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    fun refreshIndex() {
        val ids = mutableSetOf<String>()
        var totalBytes = 0L
        rootDir.listFiles()?.forEach { dir ->
            if (dir.isDirectory && File(dir, "manifest.json").exists()) {
                ids.add(dir.name)
                totalBytes += directorySize(dir)
            }
        }
        _availableSetlistIds.value = ids
        _totalDiskUsageBytes.value = totalBytes
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }
}
