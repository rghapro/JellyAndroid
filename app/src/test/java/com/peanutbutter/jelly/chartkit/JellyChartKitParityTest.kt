package com.peanutbutter.jelly.chartkit

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class JellyChartKitParityTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun readFixture(name: String): String {
        val stream = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")
            ?: error("Missing fixture $name")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun musicalKeyParsingAndTransposition() {
        val g = MusicalKey.parse("G")!!
        assertEquals("G", g.displayName)
        assertFalse(g.shouldUseFlats)
        assertEquals("Ab", g.transposed(1).displayName)
        assertEquals("F", g.transposed(-2).displayName)

        val fSharpMin = MusicalKey.parse("F#m")!!
        assertTrue(fSharpMin.isMinor)
        assertEquals("F#m", fSharpMin.displayName)
        assertEquals("Gm", fSharpMin.transposed(1).displayName)
    }

    @Test
    fun chordParserTranspositionCapoAndNashvilleNumbers() {
        assertNull(ChordParser.parse("Amazing"))
        assertNull(ChordParser.parse("Grace"))
        assertNotNull(ChordParser.parse("F#m7/C#"))

        val keyG = MusicalKey.parse("G")!!
        val keyA = MusicalKey.parse("A")!!
        assertEquals("E", ChordFormatter.formatToken("D", fromKey = keyG, toKey = keyA))
        assertEquals("D", ChordFormatter.formatToken("D", fromKey = keyG, toKey = keyA, capo = 2))
        assertEquals("5/7", ChordFormatter.formatToken("D/F#", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("6m", ChordFormatter.formatToken("Em", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
    }

    @Test
    fun nashvilleFormattedChordParts() {
        val keyG = MusicalKey.parse("G")!!

        val d7 = ChordFormatter.formatTokenParts("D7", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals(FormattedChord(root = "5", quality = "7", bass = null, isNashville = true), d7)
        assertEquals("", d7?.nashvilleBaselineQuality)
        assertEquals("7", d7?.nashvilleSuperscriptQuality)

        val d7Slash = ChordFormatter.formatTokenParts("D7/F#", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals(FormattedChord(root = "5", quality = "7", bass = "7", isNashville = true), d7Slash)
        assertEquals("", d7Slash?.nashvilleBaselineQuality)
        assertEquals("7", d7Slash?.nashvilleSuperscriptQuality)

        val c2 = ChordFormatter.formatTokenParts("C2", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals("4", c2?.root)
        assertEquals("", c2?.nashvilleBaselineQuality)
        assertEquals("2", c2?.nashvilleSuperscriptQuality)

        val em = ChordFormatter.formatTokenParts("Em", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals("6", em?.root)
        assertEquals("m", em?.nashvilleBaselineQuality)
        assertEquals("", em?.nashvilleSuperscriptQuality)

        val em7 = ChordFormatter.formatTokenParts("Em7", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals("6", em7?.root)
        assertEquals("m", em7?.nashvilleBaselineQuality)
        assertEquals("7", em7?.nashvilleSuperscriptQuality)

        val gmaj7 = ChordFormatter.formatTokenParts("Gmaj7", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals("1", gmaj7?.root)
        assertEquals("", gmaj7?.nashvilleBaselineQuality)
        assertEquals("maj7", gmaj7?.nashvilleSuperscriptQuality)

        val dsus4 = ChordFormatter.formatTokenParts("Dsus4", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals("5", dsus4?.root)
        assertEquals("", dsus4?.nashvilleBaselineQuality)
        assertEquals("sus4", dsus4?.nashvilleSuperscriptQuality)

        val d7Chords = ChordFormatter.formatTokenParts("D7", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.CHORDS)
        assertEquals(FormattedChord(root = "D", quality = "7", bass = null, isNashville = false), d7Chords)
        assertEquals("", d7Chords?.nashvilleSuperscriptQuality)
    }

    @Test
    fun nashvilleMajorChordsOnNormallyMinorDegrees() {
        val keyG = MusicalKey.parse("G")!!
        assertEquals("2maj", ChordFormatter.formatToken("A", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("3maj", ChordFormatter.formatToken("B", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("6maj", ChordFormatter.formatToken("E", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("6maj/b2", ChordFormatter.formatToken("E/G#", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("1", ChordFormatter.formatToken("G", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("4", ChordFormatter.formatToken("C", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("5", ChordFormatter.formatToken("D", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("6m", ChordFormatter.formatToken("Em", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS))

        val eMajor = ChordFormatter.formatTokenParts("E", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals(FormattedChord(root = "6", quality = "maj", bass = null, isNashville = true), eMajor)
        assertEquals("maj", eMajor?.nashvilleBaselineQuality)
        assertEquals("", eMajor?.nashvilleSuperscriptQuality)

        val e7 = ChordFormatter.formatTokenParts("E7", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals("6", e7?.root)
        assertEquals("", e7?.nashvilleBaselineQuality)
        assertEquals("7", e7?.nashvilleSuperscriptQuality)

        val emaj7 = ChordFormatter.formatTokenParts("Emaj7", fromKey = keyG, toKey = keyG, notation = ChordNotationMode.NASHVILLE_NUMBERS)
        assertEquals("6", emaj7?.root)
        assertEquals("", emaj7?.nashvilleBaselineQuality)
        assertEquals("maj7", emaj7?.nashvilleSuperscriptQuality)

        val keyEm = MusicalKey.parse("Em")!!
        assertEquals("1maj", ChordFormatter.formatToken("E", fromKey = keyEm, toKey = keyEm, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("4maj", ChordFormatter.formatToken("A", fromKey = keyEm, toKey = keyEm, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("5maj", ChordFormatter.formatToken("B", fromKey = keyEm, toKey = keyEm, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("1m", ChordFormatter.formatToken("Em", fromKey = keyEm, toKey = keyEm, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("3", ChordFormatter.formatToken("G", fromKey = keyEm, toKey = keyEm, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("6", ChordFormatter.formatToken("C", fromKey = keyEm, toKey = keyEm, notation = ChordNotationMode.NASHVILLE_NUMBERS))
        assertEquals("7", ChordFormatter.formatToken("D", fromKey = keyEm, toKey = keyEm, notation = ChordNotationMode.NASHVILLE_NUMBERS))
    }

    @Test
    fun arrangementSectionRefStartBarAndBarCountRoundTrip() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val sec = ArrangementSectionRef(
            id = "11111111-1111-1111-1111-111111111111",
            name = "Chorus",
            startTime = 16.0,
            endTime = 32.0,
            startBar = 9,
            barCount = 8,
        )
        val encoded = json.encodeToString(ArrangementSectionRef.serializer(), sec)
        val decoded = json.decodeFromString(ArrangementSectionRef.serializer(), encoded)
        assertEquals(9, decoded.startBar)
        assertEquals(8, decoded.barCount)

        val legacy = json.decodeFromString(
            ArrangementSectionRef.serializer(),
            """{"id":"11111111-1111-1111-1111-111111111111","name":"Chorus","abbreviation":"C"}"""
        )
        assertNull(legacy.startBar)
        assertNull(legacy.barCount)
    }

    @Test
    fun notePitchTranspositionWrapsAcrossOctaves() {
        assertEquals("C", NotePitch.G.transposed(5).name(false))
        assertEquals("B", NotePitch.C.transposed(-1).name(false))
        assertEquals("C", NotePitch.parse("B#")?.first?.name(false))
        assertEquals("B", NotePitch.parse("Cb")?.first?.name(false))
        val keyG = MusicalKey.parse("G")!!
        val keyF = MusicalKey.parse("F")!!
        assertEquals("D", ChordFormatter.formatToken("E", fromKey = keyG, toKey = keyF))
        assertEquals("F", ChordFormatter.formatToken("G", fromKey = keyG, toKey = keyF))
    }

    @Test
    fun chordProFixtureAndUnclosedBracketSafety() {
        val sample = readFixture("chordpro_sample.cho")
        val chart = ChordProParser.parse(sample)
        assertTrue(chart.title.isNotEmpty())
        assertTrue(chart.sections.isNotEmpty())

        val unclosed = ChordProParser.parse("[G]Hello [C")
        val line = unclosed.sections.first().lines.first()
        assertEquals(ChartLineKind.LYRIC_AND_CHORDS, line.kind)
        assertEquals("G", line.segments.first().chord)
        assertEquals("[C", line.segments.last().lyric)
    }

    @Test
    fun plainTextFixtureAndProseSafety() {
        assertFalse(PlainTextChartParser.isChordOnlyLine("A mighty fortress is our God"))
        assertTrue(PlainTextChartParser.isChordOnlyLine("G   D/F#   Em7   Cadd9"))

        val sample = readFixture("plaintext_sample.txt")
        val chart = PlainTextChartParser.parse(sample)
        assertTrue(chart.sections.isNotEmpty())
    }

    @Test
    fun sectionMapperOccurrenceAwareAndConsecutiveGrouping() {
        val refrainA = ChartSection(name = "Refrain", lines = listOf(ChartLine(kind = ChartLineKind.LYRICS_ONLY, segments = listOf(ChordLyricSegment(lyric = "First")))))
        val refrainB = ChartSection(name = "Refrain", lines = listOf(ChartLine(kind = ChartLineKind.LYRICS_ONLY, segments = listOf(ChordLyricSegment(lyric = "Second")))))
        val verse = ChartSection(name = "Verse 1")
        val chart = SongChart(title = "Test", baseKey = "C", sections = listOf(refrainA, refrainB, verse))

        val r1 = ArrangementSectionRef(name = "Refrain")
        val r2 = ArrangementSectionRef(name = "Refrain")
        val resolved = SectionMapper.resolve(listOf(r1, r2), chart)
        assertEquals(refrainA.id, resolved[0].chartSection?.id)
        assertEquals(refrainB.id, resolved[1].chartSection?.id)

        val singleRefrainChart = SongChart(title = "Test", baseKey = "C", sections = listOf(refrainA, verse))
        val p1 = ArrangementSectionRef(name = "Refrain")
        val p2 = ArrangementSectionRef(name = "Refrain")
        val v1 = ArrangementSectionRef(name = "Verse 1")
        val grouped = SectionMapper.groupConsecutive(SectionMapper.resolve(listOf(p1, p2, v1), singleRefrainChart))
        assertEquals(2, grouped.size)
        assertEquals(2, grouped[0].spanCount)
        assertEquals(0, grouped[0].activePartIndex(p1.id))
        assertEquals(1, grouped[0].activePartIndex(p2.id))
    }

    @Test
    fun trimmedAndSplitSectionSlicing() {
        val lines = (1..4).map { idx ->
            ChartLine(kind = ChartLineKind.LYRICS_ONLY, segments = listOf(ChordLyricSegment(lyric = "Line $idx")))
        }
        val chorus = ChartSection(name = "Chorus", lines = lines)
        val explicitId = "explicit-chorus-id"
        val chart = SongChart(
            title = "Test",
            baseKey = "C",
            sections = listOf(chorus),
            sectionBindings = listOf(
                SectionBinding(
                    arrangementSectionId = explicitId,
                    arrangementSectionName = "Chorus",
                    chartSectionId = chorus.id,
                    startLineIndex = 2,
                    endLineIndex = 3,
                )
            ),
        )

        val splitArr = listOf(
            ArrangementSectionRef(name = "Chorus", trimStartFraction = 0.0, trimEndFraction = 0.5),
            ArrangementSectionRef(name = "Chorus", trimStartFraction = 0.5, trimEndFraction = 1.0),
        )
        val splitGrouped = SectionMapper.groupConsecutive(SectionMapper.resolve(splitArr, chart))
        assertEquals(2, splitGrouped.size)
        assertEquals("1ST HALF", splitGrouped[0].sliceLabel)
        assertEquals(listOf("Line 1", "Line 2"), splitGrouped[0].chartSection?.lines?.map { it.plainLyrics })
        assertEquals("2ND HALF", splitGrouped[1].sliceLabel)
        assertEquals(listOf("Line 3", "Line 4"), splitGrouped[1].chartSection?.lines?.map { it.plainLyrics })

        val overrideArr = listOf(
            ArrangementSectionRef(id = explicitId, name = "Chorus", trimStartFraction = 0.0, trimEndFraction = 0.5),
        )
        val overrideResolved = SectionMapper.resolve(overrideArr, chart)
        assertEquals("LINES 3–4", overrideResolved[0].sliceLabel)
        assertEquals(listOf("Line 3", "Line 4"), overrideResolved[0].chartSection?.lines?.map { it.plainLyrics })

        val jitterArr = listOf(
            ArrangementSectionRef(name = "Chorus", trimStartFraction = 0.0, trimEndFraction = 0.5000010416644965),
            ArrangementSectionRef(name = "Chorus", trimStartFraction = 0.4999989583355037, trimEndFraction = 1.0),
        )
        val jitterGrouped = SectionMapper.groupConsecutive(SectionMapper.resolve(jitterArr, chart))
        assertEquals(2, jitterGrouped.size)
        assertEquals(listOf("Line 1", "Line 2"), jitterGrouped[0].chartSection?.lines?.map { it.plainLyrics })
        assertEquals(listOf("Line 3", "Line 4"), jitterGrouped[1].chartSection?.lines?.map { it.plainLyrics })
    }

    @Test
    fun syncProtocolGoldenFixtureRoundTrip() {
        @Serializable
        data class FixtureEnvelope(
            val hello: ChartClientHello,
            val welcome: ChartServerWelcome,
            val events: List<ChartSyncEvent>,
        )

        val raw = readFixture("sync_events_v1.json")
        val decoded = json.decodeFromString<FixtureEnvelope>(raw)
        assertEquals(ChartClientRole.CHARTS, decoded.hello.role)
        assertEquals(CHART_SYNC_PROTOCOL_VERSION, decoded.welcome.protocolVersion)
        assertEquals(13, decoded.events.size)

        val reencoded = json.encodeToString(FixtureEnvelope.serializer(), decoded)
        val redecoded = json.decodeFromString<FixtureEnvelope>(reencoded)
        assertEquals(decoded, redecoded)
    }

    @Test
    fun songSummaryBackwardsCompatibility() {
        val id = UUID.randomUUID().toString()
        val legacyJson = """{"songId":"$id","title":"Countdown","bpm":120,"originalKey":"C","effectiveKey":"C"}"""
        val decoded = json.decodeFromString<ChartSetlistSongSummary>(legacyJson)
        assertFalse(decoded.skipInCharts)
        assertNull(decoded.transitionType)
        assertNull(decoded.transitionStartTime)
    }
}
