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
