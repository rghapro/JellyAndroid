package com.peanutbutter.jelly.practice

import kotlinx.serialization.Serializable

@Serializable
data class PracticeKeyChangePoint(
    val time: Double,
    val effectiveKey: String,
)

@Serializable
data class PracticeTimeSigPoint(
    val time: Double,
    val numerator: Int,
    val denominator: Int,
)

@Serializable
data class PracticeStemDescriptor(
    val id: String,
    val name: String,
    val category: String? = null,
    val isClick: Boolean = false,
    val isGuide: Boolean = false,
    val defaultVolume: Float = 0.80f,
    val defaultPan: Float = 0.0f,
    val fileSizeBytes: Long? = null,
) {
    val displayName: String
        get() = PracticeStemNaming.abbreviatedName(name = name, isClick = isClick, isGuide = isGuide)
}

object PracticeStemNaming {
    private val table: Map<String, String> = mapOf(
        "click track" to "Click",
        "click" to "Click",
        "pad" to "Pad",
        "subclick accent" to "Accent",
        "subclick quarter" to "1/4",
        "subclick 8th" to "1/8",
        "subclick 16th" to "1/16",
        "md" to "MD",
        "cowbell" to "Cowbell",
        "md custom" to "MD Custom",
        "guide (non-dynamic)" to "Guide C",
        "md my voice" to "My Voice",
        "guide (dynamic)" to "Guide",
        "guide" to "Guide",
        "sections" to "Sections",
        "name your track" to "NYT",
        "drums" to "Drums",
        "drums 1" to "Drums 1",
        "drums 2" to "Drums 2",
        "aux drums" to "AuxDrums",
        "drums (live)" to "Drums",
        "aux drums (live)" to "AxDrm(Lv)",
        "percussion" to "Perc",
        "percussion 1" to "Perc 1",
        "percussion 2" to "Perc 2",
        "percussion 3" to "Perc 3",
        "percussion 4" to "Perc 4",
        "perc (live)" to "Perc",
        "perc (live) 1" to "Perc (L1)",
        "perc (live) 2" to "Perc (L2)",
        "loop" to "Loop",
        "loop 1" to "Loop 1",
        "loop 2" to "Loop 2",
        "loop 3" to "Loop 3",
        "loop 4" to "Loop 4",
        "synth loop" to "SynLoop",
        "synth loop 1" to "SynLoop 1",
        "synth loop 2" to "SynLoop 2",
        "fx" to "FX",
        "fx 1" to "FX 1",
        "fx 2" to "FX 2",
        "synth fx" to "SFX",
        "tambourine" to "Tamb",
        "tambourine 1" to "Tamb 1",
        "tambourine 2" to "Tamb 2",
        "suspended cymbals" to "Cymbals",
        "crash cymbals" to "Crsh Cym",
        "shaker" to "Shaker",
        "stomps" to "Stomps",
        "claps" to "Claps",
        "toms" to "Toms",
        "congas" to "Congas",
        "bongo" to "Bongo",
        "djembe" to "Djembe",
        "cajon" to "Cajon",
        "steel drums" to "SD",
        "timbales" to "Timbale",
        "chimes" to "Chimes",
        "bar chimes" to "Bar Chime",
        "beatbox" to "Beatbox",
        "timpani" to "Timp",
        "turntables" to "TT",
        "snaps" to "Snaps",
        "brushes" to "Brushes",
        "sleigh bells" to "SleighBel",
        "bass" to "Bass",
        "bass 1" to "Bass 1",
        "bass 2" to "Bass 2",
        "synth bass" to "SBass",
        "synth bass 1" to "SBass 1",
        "synth bass 2" to "SBass 2",
        "electric bass" to "EBass",
        "acoustic bass" to "ABass",
        "upright bass" to "UBass",
        "double bass" to "Dbl Bass",
        "acoustic guitar" to "AG",
        "acoustic guitar 1" to "AG 1",
        "acoustic guitar 2" to "AG 2",
        "acoustic guitar 3" to "AG 3",
        "acoustic guitars" to "AGs",
        "acoustic guitars group" to "AG Group",
        "electric guitar" to "EG",
        "electric guitar 1" to "EG 1",
        "electric guitar 2" to "EG 2",
        "electric guitar 3" to "EG 3",
        "electric guitar 4" to "EG 4",
        "electric guitars" to "EGs",
        "electric guitars group" to "EGs",
        "piano" to "Piano",
        "piano 1" to "Piano 1",
        "piano 2" to "Piano 2",
        "electric piano" to "EP",
        "electric piano 1" to "EP 1",
        "electric piano 2" to "EP 2",
        "keys" to "Keys",
        "keys 1" to "Keys 1",
        "keys 2" to "Keys 2",
        "keys 3" to "Keys 3",
        "keys 4" to "Keys 4",
        "synth" to "Synth",
        "synth 1" to "Synth 1",
        "synth 2" to "Synth 2",
        "synth 3" to "Synth 3",
        "synth lead" to "Synth Ld",
        "synth pad" to "Synth Pad",
        "synth strings" to "Synth Str",
        "synth horns" to "Synth Hrn",
        "synth bells" to "Synth Bel",
        "organ" to "Organ",
        "b3" to "B3",
        "rhodes" to "Rhodes",
        "wurli" to "Wurli",
        "clav" to "Clav",
        "strings" to "Strings",
        "violin" to "Violin",
        "viola" to "Viola",
        "cello" to "Cello",
        "brass" to "Brass",
        "horns" to "Horns",
        "trumpet" to "Trumpet",
        "trombone" to "Trmb",
        "sax" to "Sax",
        "saxophone" to "Sax",
        "lead vocal" to "LV",
        "lead vocals" to "LV",
        "bgvs" to "BGVS",
        "bgv" to "BGV",
        "background vocals" to "BGVS",
        "choir" to "Choir",
        "vocals" to "Vocals",
        "vocal loop" to "VoxLoop",
        "banjo" to "Banjo",
        "mandolin" to "Mando",
        "ukulele" to "Uke",
        "harp" to "Harp",
        "accordion" to "Accordion",
        "glockenspiel" to "Glock",
        "bells" to "Bells",
        "harmonica" to "Harmnic",
        "vibes" to "Vibes",
        "marimba" to "Marimba",
        "flute" to "Flute",
        "oboe" to "Oboe",
        "clarinet" to "Clarinet",
        "fiddle" to "Fiddle",
        "tuba" to "Tuba",
        "whistle" to "Whistle",
        "bagpipes" to "Pipes",
        "harmonium" to "HM",
        "sitar" to "Sitar",
        "mellotron" to "Mellotr",
        "arps" to "Arps",
        "arps 1" to "Arps 1",
        "arps 2" to "Arps 2",
    )

