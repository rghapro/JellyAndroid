package com.peanutbutter.jelly.sync

import android.content.Context
import com.peanutbutter.jelly.chartkit.AccidentalPreference
import com.peanutbutter.jelly.chartkit.ChartDisplayMode
import com.peanutbutter.jelly.chartkit.ChordNotationMode
import com.peanutbutter.jelly.chartkit.ChartSetlistResponse
import com.peanutbutter.jelly.chartkit.SongChart
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class StageTheme(val displayName: String) {
    STUDIO("Dark"),
    OLED_BLACK("Black"),
    LIGHT("Light");

    val isDark: Boolean get() = this != LIGHT
}

@Serializable
enum class SectionProgressColorStyle(val displayName: String) {
    NEUTRAL("Neutral"),
    SECTION_COLOR("Section Color");
}

@Serializable
enum class PdfScrollDirection(val displayName: String) {
    VERTICAL("Up / Down"),
    HORIZONTAL("Left / Right");
}

@Serializable
data class MusicianViewSettings(
    val capo: Int = 0,
    val notationMode: ChordNotationMode = ChordNotationMode.CHORDS,
    val displayMode: ChartDisplayMode = ChartDisplayMode.CHORDS_AND_LYRICS,
    val accidentalPreference: AccidentalPreference = AccidentalPreference.AUTO,
    val fontSizeSp: Float = 18f,
    val twoColumnLayout: Boolean = false,
    val splitLongSectionsInSingleColumn: Boolean = true,
    val darkStageTheme: Boolean = true,
    val stageTheme: StageTheme = StageTheme.STUDIO,
    val showAnnotations: Boolean = true,
    val skipSongsWithoutCharts: Boolean = true,
    val locallySkippedSongIds: Set<String> = emptySet(),
    val autoLinkLookaheadBeats: Int = 0,
    val autoSaveSyncedChartsToLibrary: Boolean = true,
    val preferredPartName: String? = null,
    val columnOverridesBySongId: Map<String, Map<String, Int>> = emptyMap(),
    val notationModeOverridesBySongId: Map<String, ChordNotationMode> = emptyMap(),
    val capoBySongId: Map<String, Int> = emptyMap(),
    val invertedPdfSongIds: Set<String> = emptySet(),
    val showSectionProgressFill: Boolean = true,
    val sectionProgressFillIntensity: Float = 8f,
    val sectionProgressColorStyle: SectionProgressColorStyle = SectionProgressColorStyle.NEUTRAL,
    val showBarBeatPill: Boolean = true,
    val showSectionBarPill: Boolean = true,
    val pdfScrollDirection: PdfScrollDirection = PdfScrollDirection.VERTICAL,
    val autoPurgePracticeDays: Int = 3,
) {
    fun effectiveNotationMode(songId: String?): ChordNotationMode {
        if (songId == null) return notationMode
        return notationModeOverridesBySongId[songId] ?: notationMode
    }

    fun withSongNotationMode(songId: String, mode: ChordNotationMode): MusicianViewSettings {
        val nextOverrides = if (mode == notationMode) {
            notationModeOverridesBySongId - songId
        } else {
            notationModeOverridesBySongId + (songId to mode)
        }
        return copy(notationModeOverridesBySongId = nextOverrides)
    }

    fun effectiveCapo(songId: String?): Int {
        if (songId == null) return 0
        return (capoBySongId[songId] ?: 0).coerceIn(0, 7)
    }

    fun withSongCapo(songId: String, fret: Int): MusicianViewSettings {
        val clamped = fret.coerceIn(0, 7)
        val nextMap = if (clamped == 0) {
            capoBySongId - songId
        } else {
            capoBySongId + (songId to clamped)
        }
        return copy(capoBySongId = nextMap)
    }

    fun isPdfInverted(songId: String?): Boolean {
        if (songId == null) return false
        return invertedPdfSongIds.contains(songId)
    }

    fun withPdfInverted(songId: String, inverted: Boolean): MusicianViewSettings {
        val next = if (inverted) invertedPdfSongIds + songId else invertedPdfSongIds - songId
        return copy(invertedPdfSongIds = next)
    }

    fun withStageTheme(theme: StageTheme): MusicianViewSettings {
        return copy(stageTheme = theme, darkStageTheme = theme.isDark)
    }
}

@Serializable
data class InkStroke(
    val points: List<InkPoint>,
    val colorArgb: Long = 0xFFFFB300,
    val strokeWidth: Float = 5f,
)

@Serializable
data class InkPoint(
    val x: Float,
    val y: Float,
)

