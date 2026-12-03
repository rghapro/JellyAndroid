package com.peanutbutter.jelly.chartkit

object PlainTextChartParser {
    private val trimChars = charArrayOf('|', '/', '\\', '[', ']', '(', ')', '.')
    private val extractTrimChars = charArrayOf('|', '[', ']', '(', ')')

    fun parse(
        text: String,
        defaultTitle: String = "",
        defaultKey: String = "C",
    ): SongChart {
        val rawLines = text.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        var title = defaultTitle
        var artist = ""
        var baseKey = defaultKey

        val sections = mutableListOf<ChartSection>()
        var currentSectionName: String? = null
        var currentLines = mutableListOf<ChartLine>()

        fun flushSection() {
            val trimmed = currentLines.toMutableList()
            while (trimmed.firstOrNull()?.kind == ChartLineKind.EMPTY) trimmed.removeAt(0)
            while (trimmed.lastOrNull()?.kind == ChartLineKind.EMPTY) trimmed.removeAt(trimmed.lastIndex)
            if (trimmed.isEmpty() && currentSectionName == null) {
                currentLines = mutableListOf()
                return
            }
            val name = currentSectionName ?: "Verse 1"
            sections.add(ChartSection(name = name, lines = trimmed))
            currentSectionName = null
            currentLines = mutableListOf()
        }

        var i = 0
        while (i < rawLines.size) {
            val line = rawLines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                if (currentLines.isNotEmpty()) {
                    currentLines.add(ChartLine(kind = ChartLineKind.EMPTY))
                }
                i += 1
                continue
            }

            if (sections.isEmpty() && currentSectionName == null && currentLines.isEmpty()) {
                val meta = parseMetadataLine(trimmed)
                if (meta != null) {
                    when (meta.first) {
                        "title" -> if (meta.second.isNotEmpty()) title = meta.second
                        "artist" -> if (meta.second.isNotEmpty()) artist = meta.second
                        "key" -> {
                            val parsed = MusicalKey.parse(meta.second)
                            if (parsed != null) baseKey = parsed.displayName
                            else if (meta.second.isNotEmpty()) baseKey = meta.second
                        }
                    }
                    i += 1
                    continue
                }
            }

            if (!isChordOnlyLine(line) && SectionAbbreviation.looksLikeSectionHeader(trimmed)) {
                flushSection()
                currentSectionName = SectionAbbreviation.cleanHeaderName(trimmed)
                i += 1
                continue
            }

            if (isChordOnlyLine(line)) {
                val chordPositions = extractChordPositions(line)
                if (i + 1 < rawLines.size) {
                    val nextLine = rawLines[i + 1]
                    val nextTrimmed = nextLine.trim()
                    if (nextTrimmed.isNotEmpty() &&
                        !isChordOnlyLine(nextLine) &&
                        !SectionAbbreviation.looksLikeSectionHeader(nextTrimmed)
                    ) {
                        val merged = mergeChords(chordPositions, overLyrics = nextLine)
                        currentLines.add(ChartLine(kind = ChartLineKind.LYRIC_AND_CHORDS, segments = merged))
                        i += 2
                        continue
                    }
                }
                val chordOnlySegments = chordPositions.map { ChordLyricSegment(chord = it.second, lyric = " ") }
                currentLines.add(ChartLine(kind = ChartLineKind.CHORDS_ONLY, segments = chordOnlySegments))
                i += 1
                continue
            }

            currentLines.add(ChartLine(kind = ChartLineKind.LYRICS_ONLY, segments = listOf(ChordLyricSegment(lyric = line))))
            i += 1
        }

        flushSection()

        return SongChart(
            title = title,
            artist = artist,
            baseKey = baseKey,
            sourceFormat = ChartSourceFormat.STRUCTURED,
            sections = sections,
        ).withRefreshedRevisionHash()
    }

    private fun parseMetadataLine(trimmed: String): Pair<String, String>? {
        val colon = trimmed.indexOf(':')
        if (colon < 0) return null
        val key = trimmed.substring(0, colon).trim().lowercase()
        val value = trimmed.substring(colon + 1).trim()
        if (key !in setOf("title", "artist", "key") || value.isEmpty()) return null
        return key to value
    }

    fun isChordOnlyLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        var chordCount = 0
        for (token in tokens) {
            val cleaned = token.trim(*trimChars)
            if (cleaned.isEmpty()) continue
            val upper = cleaned.uppercase()
            if (upper == "N.C." || upper == "NC" || upper == "X" || upper == "%") {
                chordCount += 1
                continue
            }
            if (isRepeatMarker(upper)) continue
            if (ChordParser.parse(cleaned) == null) return false
            chordCount += 1
        }
        return chordCount > 0
    }

    private fun isRepeatMarker(upperToken: String): Boolean {
        if (upperToken.startsWith("X") && upperToken.length > 1 && upperToken.drop(1).all { it.isDigit() }) return true
        if (upperToken.endsWith("X") && upperToken.length > 1 && upperToken.dropLast(1).all { it.isDigit() }) return true
        return false
    }

    private fun extractChordPositions(line: String): List<Pair<Int, String>> {
        val result = mutableListOf<Pair<Int, String>>()
        var i = 0
        while (i < line.length) {
            if (line[i].isWhitespace()) {
                i += 1
                continue
            }
            val start = i
            while (i < line.length && !line[i].isWhitespace()) i += 1
            val cleaned = line.substring(start, i).trim(*extractTrimChars)
            if (cleaned.isNotEmpty() && (ChordParser.parse(cleaned) != null || cleaned.equals("N.C.", true) || cleaned.equals("NC", true))) {
                result.add(start to cleaned)
            }
        }
        return result
    }

    private fun mergeChords(chords: List<Pair<Int, String>>, overLyrics: String): List<ChordLyricSegment> {
        if (chords.isEmpty()) return listOf(ChordLyricSegment(lyric = overLyrics))
        val segments = mutableListOf<ChordLyricSegment>()
        val firstCol = chords[0].first
        if (firstCol > 0 && overLyrics.isNotEmpty()) {
            val prefixEnd = minOf(firstCol, overLyrics.length)
            segments.add(ChordLyricSegment(chord = null, lyric = overLyrics.substring(0, prefixEnd)))
        }
        for (idx in chords.indices) {
            val col = chords[idx].first
            val chord = chords[idx].second
            val nextCol = if (idx + 1 < chords.size) chords[idx + 1].first else overLyrics.length
            val lyricSlice = if (col < overLyrics.length) {
                val endIdx = minOf(nextCol, overLyrics.length)
                overLyrics.substring(col, endIdx)
            } else {
                ""
            }
            segments.add(ChordLyricSegment(chord = chord, lyric = lyricSlice))
        }
        return segments
    }
}