    private val orderTable: Map<String, Int> = mapOf(
        "click track" to 1, "click" to 1, "pad" to 2, "subclick accent" to 3,
        "subclick quarter" to 4, "subclick 8th" to 5, "subclick 16th" to 6, "md" to 7,
        "cowbell" to 8, "md custom" to 9, "guide (non-dynamic)" to 10, "md my voice" to 11,
        "guide (dynamic)" to 12, "guide" to 12, "sections" to 13, "name your track" to 14,
        "drums" to 15, "drums 1" to 16, "drums 2" to 17, "aux drums" to 18,
        "drums (live)" to 19, "aux drums (live)" to 20, "percussion" to 21,
        "percussion 1" to 22, "percussion 2" to 23, "percussion 3" to 24, "percussion 4" to 25,
        "perc (live)" to 26, "perc (live) 1" to 27, "perc (live) 2" to 28,
        "loop" to 29, "loop 1" to 30, "loop 2" to 31, "loop 3" to 32, "loop 4" to 33,
        "synth loop" to 34, "synth loop 1" to 35, "synth loop 2" to 36,
        "fx" to 37, "fx 1" to 38, "fx 2" to 39, "synth fx" to 40,
        "tambourine" to 41, "tambourine 1" to 42, "tambourine 2" to 43,
        "suspended cymbals" to 44, "crash cymbals" to 45, "shaker" to 46, "stomps" to 47,
        "claps" to 48, "toms" to 49, "congas" to 50, "bongo" to 51, "djembe" to 52,
        "cajon" to 53, "steel drums" to 54, "timbales" to 55, "chimes" to 56,
        "bar chimes" to 57, "beatbox" to 58, "timpani" to 59, "turntables" to 60,
        "snaps" to 61, "brushes" to 62, "sleigh bells" to 63, "janggu" to 64, "gayageum" to 65,
        "bass" to 66, "bass 1" to 67, "bass 2" to 68,
        "synth bass" to 69, "synth bass 1" to 70, "synth bass 2" to 71, "upright bass" to 72,
        "acoustic guitar" to 73, "acoustic guitar 1" to 74, "acoustic guitar 2" to 75, "acoustic guitar 3" to 76,
        "acoustic guitar group" to 77, "acoustic guitars" to 77, "acoustic guitars group" to 77,
        "12 strings" to 78, "cuatro" to 79,
        "mandolin 1" to 80, "mandolin" to 81, "mandolin 2" to 82,
        "bouzouki" to 83, "bouzouk 1" to 84, "bouzouki 2" to 85,
        "dobro 1" to 86, "dobro 2" to 87, "dobro 3" to 88,
        "dulcimer" to 89, "dulcimer 1" to 90, "dulcimer 2" to 91,
        "ukulele" to 92, "ukulele 1" to 93, "ukulele 2" to 94,
        "electric guitar 1" to 95, "electric guitar 2" to 96, "electric guitar 3" to 97, "electric guitar 4" to 98,
        "electric guitar 5" to 99, "electric guitar 6" to 100, "electric guitar 7" to 101, "electric guitar 8" to 102,
        "electric guitar 9" to 103, "electric guitar 10" to 104, "electric guitar 11" to 105, "electric guitar 12" to 106,
        "electric guitar group" to 107, "electric guitars group" to 107, "electric guitars" to 107,
        "electric guitar group 1" to 108, "electric guitar group 2" to 109, "electric guitar" to 110,
        "slide guitar" to 111, "lap steel" to 112, "lap steel 1" to 113, "lap steel 2" to 114,
        "ebow" to 115, "tremolo" to 116, "guitars" to 117,
        "piano" to 118, "piano 1" to 119, "piano 2" to 120, "piano 3" to 121,
        "electric piano" to 122, "electric piano 1" to 122, "electric piano 2" to 122,
        "piano fx" to 123, "cp 70" to 124, "clav" to 125, "rhodes" to 126,
        "mellotron" to 127, "wurli" to 128,
        "organ" to 129, "organ 1" to 130, "organ 2" to 131, "b3" to 129, "theremin" to 132,
        "keys" to 133, "keys 1" to 134, "keys 2" to 135, "keys 3" to 136, "keys 4" to 137,
        "keys 5" to 138, "keys 6" to 139, "keys 7" to 140, "keys 8" to 141, "keys 9" to 142,
        "keys 10" to 143, "keys group" to 144,
        "arps" to 145, "arps 1" to 146, "arps 2" to 147,
        "synth lead" to 148, "synth" to 148, "synth 1" to 148, "synth 2" to 148, "synth 3" to 148,
        "synth strings" to 149, "synth pad" to 150, "synth horns" to 151,
        "synth bells" to 152, "synth group" to 153, "vocoder" to 154,
        "vibes" to 155, "marimba" to 156, "glockenspiel" to 157, "bells" to 158, "harp" to 159,
        "orchestra" to 160, "strings" to 161, "strings 1" to 162, "strings 2" to 163,
        "strings 3" to 164, "strings 4" to 165,
        "violin" to 166, "violin 1" to 167, "violin 2" to 168, "violin 3" to 169,
        "viola" to 170, "viola 1" to 171, "viola 2" to 172, "viola 3" to 173,
        "cello" to 174, "cello 1" to 175, "cello 2" to 176, "cello 3" to 177,
        "double bass" to 178, "double bass 1" to 179, "double bass 2" to 180, "double bass 3" to 181,
        "fiddle" to 182, "horns" to 183, "horns 1" to 184, "horns 2" to 185, "brass" to 186,
        "trumpet" to 187, "trumpet 1" to 188, "trumpet 2" to 189, "trumpet 3" to 190,
        "saxophone" to 191, "sax" to 191, "saxophone 1" to 192, "saxophone 2" to 193, "saxophone 3" to 194,
        "french horn" to 195, "french horn 1" to 196, "french horn 2" to 197, "french horn 3" to 198,
        "trombone" to 199, "trombone 1" to 200, "trombone 2" to 201, "trombone 3" to 202,
        "tuba" to 203, "tuba 1" to 204, "tuba 2" to 205, "tuba 3" to 206,
        "woodwinds" to 207, "flute" to 208, "flute 1" to 209, "flute 2" to 210, "flute 3" to 211,
        "daegeum" to 212, "piri" to 213, "oboe" to 214,
        "clarinet" to 215, "clarinet 1" to 216, "clarinet 2" to 217, "clarinet 3" to 218,
        "accordion" to 219, "accordion 1" to 220, "accordion 2" to 221,
        "banjo" to 222, "banjo 1" to 223, "banjo 2" to 224,
        "guiro" to 225, "harmonium" to 226, "sitar" to 227,
        "guzheng" to 228, "guzheng 1" to 229, "guzheng 2" to 230,
        "rubab" to 231, "lyre" to 232, "whistle" to 233, "bagpipes" to 234, "harmonica" to 235,
        "vocals" to 236, "soprano" to 237, "soprano 1" to 238, "soprano 2" to 239,
        "alto" to 240, "alto 1" to 241, "alto 2" to 242,
        "tenor" to 243, "tenor 1" to 244, "tenor 2" to 245, "tenor 3" to 246, "baritone" to 247,
        "background vocals" to 248, "bgvs" to 248, "bgv" to 248,
        "background vocals 1" to 249, "background vocals 2" to 250, "background vocals 3" to 251,
        "background vocals 4" to 252, "background vocals 5" to 253, "background vocals 6" to 254,
        "choir" to 255, "choir 1" to 256, "choir 2" to 257, "choir 3" to 258,
        "kids" to 259, "oohs" to 260, "oohs 1" to 261, "oohs 2" to 262, "oohs 3" to 263,
        "background vocals fx" to 264, "background vocals fx 1" to 265,
        "background vocals fx 2" to 266, "background vocals fx 3" to 267, "background vocals fx 4" to 268,
        "vocal loop" to 269, "vocal fx" to 270, "voxchop" to 271, "spoken word" to 272,
        "lead vocal" to 273, "lead vocals" to 273, "lead vocal 1" to 274, "lead vocal 2" to 275, "lead vocal 3" to 276,
        "band" to 277, "master" to 278, "stereo click + tracks" to 279,
        "left" to 280, "right" to 281, "tracks" to 282, "original song" to 283,
        "midi out" to 284, "lead sheet" to 286, "full score" to 287, "rhythm" to 288,
    )

