package com.peanutbutter.jelly.chartkit

object ChordProParser {
    fun parse(
        text: String,
        defaultTitle: String = "",
        defaultKey: String = "C",
    ): SongChart {
        var title = defaultTitle
        var artist = ""
        var baseKey = defaultKey

        val sections = mutableListOf<ChartSection>()
        var currentSectionName: String? = null
        var currentLines = mutableListOf<ChartLine>()

        fun flushSection() {
            val trimmedLines = trimLeadingTrailingEmptyLines(currentLines)
            if (trimmedLines.isEmpty() && currentSectionName == null) {
                currentLines = mutableListOf()
                return
            }
            val name = currentSectionName ?: "Verse 1"
            sections.add(ChartSection(name = name, lines = trimmedLines))
            currentSectionName = null
            currentLines = mutableListOf()
        }

        val rawLines = text.replace("\r\n", "\n").replace("\r", "\n").split('\n')

        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()

            // 1. ChordPro directive `{...}`
            if (trimmed.startsWith("{") && trimmed.endsWith("}") && trimmed.length >= 2) {
                val inner = trimmed.substring(1, trimmed.length - 1).trim()
                val (directive, value) = splitDirective(inner)
                when (directive.lowercase()) {
                    "title", "t" -> if (value.isNotEmpty()) title = value
                    "artist" -> if (value.isNotEmpty()) artist = value
                    "subtitle", "st" -> if (artist.isEmpty() && value.isNotEmpty()) artist = value
                    "key" -> {
                        val parsedKey = MusicalKey.parse(value)
                        if (parsedKey != null) {
                            baseKey = parsedKey.displayName
                        } else if (value.isNotEmpty()) {
                            baseKey = value
                        }
                    }
                    "tempo", "bpm", "time", "capo" -> Unit
                    "soc", "start_of_chorus" -> {
                        flushSection()
                        currentSectionName = value.ifEmpty { "Chorus" }
                    }
                    "sov", "start_of_verse" -> {
                        flushSection()
                        currentSectionName = value.ifEmpty { "Verse" }
                    }
                    "sob", "start_of_bridge" -> {
                        flushSection()
                        currentSectionName = value.ifEmpty { "Bridge" }
                    }
                    "eoc", "end_of_chorus", "eov", "end_of_verse", "eob", "end_of_bridge" -> flushSection()
                    "c", "comment", "comment_italic", "ci", "comment_box", "cb" -> {
                        if (value.isNotEmpty()) {
                            if (SectionAbbreviation.looksLikeSectionHeader(value)) {
                                flushSection()
                                currentSectionName = SectionAbbreviation.cleanHeaderName(value)
                            } else {
                                currentLines.add(ChartLine(kind = ChartLineKind.COMMENT, segments = listOf(ChordLyricSegment(lyric = value))))
                            }
                        }
                    }
                }
                continue
            }

            // 2. Empty line
            if (trimmed.isEmpty()) {
                if (currentLines.isNotEmpty()) {
                    currentLines.add(ChartLine(kind = ChartLineKind.EMPTY))
                }
                continue
            }

            // 3. Standalone bracketed section header `[Verse 1]`
            if (trimmed.startsWith("[") && trimmed.endsWith("]") && !trimmed.substring(1, trimmed.length - 1).contains('[')) {
                val inside = trimmed.substring(1, trimmed.length - 1).trim()
                if (ChordParser.parse(inside) == null && SectionAbbreviation.looksLikeSectionHeader(inside)) {
                    flushSection()
                    currentSectionName = SectionAbbreviation.cleanHeaderName(inside)
                    continue
                }
            }

            // 4. Standalone SongSelect / CCLI footer metadata lines
            if (isFooterMetadataLine(trimmed)) {
                continue
            }

            // 5. Content line with inline `[Chord]` tokens
            currentLines.add(parseInlineLine(rawLine))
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

    private fun splitDirective(inner: String): Pair<String, String> {
        val colon = inner.indexOf(':')
        return if (colon >= 0) {
            inner.substring(0, colon).trim() to inner.substring(colon + 1).trim()
        } else {
            inner.trim() to ""
        }
    }

    fun parseInlineLine(line: String): ChartLine {
        val segments = mutableListOf<ChordLyricSegment>()
        var idx = 0
        var pendingChord: String? = null
        var hasAnyChord = false
        var hasNonWhitespaceLyric = false

        while (idx < line.length) {
            if (line[idx] == '[') {
                val closeIdx = line.indexOf(']', startIndex = idx)
                if (closeIdx >= 0) {
                    val chordText = line.substring(idx + 1, closeIdx).trim()
                    pendingChord?.let { segments.add(ChordLyricSegment(chord = it, lyric = "")) }
                    pendingChord = chordText.ifEmpty { null }
                    if (pendingChord != null) hasAnyChord = true
                    idx = closeIdx + 1
                } else {
                    // Unclosed '[' (mid-typing safety): treat remainder as plain lyric text.
                    val rest = line.substring(idx)
                    if (rest.isNotBlank()) hasNonWhitespaceLyric = true
                    segments.add(ChordLyricSegment(chord = pendingChord, lyric = rest))
                    pendingChord = null
                    break
                }
            } else {
                val nextBracket = line.indexOf('[', startIndex = idx).let { if (it < 0) line.length else it }
                val lyricSlice = line.substring(idx, nextBracket)
                if (lyricSlice.isNotBlank()) hasNonWhitespaceLyric = true
                segments.add(ChordLyricSegment(chord = pendingChord, lyric = lyricSlice))
                pendingChord = null
                idx = nextBracket
            }
        }

        pendingChord?.let { segments.add(ChordLyricSegment(chord = it, lyric = "")) }

        if (!hasAnyChord) {
            return ChartLine(kind = ChartLineKind.LYRICS_ONLY, segments = listOf(ChordLyricSegment(lyric = line)))
        }
        if (hasNonWhitespaceLyric) {
            return ChartLine(kind = ChartLineKind.LYRIC_AND_CHORDS, segments = segments)
        }
        return ChartLine(kind = ChartLineKind.CHORDS_ONLY, segments = segments)
    }

    private fun trimLeadingTrailingEmptyLines(lines: List<ChartLine>): List<ChartLine> {
        val result = lines.toMutableList()
        while (result.firstOrNull()?.kind == ChartLineKind.EMPTY) result.removeAt(0)
        while (result.lastOrNull()?.kind == ChartLineKind.EMPTY) result.removeAt(result.lastIndex)
        return result
    }

    private fun isFooterMetadataLine(trimmed: String): Boolean {
        val lower = trimmed.lowercase()
        if (lower.startsWith("ccli song #") || lower.startsWith("ccli license #") || lower.startsWith("©")) {
            return true
        }
        if (lower.contains("for use solely with the songselect") || lower.contains("all rights reserved. www.ccli.com")) {
            return true
        }
        return false
    }
}