class OfflineChartStore(context: Context) {
    private val prefs = context.getSharedPreferences("jelly_prefs", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val rootDir: File = File(context.filesDir, "JellyCache").apply { mkdirs() }
    private val chartsDir: File = File(rootDir, "Charts").apply { mkdirs() }
    private val drawingsDir: File = File(rootDir, "Drawings").apply { mkdirs() }

    fun loadSettings(): MusicianViewSettings {
        val raw = prefs.getString("musician_settings", null) ?: return MusicianViewSettings()
        return try {
            val decoded = json.decodeFromString<MusicianViewSettings>(raw)
            val reconciledTheme = if (raw.contains("\"stageTheme\"")) {
                decoded.stageTheme
            } else {
                if (decoded.darkStageTheme) StageTheme.STUDIO else StageTheme.LIGHT
            }
            decoded.copy(
                stageTheme = reconciledTheme,
                darkStageTheme = reconciledTheme.isDark,
                sectionProgressFillIntensity = decoded.sectionProgressFillIntensity.coerceIn(2f, 25f),
            )
        } catch (_: Exception) {
            MusicianViewSettings()
        }
    }

    fun saveSettings(settings: MusicianViewSettings) {
        prefs.edit().putString("musician_settings", json.encodeToString(settings)).apply()
    }

    fun loadLastManualConnection(): Pair<String, Int> {
        val host = prefs.getString("last_host", "") ?: ""
        val port = prefs.getInt("last_port", 8085).let { if (it in 1..65535) it else 8085 }
        return host to port
    }

    fun saveLastManualConnection(host: String, port: Int) {
        prefs.edit().putString("last_host", host).putInt("last_port", port).apply()
    }

    fun saveCachedSetlist(response: ChartSetlistResponse) {
        runCatching {
            File(rootDir, "last_setlist.json").writeText(json.encodeToString(response), Charsets.UTF_8)
        }
    }

    fun loadCachedSetlist(): ChartSetlistResponse? {
        val file = File(rootDir, "last_setlist.json")
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<ChartSetlistResponse>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun saveCachedChart(chart: SongChart, songId: String) {
        runCatching {
            File(chartsDir, "$songId.jellychart").writeText(json.encodeToString(chart), Charsets.UTF_8)
        }
    }

    fun loadCachedChart(songId: String, expectedRevisionHash: String? = null): SongChart? {
        val file = File(chartsDir, "$songId.jellychart")
        if (!file.exists()) return null
        val chart = runCatching {
            json.decodeFromString<SongChart>(file.readText(Charsets.UTF_8))
        }.getOrNull() ?: return null
        if (!expectedRevisionHash.isNullOrEmpty() && chart.revisionHash != expectedRevisionHash) {
            return null
        }
        return chart
    }

    fun saveCachedPdf(data: ByteArray, songId: String) {
        runCatching {
            File(chartsDir, "$songId.pdf").writeBytes(data)
        }
    }

    fun loadCachedPdfFile(songId: String): File? {
        val file = File(chartsDir, "$songId.pdf")
        return if (file.exists()) file else null
    }

    fun saveCachedMusicXml(data: ByteArray, id: String) {
        runCatching {
            File(chartsDir, "$id.musicxml").writeBytes(data)
        }
    }

    fun loadCachedMusicXml(id: String): ByteArray? {
        val file = File(chartsDir, "$id.musicxml")
        return if (file.exists()) runCatching { file.readBytes() }.getOrNull() else null
    }

    fun saveDrawingStrokes(strokes: List<InkStroke>, drawingKey: String) {
        runCatching {
            File(drawingsDir, "$drawingKey.json").writeText(json.encodeToString(strokes), Charsets.UTF_8)
        }
    }

    fun loadDrawingStrokes(drawingKey: String, legacyFallbackSongId: String? = null): List<InkStroke> {
        val file = File(drawingsDir, "$drawingKey.json")
        if (file.exists()) {
            return runCatching {
                json.decodeFromString<List<InkStroke>>(file.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
        }
        if (legacyFallbackSongId != null && legacyFallbackSongId != drawingKey) {
            val legacyFile = File(drawingsDir, "$legacyFallbackSongId.json")
            if (legacyFile.exists()) {
                return runCatching {
                    json.decodeFromString<List<InkStroke>>(legacyFile.readText(Charsets.UTF_8))
                }.getOrDefault(emptyList())
            }
        }
        return emptyList()
    }

    fun clearCachedSetlistAndCharts() {
        runCatching {
            File(rootDir, "last_setlist.json").delete()
            chartsDir.listFiles()?.forEach { it.delete() }
        }
    }
}