    private fun normalizedKey(name: String): String =
        name.trim()
            .lowercase()
            .replace("\u2019", "'")
            .replace("_", " ")
            .replace("-", " ")
            .split(Regex("\\s+"))
            .joinToString(" ")

    fun playbackOrder(name: String, isClick: Boolean = false, isGuide: Boolean = false, category: String? = null): Int {
        if (isClick) return 1
        if (isGuide) return 12
        val key = normalizedKey(name)
        orderTable[key]?.let { return it }
        val catRank = when (category?.lowercase()) {
            "click" -> 0
            "guide" -> 1
            "drums" -> 2
            "percussion" -> 3
            "loops" -> 4
            "fx" -> 5
            "bass" -> 6
            "synth_bass" -> 7
            "acoustic_guitars" -> 8
            "electric_guitars" -> 9
            "piano" -> 10
            "organs" -> 11
            "keys" -> 12
            "arps" -> 13
            "synths" -> 14
            "orchestral" -> 15
            "vocals" -> 16
            else -> 17
        }
        return catRank * 1000
    }

    fun sortStems(stems: List<PracticeStemDescriptor>): List<PracticeStemDescriptor> =
        stems.sortedWith(
            compareBy<PracticeStemDescriptor>(
                { if (it.isClick) 0 else if (it.isGuide) 1 else 2 },
                { playbackOrder(it.name, it.isClick, it.isGuide, it.category) },
                { it.name.lowercase() },
            )
        )

