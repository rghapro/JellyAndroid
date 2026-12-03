package com.peanutbutter.jelly.chartkit

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class ArrangementSectionRef(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val abbreviation: String = SectionAbbreviation.abbreviate(name),
    val colorHex: String? = null,
    val startTime: Double? = null,
    val endTime: Double? = null,
)

@Serializable
enum class SectionMatchReason {
    @SerialName("explicitId") EXPLICIT_ID,
    @SerialName("explicitName") EXPLICIT_NAME,
    @SerialName("exactName") EXACT_NAME,
    @SerialName("baseName") BASE_NAME,
    @SerialName("abbreviation") ABBREVIATION,
    @SerialName("unbound") UNBOUND,
}

data class ResolvedChartSection(
    val arrangementSection: ArrangementSectionRef,
    val chartSection: ChartSection?,
    val matchReason: SectionMatchReason,
) {
    val id: String get() = arrangementSection.id
}

data class GroupedChartSection(
    val arrangementSections: List<ArrangementSectionRef>,
    val chartSection: ChartSection?,
    val matchReason: SectionMatchReason,
) {
    init {
        require(arrangementSections.isNotEmpty()) { "GroupedChartSection requires at least one arrangementSection" }
    }

    val primaryArrangementSection: ArrangementSectionRef get() = arrangementSections[0]
    val id: String get() = primaryArrangementSection.id
    val arrangementSectionIds: List<String> get() = arrangementSections.map { it.id }
    val spanCount: Int get() = arrangementSections.size

    fun contains(arrangementSectionId: String?): Boolean =
        arrangementSectionId != null && arrangementSections.any { it.id == arrangementSectionId }

    fun activePartIndex(forArrangementSectionId: String?): Int? {
        if (forArrangementSectionId == null) return null
        val idx = arrangementSections.indexOfFirst { it.id == forArrangementSectionId }
        return if (idx >= 0) idx else null
    }
}

object SectionAbbreviation {
    private val knownHeaderPrefixes = listOf(
        "count in", "count-in", "count off", "count-off", "click",
        "intro", "verse", "pre-chorus", "pre chorus", "prechorus",
        "post-chorus", "post chorus", "postchorus", "chorus",
        "bridge", "interlude", "instrumental", "turnaround", "turn around",
        "vamp", "tag", "outro", "ending", "solo", "refrain", "passage",
        "breakdown", "acapella", "a cappella", "channel", "rap",
    )

