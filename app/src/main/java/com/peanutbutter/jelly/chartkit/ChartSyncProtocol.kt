package com.peanutbutter.jelly.chartkit

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

const val CHART_SYNC_PROTOCOL_VERSION = 1

@Serializable
enum class ChartClientRole {
    @SerialName("charts") CHARTS,
}

@Serializable
data class ChartClientHello(
    val type: String = "hello",
    val role: ChartClientRole = ChartClientRole.CHARTS,
    val deviceName: String,
    val protocolVersion: Int = CHART_SYNC_PROTOCOL_VERSION,
    val passcode: String? = null,
)

@Serializable
data class ChartServerWelcome(
    val type: String = "welcome",
    val protocolVersion: Int = CHART_SYNC_PROTOCOL_VERSION,
    val hostName: String,
    val peerUUID: String,
    val setlistId: String,
    val activeSongIndex: Int,
)

@Serializable
data class DirectionalCueSummary(
    val id: String,
    val time: Double,
    val label: String,
    val sectionId: String? = null,
)

@Serializable
data class ChartVariantSummary(
    val id: String,
    val name: String,
    val instrumentRole: ChartInstrumentRole = ChartInstrumentRole.CHORD_CHART,
    val sourceFormat: ChartSourceFormat = ChartSourceFormat.STRUCTURED,
    val isDefault: Boolean = false,
    val revisionHash: String? = null,
    val hasPdf: Boolean = false,
    val hasMusicXml: Boolean = false,
)

@Serializable
data class ChartSetlistSongSummary(
    val songId: String,
    val sourceSongId: String? = null,
    val title: String,
    val artist: String = "",
    val bpm: Double,
    val originalKey: String,
    val effectiveKey: String,
    val transposeSemitones: Int = 0,
    val timeSignatureNumerator: Int = 4,
    val timeSignatureDenominator: Int = 4,
    val sections: List<ArrangementSectionRef> = emptyList(),
    val directionalCues: List<DirectionalCueSummary> = emptyList(),
    val chartRevisionHash: String? = null,
    val hasPdf: Boolean = false,
    val skipInCharts: Boolean = false,
    val transitionType: String? = null,
    val transitionStartTime: Double? = null,
    val chartVariants: List<ChartVariantSummary> = emptyList(),
)

@Serializable
data class ChartSetlistResponse(
    val protocolVersion: Int = CHART_SYNC_PROTOCOL_VERSION,
    val setlistId: String,
    val setlistName: String,
    val activeSongIndex: Int,
    val songs: List<ChartSetlistSongSummary>,
)

@Serializable
data class JellySetlistBundle(
    val schemaVersion: Int = SongChart.CURRENT_SCHEMA_VERSION,
    val setlistId: String,
    val setlistName: String,
    val exportedAt: String = "",
    val songs: List<ChartSetlistSongSummary>,
    val charts: Map<String, SongChart>,
    val pdfs: Map<String, String> = emptyMap(),
    val musicXml: Map<String, String> = emptyMap(),
    val variantCharts: Map<String, SongChart> = emptyMap(),
    val variantPdfs: Map<String, String> = emptyMap(),
    val variantMusicXml: Map<String, String> = emptyMap(),
)

@Serializable(with = ChartSyncEventSerializer::class)
sealed class ChartSyncEvent {
    data object AuthRequired : ChartSyncEvent()
    data class AuthFailed(val locked: Boolean = false) : ChartSyncEvent()
    data class SetlistUpdated(
        val setlistId: String,
        val setlistName: String,
        val activeSongIndex: Int,
    ) : ChartSyncEvent()

    data class SongChanged(
        val songIndex: Int,
        val songId: String,
        val sourceSongId: String? = null,
        val title: String,
        val effectiveKey: String,
        val originalKey: String,
        val transposeSemitones: Int,
        val bpm: Double,
        val timeSignatureNumerator: Int,
        val timeSignatureDenominator: Int,
        val chartRevisionHash: String? = null,
    ) : ChartSyncEvent()

    data class SectionStarted(
        val songId: String,
        val sectionId: String,
        val sectionIndex: Int,
        val sectionName: String,
        val startTime: Double,
    ) : ChartSyncEvent()

    data class SectionNext(
        val songId: String,
        val sectionId: String? = null,
        val sectionIndex: Int? = null,
        val sectionName: String? = null,
    ) : ChartSyncEvent()

    data class SectionEnqueued(
        val songId: String,
        val sectionId: String? = null,
        val sectionIndex: Int? = null,
        val sectionName: String? = null,
    ) : ChartSyncEvent()

    data class LoopChanged(
        val songId: String,
        val isLoopActive: Boolean,
        val loopMode: String,
        val loopedSectionId: String? = null,
    ) : ChartSyncEvent()

    data class KeyChanged(
        val songId: String,
        val originalKey: String,
        val effectiveKey: String,
        val transposeSemitones: Int,
    ) : ChartSyncEvent()