    private val replacements: List<Pair<Regex, String>> = listOf(
        Regex("(?i)^electric\\s+guitars?\\s+group(\\s*\\d+)?$") to "EGs$1",
        Regex("(?i)^electric\\s+guitars?(\\s*\\d+)?$") to "EG$1",
        Regex("(?i)^elec\\.?\\s+guitars?(\\s*\\d+)?$") to "EG$1",
        Regex("(?i)^acoustic\\s+guitars?\\s+group$") to "AG Group",
        Regex("(?i)^acoustic\\s+guitars?(\\s*\\d+)?$") to "AG$1",
        Regex("(?i)^ac\\.?\\s+guitars?(\\s*\\d+)?$") to "AG$1",
        Regex("(?i)^background\\s+vocals?\\s+fx(\\s*\\d+)?$") to "BGVS FX$1",
        Regex("(?i)^background\\s+vocals?(\\s*\\d+)?$") to "BGVS$1",
        Regex("(?i)^lead\\s+vocals?(\\s*\\d+)?$") to "LV$1",
        Regex("(?i)^synth\\s+bass(\\s*\\d+)?$") to "SBass$1",
        Regex("(?i)^electric\\s+piano(\\s*\\d+)?$") to "EP$1",
        Regex("(?i)^percussion(\\s*\\d+)?$") to "Perc$1",
        Regex("(?i)^tambourine(\\s*\\d+)?$") to "Tamb$1",
        Regex("(?i)^saxophone(\\s*\\d+)?$") to "Sax$1",
        Regex("(?i)^trombone(\\s*\\d+)?$") to "Trmb$1",
        Regex("(?i)^french\\s+horn(\\s*\\d+)?$") to "Fr Hrn$1",
        Regex("(?i)^mandolin(\\s*\\d+)?$") to "Mando$1",
        Regex("(?i)^double\\s+bass(\\s*\\d+)?$") to "Dbl Bass$1",
        Regex("(?i)^synth\\s+strings(\\s*\\d+)?$") to "Synth Str$1",
        Regex("(?i)^synth\\s+lead(\\s*\\d+)?$") to "Synth Ld$1",
        Regex("(?i)^synth\\s+horns?(\\s*\\d+)?$") to "Synth Hrn$1",
        Regex("(?i)^synth\\s+bells?(\\s*\\d+)?$") to "Synth Bel$1",
        Regex("(?i)^synth\\s+loop(\\s*\\d+)?$") to "SynLoop$1",
        Regex("(?i)^glockenspiel(\\s*\\d+)?$") to "Glock$1",
    )