    fun abbreviate(name: String): String {
        val trimmed = name.trim()
        val lower = trimmed.lowercase()
        val digits = trimmed.filter { it.isDigit() }

        return when {
            lower.startsWith("count") || lower.contains("count off") || lower.contains("count in") ||
                lower == "cnt" || lower.startsWith("cnt") || lower == "co" -> "Co"
            lower.startsWith("click") || lower == "cl" -> "Cl"
            lower.startsWith("intro") || lower == "in" ||
                (lower.startsWith("in") && !lower.startsWith("inst") && !lower.startsWith("inter")) || lower == "i" ->
                if (digits.isEmpty()) "I" else "I$digits"
            lower.startsWith("turnaround") || lower.startsWith("turn around") || lower == "ta" || lower.startsWith("ta") ->
                if (digits.isEmpty()) "Ta" else "Ta$digits"
            lower.startsWith("interlude") || lower == "int" ||
                (lower.startsWith("int") && !lower.startsWith("intro")) || lower == "it" || lower.startsWith("it") ->
                if (digits.isEmpty()) "It" else "It$digits"
            lower.startsWith("instrumental") || lower == "inst" || lower.startsWith("inst") || lower == "is" || lower.startsWith("is") ->
                if (digits.isEmpty()) "Is" else "Is$digits"
            lower.startsWith("vamp") || lower == "vmp" || lower.startsWith("vmp") || lower == "vp" || lower.startsWith("vp") ->
                if (digits.isEmpty()) "Vp" else "Vp$digits"
            lower.startsWith("tag") || lower == "tg" || lower.startsWith("tg") ->
                if (digits.isEmpty()) "Tg" else "Tg$digits"
            lower.startsWith("outro") || lower == "out" || lower.startsWith("out") || lower == "o" ->
                if (digits.isEmpty()) "O" else "O$digits"
            lower.startsWith("ending") || lower == "end" || lower.startsWith("end") || lower == "e" ->
                if (digits.isEmpty()) "E" else "E$digits"
            lower.startsWith("solo") || lower == "s" ->
                if (digits.isEmpty()) "S" else "S$digits"
            lower.startsWith("pre-chorus") || lower.startsWith("pre chorus") || lower.startsWith("prechorus") ||
                lower.startsWith("pre") || lower == "pc" || lower.startsWith("pc") ->
                if (digits.isEmpty()) "Pc" else "Pc$digits"
            lower.startsWith("post-chorus") || lower.startsWith("post chorus") || lower.startsWith("postchorus") ||
                lower.startsWith("post") || lower == "po" || lower.startsWith("po") ->
                if (digits.isEmpty()) "Po" else "Po$digits"
            lower.startsWith("chorus") || lower == "c" || (lower.startsWith("c") && digits.isNotEmpty() && trimmed.length <= 3) ->
                if (digits.isEmpty()) "C" else "C$digits"
            lower.startsWith("verse") || lower == "v" || (lower.startsWith("v") && digits.isNotEmpty() && trimmed.length <= 3) ->
                if (digits.isEmpty()) "V" else "V$digits"
            lower.startsWith("bridge") || lower == "br" || lower.startsWith("br") || lower == "b" ||
                (lower.startsWith("b") && digits.isNotEmpty() && trimmed.length <= 3) ->
                if (digits.isEmpty()) "B" else "B$digits"
            lower.startsWith("refrain") || lower == "rf" || lower.startsWith("rf") ->
                if (digits.isEmpty()) "Rf" else "Rf$digits"
            lower.startsWith("passage") || lower == "pa" || lower.startsWith("pa") ->
                if (digits.isEmpty()) "Pa" else "Pa$digits"
            trimmed.length <= 3 -> trimmed.replaceFirstChar { it.titlecase() }
            else -> {
                val prefixLetters = trimmed.take(2).lowercase().replaceFirstChar { it.titlecase() }
                if (digits.isEmpty()) prefixLetters else "$prefixLetters$digits"
            }
        }
    }

    fun cleanHeaderName(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("[") && s.endsWith("]") && s.length >= 2) {
            s = s.substring(1, s.length - 1)
        } else if (s.startsWith("(") && s.endsWith(")") && s.length >= 2) {
            s = s.substring(1, s.length - 1)
        }
        if (s.endsWith(":")) s = s.dropLast(1)
        return s.trim()
    }

    fun looksLikeSectionHeader(raw: String): Boolean {
        val cleaned = cleanHeaderName(raw)
        if (cleaned.isEmpty() || cleaned.length > 48) return false
        val lower = cleaned.lowercase()
        for (prefix in knownHeaderPrefixes) {
            if (lower == prefix || lower.startsWith("$prefix ") || lower.startsWith("$prefix-")) return true
            if (lower.startsWith(prefix) && lower.drop(prefix.length).all { it.isDigit() }) return true
        }
        if (cleaned.length <= 4 && lower.first() in setOf('v', 'c', 'b', 'i', 'o', 'e') &&
            cleaned.drop(1).all { it.isDigit() }
        ) {
            return true
        }
        return false
    }

    fun normalizedBaseName(raw: String): String {
        var working = cleanHeaderName(raw)
        while (true) {
            val open = working.indexOf('(')
            val close = if (open >= 0) working.indexOf(')', startIndex = open) else -1
            if (open < 0 || close < 0) break
            working = working.removeRange(open, close + 1)
        }
        working = working.lowercase().replace('-', ' ').trim()
        while (working.isNotEmpty() && (working.last().isDigit() || working.last().isWhitespace())) {
            working = working.dropLast(1)
        }
        return working
    }
}

