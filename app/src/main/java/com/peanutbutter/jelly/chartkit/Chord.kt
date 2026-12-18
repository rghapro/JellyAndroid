package com.peanutbutter.jelly.chartkit

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ChordNotationMode {
    @SerialName("chords") CHORDS,
    @SerialName("nashvilleNumbers") NASHVILLE_NUMBERS,
}

@Serializable
enum class ChartDisplayMode {
    @SerialName("chordsAndLyrics") CHORDS_AND_LYRICS,
    @SerialName("chordsOnly") CHORDS_ONLY,
    @SerialName("lyricsOnly") LYRICS_ONLY,
}

@Serializable
data class ParsedChord(
    val root: NotePitch,
    val quality: String = "",
    val bass: NotePitch? = null,
    val originalText: String = "${root.name(false)}$quality${bass?.let { "/${it.name(false)}" } ?: ""}",
)

object ChordParser {
    private val qualityKeywords = listOf("maj", "min", "dim", "aug", "sus", "add", "dom", "no")
    private val qualityChars = setOf('m', 'M', '#', 'b', '♯', '♭', '+', '-', '°', 'ø', '(', ')', ' ')

    fun parse(raw: String): ParsedChord? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val slashParts = trimmed.split('/')
        if (slashParts.size > 2) return null

        val mainPart = slashParts[0]
        if (mainPart.isEmpty()) return null

        var bassPitch: NotePitch? = null
        if (slashParts.size == 2) {
            val bassStr = slashParts[1]
            val parsedBass = NotePitch.parse(bassStr) ?: return null
            bassPitch = parsedBass.first
        }

        val firstChar = mainPart.firstOrNull() ?: return null
        if (firstChar !in 'A'..'G') return null

        val rootLen = if (mainPart.length >= 2 && mainPart[1] in setOf('#', 'b', '♯', '♭')) 2 else 1
        val rootToken = mainPart.substring(0, rootLen)
        val parsedRoot = NotePitch.parse(rootToken) ?: return null

        val quality = mainPart.substring(rootLen)
        if (!isValidQuality(quality)) return null

        return ParsedChord(root = parsedRoot.first, quality = quality, bass = bassPitch, originalText = trimmed)
    }

    private fun isValidQuality(quality: String): Boolean {
        if (quality.isEmpty()) return true
        var idx = 0
        while (idx < quality.length) {
            val lowerRemaining = quality.substring(idx).lowercase()
            var matched = false
            for (kw in qualityKeywords) {
                if (lowerRemaining.startsWith(kw)) {
                    idx += kw.length
                    matched = true
                    break
                }
            }
            if (matched) continue

            val ch = quality[idx]
            if (ch.isDigit() || ch in qualityChars) {
                idx += 1
                continue
            }
            return false
        }
        return true
    }
}

data class FormattedChord(
    val root: String,
    val quality: String = "",
    val bass: String? = null,
    val isNashville: Boolean = false,
) {
    val nashvilleBaselineQuality: String
        get() {
            if (!isNashville) return quality
            if (quality == "m") return "m"
            if (quality == "maj") return "maj"
            val lower = quality.lowercase()
            if (quality.startsWith("m") && !lower.startsWith("maj") && !lower.startsWith("min")) {
                return "m"
            }
            return ""
        }

    val nashvilleSuperscriptQuality: String
        get() {
            if (!isNashville) return ""
            val base = nashvilleBaselineQuality
            return quality.drop(base.length)
        }

    val plainText: String
        get() = "$root$quality${bass?.let { "/$it" } ?: ""}"
}

object ChordFormatter {
    private val majorScaleDegrees = mapOf(
        0 to "1", 1 to "b2", 2 to "2", 3 to "b3",
        4 to "3", 5 to "4", 6 to "#4", 7 to "5",
        8 to "b6", 9 to "6", 10 to "b7", 11 to "7",
    )

    private val minorScaleDegrees = mapOf(
        0 to "1", 1 to "b2", 2 to "2", 3 to "3",
        4 to "#3", 5 to "4", 6 to "#4", 7 to "5",
        8 to "6", 9 to "#6", 10 to "7", 11 to "#7",
    )

    private val majorKeyMinorDegrees = setOf("2", "3", "6")
    private val minorKeyMinorDegrees = setOf("1", "4", "5")

    fun formatParts(
        chord: ParsedChord,
        fromKey: MusicalKey,
        toKey: MusicalKey,
        capo: Int = 0,
        notation: ChordNotationMode = ChordNotationMode.CHORDS,
        accidentalPreference: AccidentalPreference = AccidentalPreference.AUTO,
    ): FormattedChord {
        return when (notation) {
            ChordNotationMode.NASHVILLE_NUMBERS -> {
                val table = if (fromKey.isMinor) minorScaleDegrees else majorScaleDegrees
                val rootDegree = table[fromKey.root.semitonesTo(chord.root)] ?: "1"
                val bassDegree = chord.bass?.let { bass ->
                    table[fromKey.root.semitonesTo(bass)] ?: "1"
                }
                val minorDegrees = if (fromKey.isMinor) minorKeyMinorDegrees else majorKeyMinorDegrees
                val effectiveQuality = if (chord.quality.isEmpty() && rootDegree in minorDegrees) "maj" else chord.quality
                FormattedChord(
                    root = rootDegree,
                    quality = effectiveQuality,
                    bass = bassDegree,
                    isNashville = true,
                )
            }
            ChordNotationMode.CHORDS -> {
                val shift = fromKey.semitonesTo(toKey) - capo
                val effectiveDisplayKey = toKey.transposed(bySemitones = -capo)
                val preferFlats = when (accidentalPreference) {
                    AccidentalPreference.FLATS -> true
                    AccidentalPreference.SHARPS -> false
                    AccidentalPreference.AUTO -> effectiveDisplayKey.shouldUseFlats
                }
                val newRoot = chord.root.transposed(shift).name(preferFlats = preferFlats)
                val newBass = chord.bass?.let { it.transposed(shift).name(preferFlats = preferFlats) }
                FormattedChord(
                    root = newRoot,
                    quality = chord.quality,
                    bass = newBass,
                    isNashville = false,
                )
            }
        }
    }

    fun formatTokenParts(
        rawChord: String,
        fromKey: MusicalKey,
        toKey: MusicalKey,
        capo: Int = 0,
        notation: ChordNotationMode = ChordNotationMode.CHORDS,
        accidentalPreference: AccidentalPreference = AccidentalPreference.AUTO,
    ): FormattedChord? {
        val parsed = ChordParser.parse(rawChord) ?: return null
        return formatParts(parsed, fromKey, toKey, capo, notation, accidentalPreference)
    }

    fun format(
        chord: ParsedChord,
        fromKey: MusicalKey,
        toKey: MusicalKey,
        capo: Int = 0,
        notation: ChordNotationMode = ChordNotationMode.CHORDS,
        accidentalPreference: AccidentalPreference = AccidentalPreference.AUTO,
    ): String = formatParts(chord, fromKey, toKey, capo, notation, accidentalPreference).plainText

    fun formatToken(
        rawChord: String,
        fromKey: MusicalKey,
        toKey: MusicalKey,
        capo: Int = 0,
        notation: ChordNotationMode = ChordNotationMode.CHORDS,
        accidentalPreference: AccidentalPreference = AccidentalPreference.AUTO,
    ): String {
        val parsed = ChordParser.parse(rawChord) ?: return rawChord
        return format(parsed, fromKey, toKey, capo, notation, accidentalPreference)
    }
}