    fun abbreviatedName(name: String, isClick: Boolean = false, isGuide: Boolean = false): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            if (isClick) return "Click"
            if (isGuide) return "Guide"
            return "Track"
        }
        val key = normalizedKey(trimmed)
        table[key]?.let { return it }
        for ((regex, template) in replacements) {
            if (regex.containsMatchIn(key)) {
                return regex.replace(key, template).trim()
            }
        }
        return trimmed
    }
}

@Serializable
data class PracticeSongManifest(
    val songId: String,
    val title: String,
    val duration: Double,
    val bpm: Double,
    val originalKey: String,
    val effectiveKey: String,
    val timeSignatureNumerator: Int = 4,
    val timeSignatureDenominator: Int = 4,
    val revisionHash: String? = null,
    val keyChanges: List<PracticeKeyChangePoint> = emptyList(),
    val timeSignatureChanges: List<PracticeTimeSigPoint> = emptyList(),
    val stems: List<PracticeStemDescriptor> = emptyList(),
)

@Serializable
data class PracticeSetManifest(
    val schemaVersion: Int = 1,
    val setlistId: String,
    val setlistName: String,
    val generatedAt: String? = null,
    val songs: List<PracticeSongManifest> = emptyList(),
) {
    fun songManifest(songId: String): PracticeSongManifest? =
        songs.firstOrNull { it.songId.equals(songId, ignoreCase = true) }

    fun songManifest(songId: String, title: String): PracticeSongManifest? =
        songManifest(songId) ?: songs.firstOrNull { it.title.equals(title, ignoreCase = true) }
}

