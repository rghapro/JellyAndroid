package com.peanutbutter.jelly.chartkit

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AccidentalPreference {
    @SerialName("auto") AUTO,
    @SerialName("flats") FLATS,
    @SerialName("sharps") SHARPS,
}

@Serializable
@JvmInline
value class NotePitch private constructor(val rawValue: Int) {
    companion object {
        val C = NotePitch(0)
        val C_SHARP = NotePitch(1)
        val D = NotePitch(2)
        val E_FLAT = NotePitch(3)
        val E = NotePitch(4)
        val F = NotePitch(5)
        val F_SHARP = NotePitch(6)
        val G = NotePitch(7)
        val A_FLAT = NotePitch(8)
        val A = NotePitch(9)
        val B_FLAT = NotePitch(10)
        val B = NotePitch(11)

        val flatNames = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
        val sharpNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        fun of(semitone: Int): NotePitch {
            val mod = semitone % 12
            return NotePitch(if (mod < 0) mod + 12 else mod)
        }

        operator fun invoke(semitone: Int): NotePitch = of(semitone)

        fun parse(token: String): Triple<NotePitch, Boolean, Boolean>? {
            val trimmed = token.trim()
            val first = trimmed.firstOrNull() ?: return null
            val base = when (first) {
                'C' -> 0
                'D' -> 2
                'E' -> 4
                'F' -> 5
                'G' -> 7
                'A' -> 9
                'B' -> 11
                else -> return null
            }
            val rest = trimmed.drop(1)
            return when (rest) {
                "" -> Triple(of(base), false, false)
                "#", "♯" -> Triple(of(base + 1), false, true)
                "b", "♭" -> Triple(of(base - 1), true, false)
                else -> null
            }
        }
    }

    fun transposed(bySemitones: Int): NotePitch = of(rawValue + bySemitones)

    fun semitonesTo(other: NotePitch): Int {
        val diff = (other.rawValue - rawValue) % 12
        return if (diff < 0) diff + 12 else diff
    }

    fun name(preferFlats: Boolean): String {
        val idx = ((rawValue % 12) + 12) % 12
        return if (preferFlats) flatNames[idx] else sharpNames[idx]
    }
}

@Serializable
data class MusicalKey(
    val root: NotePitch,
    val isMinor: Boolean = false,
    val preferredAccidental: AccidentalPreference = AccidentalPreference.AUTO,
) {
    val shouldUseFlats: Boolean
        get() = when (preferredAccidental) {
            AccidentalPreference.FLATS -> true
            AccidentalPreference.SHARPS -> false
            AccidentalPreference.AUTO -> if (isMinor) {
                root.rawValue in setOf(2, 7, 0, 5, 10, 3)
            } else {
                root.rawValue in setOf(5, 10, 3, 8, 1, 6)
            }
        }

    val displayName: String
        get() {
            val rootName = root.name(preferFlats = shouldUseFlats)
            return if (isMinor) "${rootName}m" else rootName
        }

    fun transposed(bySemitones: Int): MusicalKey {
        if (bySemitones == 0) return this
        return MusicalKey(root = root.transposed(bySemitones), isMinor = isMinor, preferredAccidental = AccidentalPreference.AUTO)
    }

    fun semitonesTo(other: MusicalKey): Int = root.semitonesTo(other.root)

    companion object {
        fun parse(raw: String): MusicalKey? {
            var working = raw.trim()
            if (working.isEmpty()) return null
            if (working.lowercase().startsWith("key of ")) {
                working = working.drop(7).trim()
            }
            if (working.isEmpty()) return null

            var isMinor = false
            val lower = working.lowercase()
            when {
                lower.endsWith(" minor") -> {
                    isMinor = true
                    working = working.dropLast(6).trim()
                }
                lower.endsWith(" min") -> {
                    isMinor = true
                    working = working.dropLast(4).trim()
                }
                lower.endsWith(" major") -> {
                    working = working.dropLast(6).trim()
                }
                lower.endsWith(" maj") -> {
                    working = working.dropLast(4).trim()
                }
                lower.endsWith("m") && working.length >= 2 -> {
                    isMinor = true
                    working = working.dropLast(1).trim()
                }
            }

            val first = working.firstOrNull() ?: return null
            val normalizedNote = first.uppercaseChar() + working.drop(1)
            val (pitch, hadFlat, hadSharp) = NotePitch.parse(normalizedNote) ?: return null
            val pref = when {
                hadFlat -> AccidentalPreference.FLATS
                hadSharp -> AccidentalPreference.SHARPS
                else -> AccidentalPreference.AUTO
            }
            return MusicalKey(root = pitch, isMinor = isMinor, preferredAccidental = pref)
        }
    }
}