object SectionMapper {
    fun resolve(
        arrangementSections: List<ArrangementSectionRef>,
        chart: SongChart,
    ): List<ResolvedChartSection> {
        val chartById = chart.sections.associateBy { it.id }
        val occurrenceCounts = mutableMapOf<String, Int>()

        fun pickOccurrence(key: String, candidates: List<ChartSection>): ChartSection? {
            if (candidates.isEmpty()) return null
            val idx = occurrenceCounts[key] ?: 0
            occurrenceCounts[key] = idx + 1
            return candidates[minOf(idx, candidates.lastIndex)]
        }

        return arrangementSections.map { arrSec ->
            // 1. Explicit ID binding
            chart.sectionBindings.firstOrNull { it.arrangementSectionId == arrSec.id }
                ?.let { chartById[it.chartSectionId] }
                ?.let { return@map ResolvedChartSection(arrSec, it, SectionMatchReason.EXPLICIT_ID) }

            // 2. Explicit name binding
            val arrNormExact = normalizeExact(arrSec.name)
            chart.sectionBindings.firstOrNull { normalizeExact(it.arrangementSectionName) == arrNormExact }
                ?.let { chartById[it.chartSectionId] }
                ?.let { return@map ResolvedChartSection(arrSec, it, SectionMatchReason.EXPLICIT_NAME) }

            // 3. Exact normalized name match (occurrence-aware)
            val exactMatches = chart.sections.filter { normalizeExact(it.name) == arrNormExact }
            pickOccurrence("exact:$arrNormExact", exactMatches)?.let {
                return@map ResolvedChartSection(arrSec, it, SectionMatchReason.EXACT_NAME)
            }

            // 4. Base-name match
            val arrBase = SectionAbbreviation.normalizedBaseName(arrSec.name)
            if (arrBase.isNotEmpty()) {
                val baseMatches = chart.sections.filter { SectionAbbreviation.normalizedBaseName(it.name) == arrBase }
                pickOccurrence("base:$arrBase", baseMatches)?.let {
                    return@map ResolvedChartSection(arrSec, it, SectionMatchReason.BASE_NAME)
                }
            }

            // 5. Abbreviation match
            val arrAbbr = arrSec.abbreviation.lowercase()
            val arrAbbrBase = arrAbbr.filter { !it.isDigit() }
            val abbrMatches = chart.sections.filter { it.abbreviation.lowercase() == arrAbbr }
            pickOccurrence("abbr:$arrAbbr", abbrMatches)?.let {
                return@map ResolvedChartSection(arrSec, it, SectionMatchReason.ABBREVIATION)
            }
            if (arrAbbrBase.isNotEmpty()) {
                val abbrBaseMatches = chart.sections.filter {
                    it.abbreviation.lowercase().filter { ch -> !ch.isDigit() } == arrAbbrBase
                }
                pickOccurrence("abbrBase:$arrAbbrBase", abbrBaseMatches)?.let {
                    return@map ResolvedChartSection(arrSec, it, SectionMatchReason.ABBREVIATION)
                }
            }

            // 6. Unbound
            ResolvedChartSection(arrSec, null, SectionMatchReason.UNBOUND)
        }
    }

    fun groupConsecutive(resolved: List<ResolvedChartSection>): List<GroupedChartSection> {
        val groups = mutableListOf<GroupedChartSection>()
        for (item in resolved) {
            val last = groups.lastOrNull()
            val lastChartId = last?.chartSection?.id
            val curChartId = item.chartSection?.id
            if (last != null && lastChartId != null && lastChartId == curChartId) {
                groups[groups.lastIndex] = GroupedChartSection(
                    arrangementSections = last.arrangementSections + item.arrangementSection,
                    chartSection = last.chartSection,
                    matchReason = last.matchReason,
                )
            } else {
                groups.add(
                    GroupedChartSection(
                        arrangementSections = listOf(item.arrangementSection),
                        chartSection = item.chartSection,
                        matchReason = item.matchReason,
                    )
                )
            }
        }
        return groups
    }

    private fun normalizeExact(raw: String): String =
        SectionAbbreviation.cleanHeaderName(raw)
            .lowercase()
            .replace('-', ' ')
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}