@Serializable
data class PracticePrepareStatus(
    val status: String, // "idle", "preparing", "ready", "error"
    val completedSongs: Int = 0,
    val totalSongs: Int = 0,
    val currentSongTitle: String? = null,
    val errorMessage: String? = null,
)

@Serializable
enum class PracticeAutoMixPreset(val displayName: String) {
    FULL("Full Mix"),
    DRUMS("Drums"),
    BASS("Bass"),
    PIANO("Piano"),
    ACOUSTIC_GUITAR("Acoustic Guitar"),
    ELECTRIC_GUITAR("Electric Guitar"),
    CUSTOM("Custom");

    fun shouldMuteStem(stem: PracticeStemDescriptor): Boolean {
        if (stem.isClick || stem.isGuide) return false
        val n = stem.name.lowercase()
        val cat = (stem.category ?: "").lowercase()
        return when (this) {
            FULL, CUSTOM -> false
            DRUMS -> containsAny(n, listOf("drum", "kick", "snare", "tom", "hat", "cymb", "oh", "perc", "shaker", "tamb", "loop")) ||
                cat == "drums" || cat == "percussion"
            BASS -> containsAny(n, listOf("bass", "sub")) || cat == "bass"
            PIANO -> {
                // Mute only Piano tracks; leave Keys, Synth, Pad, Organ, Rhodes, EP unmuted.
                if (containsAny(n, listOf("keys", "synth", "pad", "organ", "rhodes", "ep", "wurli", "clav"))) {
                    false
                } else {
                    containsAny(n, listOf("piano", "grand", "upright")) || cat == "piano"
                }
            }
            ACOUSTIC_GUITAR -> containsAny(n, listOf("acoustic", "ac gtr", "ac guitar", "ag ", "ag1", "ag2", "ag3")) ||
                n == "ag" || cat == "acoustic"
            ELECTRIC_GUITAR -> {
                if (containsAny(n, listOf("acoustic", "ac gtr", "ac guitar", "ag ", "ag1", "ag2")) || n == "ag") {
                    false
                } else {
                    containsAny(n, listOf("electric", "elec", "eg ", "eg1", "eg2", "eg3", "eg4", "gtr", "guitar")) ||
                        n == "eg" || cat == "electric"
                }
            }
        }
    }

    companion object {
        val selectablePresets: List<PracticeAutoMixPreset> =
            listOf(FULL, DRUMS, BASS, PIANO, ACOUSTIC_GUITAR, ELECTRIC_GUITAR)

        private fun containsAny(haystack: String, needles: List<String>): Boolean =
            needles.any { it in haystack }
    }
}

@Serializable
data class PracticeStemMixState(
    val volume: Float = 0.80f,
    val pan: Float = 0.0f,
    val isMuted: Boolean = false,
    val isSoloed: Boolean = false,
)

@Serializable
data class PracticeSongMixState(
    val masterVolume: Float = 0.80f,
    val playbackSpeed: Double = 1.0,
    val autoMixPreset: PracticeAutoMixPreset = PracticeAutoMixPreset.FULL,
    val stemsById: Map<String, PracticeStemMixState> = emptyMap(),
)

sealed class PracticeDownloadState {
    data object Idle : PracticeDownloadState()
    data class Preparing(val message: String) : PracticeDownloadState()
    data class Downloading(val progress: Float, val detail: String) : PracticeDownloadState()
    data class Completed(val message: String) : PracticeDownloadState()
    data class Failed(val message: String) : PracticeDownloadState()

    val isActive: Boolean
        get() = this is Preparing || this is Downloading
}