    data class TempoChanged(
        val songId: String,
        val bpm: Double,
        val timeSignatureNumerator: Int,
        val timeSignatureDenominator: Int,
    ) : ChartSyncEvent()

    data class DirectionalCueFired(
        val songId: String,
        val cueId: String,
        val label: String,
        val sectionId: String? = null,
    ) : ChartSyncEvent()

    data class TransportTick(
        val songId: String,
        val isPlaying: Boolean,
        val currentTime: Double,
        val bar: Int,
        val beat: Int,
        val hostTimestamp: Double,
    ) : ChartSyncEvent()

    data class Heartbeat(val hostTimestamp: Double) : ChartSyncEvent()
}

object ChartSyncEventSerializer : KSerializer<ChartSyncEvent> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ChartSyncEvent")

    private fun JsonObject.str(key: String): String =
        this[key]?.jsonPrimitive?.content ?: throw SerializationException("Missing '$key'")

    private fun JsonObject.strOrNull(key: String): String? =
        this[key]?.let { if (it is JsonPrimitive && it.isString) it.content else null }

    private fun JsonObject.intVal(key: String): Int =
        this[key]?.jsonPrimitive?.int ?: throw SerializationException("Missing '$key'")

    private fun JsonObject.intOrNull(key: String): Int? =
        this[key]?.let { if (it is JsonPrimitive && it !is JsonPrimitive || it is JsonPrimitive && it.content != "null") it.content.toIntOrNull() else null }

    private fun JsonObject.doubleVal(key: String): Double =
        this[key]?.jsonPrimitive?.double ?: throw SerializationException("Missing '$key'")

    private fun JsonObject.boolVal(key: String): Boolean =
        this[key]?.jsonPrimitive?.boolean ?: throw SerializationException("Missing '$key'")

    override fun deserialize(decoder: Decoder): ChartSyncEvent {
        val jsonDecoder = decoder as? JsonDecoder ?: throw SerializationException("JSON required")
        val obj = jsonDecoder.decodeJsonElement().jsonObject
        return when (val type = obj.str("type")) {
            "authRequired" -> ChartSyncEvent.AuthRequired
            "authFailed" -> ChartSyncEvent.AuthFailed(
                locked = obj["locked"]?.jsonPrimitive?.booleanOrNull ?: false
            )
            "setlistUpdated" -> ChartSyncEvent.SetlistUpdated(
                setlistId = obj.str("setlistId"),
                setlistName = obj.str("setlistName"),
                activeSongIndex = obj.intVal("activeSongIndex"),
            )
            "songChanged" -> ChartSyncEvent.SongChanged(
                songIndex = obj.intVal("songIndex"),
                songId = obj.str("songId"),
                sourceSongId = obj.strOrNull("sourceSongId"),
                title = obj.str("title"),
                effectiveKey = obj.str("effectiveKey"),
                originalKey = obj.str("originalKey"),
                transposeSemitones = obj.intVal("transposeSemitones"),
                bpm = obj.doubleVal("bpm"),
                timeSignatureNumerator = obj.intVal("timeSignatureNumerator"),
                timeSignatureDenominator = obj.intVal("timeSignatureDenominator"),
                chartRevisionHash = obj.strOrNull("chartRevisionHash"),
            )
            "sectionStarted" -> ChartSyncEvent.SectionStarted(
                songId = obj.str("songId"),
                sectionId = obj.str("sectionId"),
                sectionIndex = obj.intVal("sectionIndex"),
                sectionName = obj.str("sectionName"),
                startTime = obj.doubleVal("startTime"),
            )
            "sectionNext" -> ChartSyncEvent.SectionNext(
                songId = obj.str("songId"),
                sectionId = obj.strOrNull("sectionId"),
                sectionIndex = obj.intOrNull("sectionIndex"),
                sectionName = obj.strOrNull("sectionName"),
            )
            "sectionEnqueued" -> ChartSyncEvent.SectionEnqueued(
                songId = obj.str("songId"),
                sectionId = obj.strOrNull("sectionId"),
                sectionIndex = obj.intOrNull("sectionIndex"),
                sectionName = obj.strOrNull("sectionName"),
            )
            "loopChanged" -> ChartSyncEvent.LoopChanged(
                songId = obj.str("songId"),
                isLoopActive = obj.boolVal("isLoopActive"),
                loopMode = obj.str("loopMode"),
                loopedSectionId = obj.strOrNull("loopedSectionId"),
            )
            "keyChanged" -> ChartSyncEvent.KeyChanged(
                songId = obj.str("songId"),
                originalKey = obj.str("originalKey"),
                effectiveKey = obj.str("effectiveKey"),
                transposeSemitones = obj.intVal("transposeSemitones"),
            )
            "tempoChanged" -> ChartSyncEvent.TempoChanged(
                songId = obj.str("songId"),
                bpm = obj.doubleVal("bpm"),
                timeSignatureNumerator = obj.intVal("timeSignatureNumerator"),
                timeSignatureDenominator = obj.intVal("timeSignatureDenominator"),
            )
            "directionalCueFired" -> ChartSyncEvent.DirectionalCueFired(
                songId = obj.str("songId"),
                cueId = obj.str("cueId"),
                label = obj.str("label"),
                sectionId = obj.strOrNull("sectionId"),
            )
            "transportTick" -> ChartSyncEvent.TransportTick(
                songId = obj.str("songId"),
                isPlaying = obj.boolVal("isPlaying"),
                currentTime = obj.doubleVal("currentTime"),
                bar = obj.intVal("bar"),
                beat = obj.intVal("beat"),
                hostTimestamp = obj.doubleVal("hostTimestamp"),
            )
            "heartbeat" -> ChartSyncEvent.Heartbeat(hostTimestamp = obj.doubleVal("hostTimestamp"))
            else -> throw SerializationException("Unknown ChartSyncEvent type '$type'")
        }
    }

    override fun serialize(encoder: Encoder, value: ChartSyncEvent) {
        val jsonEncoder = encoder as? JsonEncoder ?: throw SerializationException("JSON required")
        val obj = buildJsonObject {
            when (value) {
                is ChartSyncEvent.AuthRequired -> put("type", "authRequired")
                is ChartSyncEvent.AuthFailed -> {
                    put("type", "authFailed")
                    put("locked", value.locked)
                }
                is ChartSyncEvent.SetlistUpdated -> {
                    put("type", "setlistUpdated")
                    put("setlistId", value.setlistId)
                    put("setlistName", value.setlistName)
                    put("activeSongIndex", value.activeSongIndex)
                }
                is ChartSyncEvent.SongChanged -> {
                    put("type", "songChanged")
                    put("songIndex", value.songIndex)
                    put("songId", value.songId)
                    value.sourceSongId?.let { put("sourceSongId", it) }
                    put("title", value.title)
                    put("effectiveKey", value.effectiveKey)
                    put("originalKey", value.originalKey)
                    put("transposeSemitones", value.transposeSemitones)
                    put("bpm", value.bpm)
                    put("timeSignatureNumerator", value.timeSignatureNumerator)
                    put("timeSignatureDenominator", value.timeSignatureDenominator)
                    value.chartRevisionHash?.let { put("chartRevisionHash", it) }
                }
                is ChartSyncEvent.SectionStarted -> {
                    put("type", "sectionStarted")
                    put("songId", value.songId)
                    put("sectionId", value.sectionId)
                    put("sectionIndex", value.sectionIndex)
                    put("sectionName", value.sectionName)
                    put("startTime", value.startTime)
                }
                is ChartSyncEvent.SectionNext -> {
                    put("type", "sectionNext")
                    put("songId", value.songId)
                    value.sectionId?.let { put("sectionId", it) }
                    value.sectionIndex?.let { put("sectionIndex", it) }
                    value.sectionName?.let { put("sectionName", it) }
                }
                is ChartSyncEvent.SectionEnqueued -> {
                    put("type", "sectionEnqueued")
                    put("songId", value.songId)
                    value.sectionId?.let { put("sectionId", it) }
                    value.sectionIndex?.let { put("sectionIndex", it) }
                    value.sectionName?.let { put("sectionName", it) }
                }
                is ChartSyncEvent.LoopChanged -> {
                    put("type", "loopChanged")
                    put("songId", value.songId)
                    put("isLoopActive", value.isLoopActive)
                    put("loopMode", value.loopMode)
                    value.loopedSectionId?.let { put("loopedSectionId", it) }
                }
                is ChartSyncEvent.KeyChanged -> {
                    put("type", "keyChanged")
                    put("songId", value.songId)
                    put("originalKey", value.originalKey)
                    put("effectiveKey", value.effectiveKey)
                    put("transposeSemitones", value.transposeSemitones)
                }
                is ChartSyncEvent.TempoChanged -> {
                    put("type", "tempoChanged")
                    put("songId", value.songId)
                    put("bpm", value.bpm)
                    put("timeSignatureNumerator", value.timeSignatureNumerator)
                    put("timeSignatureDenominator", value.timeSignatureDenominator)
                }
                is ChartSyncEvent.DirectionalCueFired -> {
                    put("type", "directionalCueFired")
                    put("songId", value.songId)
                    put("cueId", value.cueId)
                    put("label", value.label)
                    value.sectionId?.let { put("sectionId", it) }
                }
                is ChartSyncEvent.TransportTick -> {
                    put("type", "transportTick")
                    put("songId", value.songId)
                    put("isPlaying", value.isPlaying)
                    put("currentTime", value.currentTime)
                    put("bar", value.bar)
                    put("beat", value.beat)
                    put("hostTimestamp", value.hostTimestamp)
                }
                is ChartSyncEvent.Heartbeat -> {
                    put("type", "heartbeat")
                    put("hostTimestamp", value.hostTimestamp)
                }
            }
        }
        jsonEncoder.encodeJsonElement(obj)
    }
}
