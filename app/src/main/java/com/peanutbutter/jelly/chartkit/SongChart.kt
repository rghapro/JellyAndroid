package com.peanutbutter.jelly.chartkit

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.util.UUID

@Serializable
enum class ChartSourceFormat {
    @SerialName("structured") STRUCTURED,
    @SerialName("pdf") PDF,
    @SerialName("musicXml") MUSIC_XML,
}

@Serializable
enum class ChartInstrumentRole(val displayName: String) {
    @SerialName("chordChart") CHORD_CHART("Chord Chart"),
    @SerialName("leadSheet") LEAD_SHEET("Lead Sheet"),
    @SerialName("piano") PIANO("Piano"),
    @SerialName("keys") KEYS("Keys"),
    @SerialName("vocals") VOCALS("Vocals"),
    @SerialName("acousticGuitar") ACOUSTIC_GUITAR("Acoustic Guitar"),
    @SerialName("electricGuitar") ELECTRIC_GUITAR("Electric Guitar"),
    @SerialName("bass") BASS("Bass"),
    @SerialName("drums") DRUMS("Drums"),
    @SerialName("brass") BRASS("Brass"),
    @SerialName("strings") STRINGS("Strings"),
    @SerialName("other") OTHER("Other"),
}

@Serializable
data class MusicXmlSectionAnchor(
    val arrangementSectionId: String? = null,
    val arrangementSectionName: String,
    val startMeasure: Int,
    val endMeasure: Int? = null,
)

@Serializable
data class ChordLyricSegment(
    val chord: String? = null,
    val lyric: String = "",
)

@Serializable
enum class ChartLineKind {
    @SerialName("lyricAndChords") LYRIC_AND_CHORDS,
    @SerialName("chordsOnly") CHORDS_ONLY,
    @SerialName("lyricsOnly") LYRICS_ONLY,
    @SerialName("comment") COMMENT,
    @SerialName("empty") EMPTY,
}

@Serializable
data class ChartLine(
    val id: String = UUID.randomUUID().toString(),
    val kind: ChartLineKind,
    val segments: List<ChordLyricSegment> = emptyList(),
) {
    val plainLyrics: String
        get() = segments.joinToString(separator = "") { it.lyric }
}

@Serializable
data class ChartSection(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val abbreviation: String = SectionAbbreviation.abbreviate(name),
    val lines: List<ChartLine> = emptyList(),
)

@Serializable
data class SectionBinding(
    val arrangementSectionId: String? = null,
    val arrangementSectionName: String,
    val chartSectionId: String,
    val startLineIndex: Int? = null,
    val endLineIndex: Int? = null,
)

@Serializable
data class PDFSectionAnchor(
    val chartSectionId: String,
    val pageIndex: Int,
    val normalizedY: Double,
)

@Serializable
data class SongChart(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val artist: String = "",
    val baseKey: String = "C",
    val sourceFormat: ChartSourceFormat = ChartSourceFormat.STRUCTURED,
    val sections: List<ChartSection> = emptyList(),
    val sectionBindings: List<SectionBinding> = emptyList(),
    val pdfFilename: String? = null,
    val pdfSectionAnchors: List<PDFSectionAnchor> = emptyList(),
    val musicXmlFilename: String? = null,
    val musicXmlSectionAnchors: List<MusicXmlSectionAnchor> = emptyList(),
    val hiddenPartIds: List<String> = emptyList(),
    val cutMeasures: List<Int> = emptyList(),
    val revisionHash: String = "",
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        fun computeRevisionHash(
            title: String,
            artist: String,
            baseKey: String,
            sourceFormat: ChartSourceFormat,
            sections: List<ChartSection>,
            sectionBindings: List<SectionBinding>,
            pdfFilename: String?,
            pdfSectionAnchors: List<PDFSectionAnchor>,
        ): String {
            val sb = StringBuilder()
            sb.append(title).append('|').append(artist).append('|').append(baseKey).append('|')
                .append(sourceFormat.name.lowercase()).append('|')
            for (sec in sections) {
                sb.append(sec.name).append(':')
                for (line in sec.lines) {
                    sb.append(line.kind.name).append('[')
                    for (seg in line.segments) {
                        sb.append(seg.chord ?: "").append('=').append(seg.lyric).append(';')
                    }
                    sb.append(']')
                }
                sb.append('|')
            }
            for (b in sectionBindings) {
                sb.append(b.arrangementSectionId ?: "").append(':')
                    .append(b.arrangementSectionName).append("->")
                    .append(b.chartSectionId).append('|')
            }
            sb.append(pdfFilename ?: "").append('|')
            for (a in pdfSectionAnchors) {
                sb.append(a.chartSectionId).append('@').append(a.pageIndex).append(':').append(a.normalizedY).append('|')
            }
            val digest = MessageDigest.getInstance("SHA-256").digest(sb.toString().toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    fun withRefreshedRevisionHash(): SongChart = copy(
        revisionHash = computeRevisionHash(
            title = title,
            artist = artist,
            baseKey = baseKey,
            sourceFormat = sourceFormat,
            sections = sections,
            sectionBindings = sectionBindings,
            pdfFilename = pdfFilename,
            pdfSectionAnchors = pdfSectionAnchors,
        )
    )
}
