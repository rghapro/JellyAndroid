package com.peanutbutter.jelly.sync

import android.content.Context
import android.util.Base64
import com.peanutbutter.jelly.chartkit.ArrangementSectionRef
import com.peanutbutter.jelly.chartkit.ChartSetlistResponse
import com.peanutbutter.jelly.chartkit.ChartSetlistSongSummary
import com.peanutbutter.jelly.chartkit.ChartSourceFormat
import com.peanutbutter.jelly.chartkit.ChartVariantSummary
import com.peanutbutter.jelly.chartkit.ChordProParser
import com.peanutbutter.jelly.chartkit.JellySetlistBundle
import com.peanutbutter.jelly.chartkit.MusicalKey
import com.peanutbutter.jelly.chartkit.PlainTextChartParser
import com.peanutbutter.jelly.chartkit.SongChart
import com.peanutbutter.jelly.practice.PracticeSetManifest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class LibrarySongEntry(
    val id: String,
    val sourceSongId: String? = null,
    val title: String,
    val artist: String = "",
    val baseKey: String = "C",
    val bpm: Double = 120.0,
    val timeSignatureNumerator: Int = 4,
    val timeSignatureDenominator: Int = 4,
    val sourceFormat: ChartSourceFormat = ChartSourceFormat.STRUCTURED,
    val hasPdf: Boolean = false,
    val hasMusicXml: Boolean = false,
    val revisionHash: String = "",
    val sections: List<ArrangementSectionRef> = emptyList(),
    val chartVariants: List<ChartVariantSummary> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class LocalSetlistItem(
    val id: String = UUID.randomUUID().toString(),
    val librarySongId: String,
    val keyOverride: String? = null,
    val bpmOverride: Double? = null,
)

@Serializable
data class LocalSetlist(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val items: List<LocalSetlistItem> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val scheduledDateMs: Long? = null,
)

data class BuiltSetlistPayload(
    val response: ChartSetlistResponse,
    val charts: Map<String, SongChart>,
    val pdfFiles: Map<String, File>,
    val musicXmls: Map<String, ByteArray>,
    val variantCharts: Map<String, SongChart>,
    val variantPdfFiles: Map<String, File>,
    val variantMusicXmls: Map<String, ByteArray>,
)

data class LibraryImportResult(
    val importedSongs: List<LibrarySongEntry>,
    val importedSetlist: LocalSetlist?,
    val summaryMessage: String,
)

class LibraryStore(context: Context) {
    private val appContext = context.applicationContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val rootDir: File = File(appContext.filesDir, "JellyLibrary").apply { mkdirs() }
    private val chartsDir: File = File(rootDir, "Charts").apply { mkdirs() }
    private val libraryIndexFile: File = File(rootDir, "library_index.json")
    private val customSetsFile: File = File(rootDir, "custom_sets.json")

    private val _songs = MutableStateFlow<List<LibrarySongEntry>>(emptyList())
    val songs: StateFlow<List<LibrarySongEntry>> = _songs.asStateFlow()

    private val _setlists = MutableStateFlow<List<LocalSetlist>>(emptyList())
    val setlists: StateFlow<List<LocalSetlist>> = _setlists.asStateFlow()

    init {
        loadFromDisk()
        deduplicateLibrary()
    }

    private fun normalizedKey(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() }

    private fun songsMatch(a: LibrarySongEntry, b: LibrarySongEntry): Boolean {
        if (a.id == b.id) return true
        if (a.sourceSongId != null && (a.sourceSongId == b.sourceSongId || a.sourceSongId == b.id)) return true
        if (b.sourceSongId != null && b.sourceSongId == a.id) return true
        val ta = normalizedKey(a.title)
        val tb = normalizedKey(b.title)
        if (ta.isEmpty() || ta == "untitled" || ta != tb) return false
        val aa = normalizedKey(a.artist)
        val ab = normalizedKey(b.artist)
        return aa.isEmpty() || ab.isEmpty() || aa == ab
    }

    fun deduplicateLibrary() {
        val current = _songs.value
        if (current.size <= 1) return

        val groups = mutableListOf<MutableList<LibrarySongEntry>>()
        for (entry in current) {
            val matchGroup = groups.firstOrNull { group -> group.any { songsMatch(it, entry) } }
            if (matchGroup != null) {
                matchGroup.add(entry)
            } else {
                groups.add(mutableListOf(entry))
            }
        }
        if (groups.none { it.size > 1 }) return

        val kept = mutableListOf<LibrarySongEntry>()
        val idRemap = mutableMapOf<String, String>()
        val removedIds = mutableListOf<String>()

        for (group in groups) {
            if (group.size == 1) {
                kept.add(group[0])
                continue
            }
            val sorted = group.sortedWith(
                compareByDescending<LibrarySongEntry> { it.updatedAtMs }
                    .thenByDescending { it.sourceSongId != null }
                    .thenByDescending { it.hasPdf }
            )
            var keeper = sorted[0]
            for (dup in sorted.drop(1)) {
                idRemap[dup.id] = keeper.id
                removedIds.add(dup.id)
                if (keeper.sourceSongId == null && dup.sourceSongId != null) {
                    keeper = keeper.copy(sourceSongId = dup.sourceSongId)
                }
                if (keeper.artist.isBlank() && dup.artist.isNotBlank()) {
                    keeper = keeper.copy(artist = dup.artist)
                }
            }
            kept.add(keeper)
        }

        _songs.value = kept.sortedBy { it.title.lowercase() }
        saveSongsToDisk()

        var setlistsChanged = false
        val updatedSets = _setlists.value.map { setlist ->
            val newItems = setlist.items.map { item ->
                val mapped = idRemap[item.librarySongId]
                if (mapped != null) {
                    setlistsChanged = true
                    item.copy(librarySongId = mapped)
                } else {
                    item
                }
            }
            setlist.copy(items = newItems)
        }
        if (setlistsChanged) {
            _setlists.value = updatedSets
            saveSetlistsToDisk()
        }

        for (remId in removedIds) {
            runCatching {
                chartFile(remId).delete()
                pdfFile(remId).delete()
                musicXmlFile(remId).delete()
            }
        }
    }

    private fun loadFromDisk() {
        if (libraryIndexFile.exists()) {
            runCatching {
                _songs.value = json.decodeFromString<List<LibrarySongEntry>>(libraryIndexFile.readText(Charsets.UTF_8))
                    .sortedBy { it.title.lowercase() }
            }
        }
        if (customSetsFile.exists()) {
            runCatching {
                _setlists.value = json.decodeFromString<List<LocalSetlist>>(customSetsFile.readText(Charsets.UTF_8))
                    .sortedByDescending { it.updatedAtMs }
            }
        }
    }

    private fun saveSongsToDisk() {
        runCatching {
            libraryIndexFile.writeText(json.encodeToString(_songs.value), Charsets.UTF_8)
        }
    }

    private fun saveSetlistsToDisk() {
        runCatching {
            customSetsFile.writeText(json.encodeToString(_setlists.value), Charsets.UTF_8)
        }
    }

    fun chartFile(id: String): File = File(chartsDir, "$id.jellychart")
    fun pdfFile(id: String): File = File(chartsDir, "$id.pdf")
    fun musicXmlFile(id: String): File = File(chartsDir, "$id.musicxml")

    fun loadChart(id: String): SongChart? {
        val f = chartFile(id)
        if (!f.exists()) return null
        return runCatching { json.decodeFromString<SongChart>(f.readText(Charsets.UTF_8)) }.getOrNull()
    }

    fun loadPdfFileIfExists(id: String): File? {
        val f = pdfFile(id)
        return if (f.exists()) f else null
    }

    fun loadMusicXmlIfExists(id: String): ByteArray? {
        val f = musicXmlFile(id)
        return if (f.exists()) runCatching { f.readBytes() }.getOrNull() else null
    }

    fun upsertSong(
        chart: SongChart,
        songId: String = chart.id,
        sourceSongId: String? = null,
        bpm: Double = 120.0,
        timeSigNum: Int = 4,
        timeSigDen: Int = 4,
        pdfBytes: ByteArray? = null,
        musicXmlBytes: ByteArray? = null,
        variants: List<ChartVariantSummary> = emptyList(),
        sections: List<ArrangementSectionRef> = emptyList(),
        variantCharts: Map<String, SongChart> = emptyMap(),
        variantPdfs: Map<String, ByteArray> = emptyMap(),
        variantMusicXmls: Map<String, ByteArray> = emptyMap(),
    ): LibrarySongEntry {
        val current = _songs.value.toMutableList()
        val normTitleKey = normalizedKey(chart.title.ifBlank { "Untitled" })
        val normArtistKey = normalizedKey(chart.artist)
        val existingIdx = current.indexOfFirst { existing ->
            if (existing.id == songId) return@indexOfFirst true
            if (sourceSongId != null && (existing.sourceSongId == sourceSongId || existing.id == sourceSongId)) {
                return@indexOfFirst true
            }
            if (existing.sourceSongId == songId) return@indexOfFirst true
            if (normTitleKey.isNotEmpty() && normTitleKey != "untitled" &&
                normalizedKey(existing.title) == normTitleKey) {
                val exArtistKey = normalizedKey(existing.artist)
                if (normArtistKey.isEmpty() || exArtistKey.isEmpty() || exArtistKey == normArtistKey) {
                    return@indexOfFirst true
                }
            }
            false
        }
        val targetId = if (existingIdx >= 0) current[existingIdx].id else songId

        runCatching {
            chartFile(targetId).writeText(json.encodeToString(chart), Charsets.UTF_8)
            if (pdfBytes != null) {
                pdfFile(targetId).writeBytes(pdfBytes)
            }
            if (musicXmlBytes != null) {
                musicXmlFile(targetId).writeBytes(musicXmlBytes)
            }
            for ((vid, vChart) in variantCharts) {
                chartFile(vid).writeText(json.encodeToString(vChart), Charsets.UTF_8)
            }
            for ((vid, vPdf) in variantPdfs) {
                pdfFile(vid).writeBytes(vPdf)
            }
            for ((vid, vXml) in variantMusicXmls) {
                musicXmlFile(vid).writeBytes(vXml)
            }
        }

        val entry = LibrarySongEntry(
            id = targetId,
            sourceSongId = sourceSongId ?: (if (existingIdx >= 0) current[existingIdx].sourceSongId else null),
            title = chart.title.ifBlank { "Untitled" },
            artist = chart.artist.ifBlank { if (existingIdx >= 0) current[existingIdx].artist else "" },
            baseKey = chart.baseKey.ifBlank { "C" },
            bpm = bpm,
            timeSignatureNumerator = timeSigNum.coerceAtLeast(1),
            timeSignatureDenominator = timeSigDen.coerceAtLeast(1),
            sourceFormat = chart.sourceFormat,
            hasPdf = chart.sourceFormat == ChartSourceFormat.PDF || pdfBytes != null || pdfFile(targetId).exists(),
            hasMusicXml = chart.sourceFormat == ChartSourceFormat.MUSIC_XML || musicXmlBytes != null || musicXmlFile(targetId).exists(),
            revisionHash = chart.revisionHash,
            sections = if (sections.isNotEmpty()) sections else if (existingIdx >= 0) current[existingIdx].sections else emptyList(),
            chartVariants = if (variants.isNotEmpty()) variants else if (existingIdx >= 0) current[existingIdx].chartVariants else emptyList(),
            updatedAtMs = System.currentTimeMillis(),
        )
        if (existingIdx >= 0) {
            current[existingIdx] = entry
        } else {
            current.add(entry)
        }
        _songs.value = current.sortedBy { it.title.lowercase() }
        saveSongsToDisk()
        return entry
    }

    fun deleteSong(songId: String) {
        _songs.value = _songs.value.filterNot { it.id == songId }
        saveSongsToDisk()
        runCatching {
            chartFile(songId).delete()
            pdfFile(songId).delete()
            musicXmlFile(songId).delete()
        }
        val updatedSets = _setlists.value.map { set ->
            val filtered = set.items.filterNot { it.librarySongId == songId }
            if (filtered.size != set.items.size) set.copy(items = filtered, updatedAtMs = System.currentTimeMillis()) else set
        }
        _setlists.value = updatedSets
        saveSetlistsToDisk()
    }

    fun createSetlist(name: String, items: List<LocalSetlistItem>): LocalSetlist {
        val created = LocalSetlist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Untitled Set" },
            items = items,
            updatedAtMs = System.currentTimeMillis(),
        )
        _setlists.value = (listOf(created) + _setlists.value).sortedByDescending { it.updatedAtMs }
        saveSetlistsToDisk()
        return created
    }

    fun updateSetlist(setlist: LocalSetlist) {
        val updated = setlist.copy(
            name = setlist.name.trim().ifEmpty { "Untitled Set" },
            updatedAtMs = System.currentTimeMillis(),
        )
        val current = _setlists.value.toMutableList()
        val idx = current.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            current[idx] = updated
        } else {
            current.add(0, updated)
        }
        _setlists.value = current.sortedByDescending { it.updatedAtMs }
        saveSetlistsToDisk()
    }

    fun deleteSetlist(setlistId: String) {
        _setlists.value = _setlists.value.filterNot { it.id == setlistId }
        saveSetlistsToDisk()
    }

    fun saveSetlistFromLive(
        setlist: ChartSetlistResponse,
        chartsBySongId: Map<String, SongChart>,
        pdfFilesBySongId: Map<String, File>,
        musicXmlBySongId: Map<String, ByteArray>,
        variantChartsById: Map<String, SongChart>,
        variantPdfFilesById: Map<String, File>,
        variantMusicXmlById: Map<String, ByteArray>,
        setlistIdOverride: String? = null,
        setlistNameOverride: String? = null,
        practiceManifest: PracticeSetManifest? = null,
    ): LocalSetlist {
        val items = mutableListOf<LocalSetlistItem>()
        for (song in setlist.songs) {
            val chart = chartsBySongId[song.songId] ?: continue
            val pdfBytes = pdfFilesBySongId[song.songId]?.takeIf { it.exists() }?.readBytes()
            val xmlBytes = musicXmlBySongId[song.songId]
            val vCharts = mutableMapOf<String, SongChart>()
            val vPdfs = mutableMapOf<String, ByteArray>()
            val vXmls = mutableMapOf<String, ByteArray>()
            for (v in song.chartVariants) {
                variantChartsById[v.id]?.let { vCharts[v.id] = it }
                variantPdfFilesById[v.id]?.takeIf { it.exists() }?.readBytes()?.let { vPdfs[v.id] = it }
                variantMusicXmlById[v.id]?.let { vXmls[v.id] = it }
            }
            val savedEntry = upsertSong(
                chart = chart,
                songId = song.songId,
                sourceSongId = song.sourceSongId,
                bpm = song.bpm,
                timeSigNum = song.timeSignatureNumerator,
                timeSigDen = song.timeSignatureDenominator,
                pdfBytes = pdfBytes,
                musicXmlBytes = xmlBytes,
                variants = song.chartVariants,
                sections = song.sections,
                variantCharts = vCharts,
                variantPdfs = vPdfs,
                variantMusicXmls = vXmls,
            )
            val manifestSong = practiceManifest?.songManifest(song.songId, song.title)
            val manifestKey = manifestSong?.effectiveKey?.trim()?.takeIf { it.isNotEmpty() }
            val summaryKey = song.effectiveKey.trim().takeIf { it.isNotEmpty() }
            val keyOverride = manifestKey ?: summaryKey
            val bpmOverride = manifestSong?.bpm?.takeIf { it > 0.0 } ?: song.bpm.takeIf { it > 0.0 }
            items.add(
                LocalSetlistItem(
                    librarySongId = savedEntry.id,
                    keyOverride = keyOverride,
                    bpmOverride = bpmOverride,
                )
            )
        }

        val localSet = LocalSetlist(
            id = setlistIdOverride ?: setlist.setlistId,
            name = (setlistNameOverride ?: setlist.setlistName).ifBlank { "Live Set" },
            items = items,
            updatedAtMs = System.currentTimeMillis(),
        )
        updateSetlist(localSet)
        return localSet
    }

    fun importBundle(
        bundle: JellySetlistBundle,
        preservingSetlistId: String? = null,
        practiceManifest: PracticeSetManifest? = null,
        pdfsBySongId: Map<String, ByteArray> = emptyMap(),
        variantPdfsById: Map<String, ByteArray> = emptyMap(),
    ): LocalSetlist {
        val items = mutableListOf<LocalSetlistItem>()
        for (song in bundle.songs) {
            val chart = bundle.charts[song.songId] ?: SongChart(
                id = song.songId,
                title = song.title,
                artist = song.artist,
                baseKey = song.originalKey,
                sourceFormat = if (song.hasPdf) ChartSourceFormat.PDF else ChartSourceFormat.STRUCTURED,
            )
            val defaultVarId = (song.chartVariants.firstOrNull { it.isDefault } ?: song.chartVariants.firstOrNull())?.id
            val pdfBytes = bundle.pdfs[song.songId]?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
                ?: pdfsBySongId[song.songId.lowercase()]
                ?: pdfsBySongId[song.songId]
                ?: defaultVarId?.let { variantPdfsById[it.lowercase()] ?: variantPdfsById[it] }
            val xmlBytes = bundle.musicXml[song.songId]?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            val vCharts = mutableMapOf<String, SongChart>()
            val vPdfs = mutableMapOf<String, ByteArray>()
            val vXmls = mutableMapOf<String, ByteArray>()
            for (v in song.chartVariants) {
                bundle.variantCharts[v.id]?.let { vCharts[v.id] = it }
                val vp = bundle.variantPdfs[v.id]?.let { b64 ->
                    runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                } ?: variantPdfsById[v.id.lowercase()] ?: variantPdfsById[v.id]
                if (vp != null) vPdfs[v.id] = vp
                bundle.variantMusicXml[v.id]?.let { b64 ->
                    runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()?.let { vXmls[v.id] = it }
                }
            }
            val savedEntry = upsertSong(
                chart = chart,
                songId = song.songId,
                sourceSongId = song.sourceSongId,
                bpm = song.bpm,
                timeSigNum = song.timeSignatureNumerator,
                timeSigDen = song.timeSignatureDenominator,
                pdfBytes = pdfBytes,
                musicXmlBytes = xmlBytes,
                variants = song.chartVariants,
                sections = song.sections,
                variantCharts = vCharts,
                variantPdfs = vPdfs,
                variantMusicXmls = vXmls,
            )
            val manifestSong = practiceManifest?.songManifest(song.songId, song.title)
            val manifestKey = manifestSong?.effectiveKey?.trim()?.takeIf { it.isNotEmpty() }
            val summaryKey = song.effectiveKey.trim().takeIf { it.isNotEmpty() }
            val keyOverride = manifestKey ?: summaryKey
            val bpmOverride = manifestSong?.bpm?.takeIf { it > 0.0 } ?: song.bpm.takeIf { it > 0.0 }
            items.add(
                LocalSetlistItem(
                    librarySongId = savedEntry.id,
                    keyOverride = keyOverride,
                    bpmOverride = bpmOverride,
                )
            )
        }
        val setlist = LocalSetlist(
            id = preservingSetlistId ?: bundle.setlistId,
            name = bundle.setlistName.ifBlank { "Imported Set" },
            items = items,
            updatedAtMs = System.currentTimeMillis(),
        )
        updateSetlist(setlist)
        return setlist
    }

    fun importFiles(files: List<Pair<String, ByteArray>>): LibraryImportResult {
        val importedSongs = mutableListOf<LibrarySongEntry>()
        var importedSetlist: LocalSetlist? = null

        for ((fileName, bytes) in files) {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            when (ext) {
                "jellyset" -> {
                    val bundle = json.decodeFromString<JellySetlistBundle>(bytes.toString(Charsets.UTF_8))
                    importedSetlist = importBundle(bundle)
                }
                "jellychart" -> {
                    val chart = json.decodeFromString<SongChart>(bytes.toString(Charsets.UTF_8))
                    importedSongs.add(upsertSong(chart = chart))
                }
                "pdf" -> {
                    val title = fileName.substringBeforeLast('.')
                    val chart = SongChart(
                        title = title,
                        baseKey = "C",
                        sourceFormat = ChartSourceFormat.PDF,
                        pdfFilename = fileName,
                    ).withRefreshedRevisionHash()
                    importedSongs.add(upsertSong(chart = chart, pdfBytes = bytes))
                }
                "musicxml", "xml" -> {
                    val title = fileName.substringBeforeLast('.')
                    val chart = SongChart(
                        title = title,
                        baseKey = "C",
                        sourceFormat = ChartSourceFormat.MUSIC_XML,
                        musicXmlFilename = fileName,
                    ).withRefreshedRevisionHash()
                    importedSongs.add(upsertSong(chart = chart, musicXmlBytes = bytes))
                }
                else -> {
                    val text = bytes.toString(Charsets.UTF_8)
                    val trimmed = text.trimStart()
                    if (trimmed.startsWith("{") && trimmed.contains("\"songs\"") && trimmed.contains("\"charts\"")) {
                        val bundle = json.decodeFromString<JellySetlistBundle>(text)
                        importedSetlist = importBundle(bundle)
                    } else if (trimmed.startsWith("{") && trimmed.contains("\"sections\"")) {
                        val chart = json.decodeFromString<SongChart>(text)
                        importedSongs.add(upsertSong(chart = chart))
                    } else {
                        val fallbackTitle = fileName.substringBeforeLast('.')
                        val isChordPro = text.contains('{') || Regex("\\[[A-G][#b♯♭]?[^\\]]*\\]").containsMatchIn(text)
                        val chart = if (isChordPro) {
                            ChordProParser.parse(text, defaultTitle = fallbackTitle, defaultKey = "C")
                        } else {
                            PlainTextChartParser.parse(text, defaultTitle = fallbackTitle, defaultKey = "C")
                        }
                        importedSongs.add(upsertSong(chart = chart))
                    }
                }
            }
        }

        val msg = when {
            importedSetlist != null -> "Imported set \"${importedSetlist.name}\""
            importedSongs.size == 1 -> "Imported \"${importedSongs.first().title}\""
            importedSongs.isNotEmpty() -> "Imported ${importedSongs.size} songs"
            else -> "Nothing imported"
        }
        return LibraryImportResult(importedSongs, importedSetlist, msg)
    }

    fun buildSingleSongPayload(entry: LibrarySongEntry): BuiltSetlistPayload {
        val set = LocalSetlist(
            id = UUID.randomUUID().toString(),
            name = entry.title,
            items = listOf(LocalSetlistItem(librarySongId = entry.id)),
        )
        return buildSetlistPayload(set)
    }

    fun buildSetlistPayload(setlist: LocalSetlist, practiceManifest: PracticeSetManifest? = null): BuiltSetlistPayload {
        val songMap = _songs.value.associateBy { it.id }
        val summaries = mutableListOf<ChartSetlistSongSummary>()
        val charts = mutableMapOf<String, SongChart>()
        val pdfFiles = mutableMapOf<String, File>()
        val musicXmls = mutableMapOf<String, ByteArray>()
        val vCharts = mutableMapOf<String, SongChart>()
        val vPdfs = mutableMapOf<String, File>()
        val vXmls = mutableMapOf<String, ByteArray>()

        for (item in setlist.items) {
            val entry = songMap[item.librarySongId] ?: continue
            val chart = loadChart(entry.id) ?: continue
            charts[entry.id] = chart
            loadPdfFileIfExists(entry.id)?.let { pdfFiles[entry.id] = it }
            loadMusicXmlIfExists(entry.id)?.let { musicXmls[entry.id] = it }
            for (v in entry.chartVariants) {
                loadChart(v.id)?.let { vCharts[v.id] = it }
                loadPdfFileIfExists(v.id)?.let { vPdfs[v.id] = it }
                loadMusicXmlIfExists(v.id)?.let { vXmls[v.id] = it }
            }
            val practiceSong = practiceManifest?.songManifest(entry.id, entry.title)
            val itemKey = item.keyOverride?.trim()?.takeIf { it.isNotEmpty() }
            val manifestKey = practiceSong?.effectiveKey?.trim()?.takeIf { it.isNotEmpty() }
            val effectiveKey = itemKey ?: manifestKey ?: entry.baseKey
            val effectiveBpm = item.bpmOverride?.takeIf { it > 0.0 }
                ?: practiceSong?.bpm?.takeIf { it > 0.0 }
                ?: entry.bpm
            val origKey = MusicalKey.parse(entry.baseKey)
            val effKey = MusicalKey.parse(effectiveKey)
            val semis = if (origKey != null && effKey != null) origKey.root.semitonesTo(effKey.root) else 0
            val sections = entry.sections.ifEmpty {
                chart.sections.map {
                    ArrangementSectionRef(id = it.id, name = it.name, abbreviation = it.abbreviation)
                }
            }
            summaries.add(
                ChartSetlistSongSummary(
                    songId = entry.id,
                    sourceSongId = entry.sourceSongId,
                    title = entry.title,
                    artist = entry.artist,
                    bpm = effectiveBpm,
                    originalKey = entry.baseKey,
                    effectiveKey = effectiveKey,
                    transposeSemitones = semis,
                    timeSignatureNumerator = entry.timeSignatureNumerator,
                    timeSignatureDenominator = entry.timeSignatureDenominator,
                    sections = sections,
                    chartRevisionHash = entry.revisionHash,
                    hasPdf = entry.hasPdf,
                    chartVariants = entry.chartVariants,
                )
            )
        }

        val response = ChartSetlistResponse(
            setlistId = setlist.id,
            setlistName = setlist.name,
            activeSongIndex = 0,
            songs = summaries,
        )
        return BuiltSetlistPayload(response, charts, pdfFiles, musicXmls, vCharts, vPdfs, vXmls)
    }

    fun exportSetlistToShareFile(setlist: LocalSetlist): File {
        val payload = buildSetlistPayload(setlist)
        val pdfs = payload.pdfFiles.mapValues { (_, f) -> Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) }
        val xmls = payload.musicXmls.mapValues { (_, b) -> Base64.encodeToString(b, Base64.NO_WRAP) }
        val vPdfs = payload.variantPdfFiles.mapValues { (_, f) -> Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) }
        val vXmls = payload.variantMusicXmls.mapValues { (_, b) -> Base64.encodeToString(b, Base64.NO_WRAP) }
        val bundle = JellySetlistBundle(
            setlistId = setlist.id,
            setlistName = setlist.name,
            songs = payload.response.songs,
            charts = payload.charts,
            pdfs = pdfs,
            musicXml = xmls,
            variantCharts = payload.variantCharts,
            variantPdfs = vPdfs,
            variantMusicXml = vXmls,
        )
        val exportDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
        val safeName = setlist.name.replace(Regex("[^A-Za-z0-9 _-]"), "_").trim().ifEmpty { "Setlist" }
        val outFile = File(exportDir, "$safeName.jellyset")
        outFile.writeText(json.encodeToString(bundle), Charsets.UTF_8)
        return outFile
    }
}
