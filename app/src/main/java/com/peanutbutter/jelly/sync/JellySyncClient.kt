package com.peanutbutter.jelly.sync

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import com.peanutbutter.jelly.chartkit.ArrangementSectionRef
import com.peanutbutter.jelly.chartkit.CHART_SYNC_PROTOCOL_VERSION
import com.peanutbutter.jelly.chartkit.ChartClientHello
import com.peanutbutter.jelly.chartkit.ChartClientRole
import com.peanutbutter.jelly.chartkit.ChartServerWelcome
import com.peanutbutter.jelly.chartkit.ChartSetlistResponse
import com.peanutbutter.jelly.chartkit.ChartSetlistSongSummary
import com.peanutbutter.jelly.chartkit.ChartInstrumentRole
import com.peanutbutter.jelly.chartkit.ChartSourceFormat
import com.peanutbutter.jelly.chartkit.ChartSyncEvent
import com.peanutbutter.jelly.chartkit.ChartVariantSummary
import com.peanutbutter.jelly.chartkit.ChordProParser
import com.peanutbutter.jelly.chartkit.JellySetlistBundle
import com.peanutbutter.jelly.chartkit.PlainTextChartParser
import com.peanutbutter.jelly.chartkit.SongChart
import com.peanutbutter.jelly.practice.PracticeAudioEngine
import com.peanutbutter.jelly.practice.PracticeAudioStore
import com.peanutbutter.jelly.practice.PracticeDownloadState
import com.peanutbutter.jelly.practice.PracticePrepareStatus
import com.peanutbutter.jelly.practice.PracticeSetManifest
import com.peanutbutter.jelly.practice.PracticeSongManifest
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

sealed class JellyConnectionState {
    data object Disconnected : JellyConnectionState()
    data class Connecting(val label: String) : JellyConnectionState()
    data class AuthRequired(val host: String, val port: Int, val name: String) : JellyConnectionState()
    data class Connected(val hostName: String) : JellyConnectionState()
    data class Error(val message: String) : JellyConnectionState()

    val isConnected: Boolean get() = this is Connected
    val isConnecting: Boolean get() = this is Connecting

    val statusLabel: String
        get() = when (this) {
            is Disconnected -> "Offline"
            is Connecting -> "Connecting to $label..."
            is AuthRequired -> "Passcode required for $name"
            is Connected -> "Live: $hostName"
            is Error -> "Error: $message"
        }
}

data class TransportClockState(
    val isPlaying: Boolean = false,
    val bar: Int = 1,
    val beat: Int = 1,
    val sectionBar: Int = 0,
    val sectionTotalBars: Int = 0,
)

class SectionProgressClock {
    var activeSectionStartTime: Double? = null
    var activeSectionDuration: Double? = null
    var activeSectionFillDuration: Double? = null
    var songTimeAnchor: Double = 0.0
    var songTimeAnchorNanos: Long = 0L
    var playbackRate: Double = 1.0
    var discontinuityToken: Int = 0
    private var consecutiveLargeDriftCount: Int = 0
    private var lastLargeDriftSign: Int = 0
    var bpm: Double = 120.0
    var timeSignatureNumerator: Int = 4
    var timeSignatureDenominator: Int = 4
    var lastBeatNanos: Long = 0L

    fun currentEstimatedSongTime(nowNanos: Long = System.nanoTime()): Double {
        if (songTimeAnchorNanos == 0L) return songTimeAnchor
        val elapsedSec = ((nowNanos - songTimeAnchorNanos).coerceAtLeast(0L)) / 1_000_000_000.0
        return songTimeAnchor + elapsedSec * playbackRate
    }

    fun isBeatFlashing(nowNanos: Long, isPlaying: Boolean): Boolean {
        if (!isPlaying) return false
        val liveBPM = maxOf(20.0, bpm)
        val liveDen = timeSignatureDenominator.coerceAtLeast(1)
        val beatDuration = maxOf(0.10, (60.0 / liveBPM) * (4.0 / liveDen.toDouble()))
        if (lastBeatNanos > 0L) {
            val elapsed = ((nowNanos - lastBeatNanos).coerceAtLeast(0L)) / 1_000_000_000.0
            val beatFraction = (elapsed % beatDuration) / beatDuration
            return beatFraction < 0.45
        }
        val songTime = currentEstimatedSongTime(nowNanos).coerceAtLeast(0.0)
        val beatFraction = (songTime % beatDuration) / beatDuration
        return beatFraction < 0.45
    }

    fun syncTransportTime(hostTime: Double, nowNanos: Long = System.nanoTime()) {
        if (songTimeAnchorNanos == 0L) {
            songTimeAnchor = hostTime
            songTimeAnchorNanos = nowNanos
            playbackRate = 1.0
            consecutiveLargeDriftCount = 0
            discontinuityToken++
            return
        }
        val currentEstimate = currentEstimatedSongTime(nowNanos)
        val drift = hostTime - currentEstimate
        val driftSign = if (drift >= 0.0) 1 else -1
        if (abs(drift) > 0.75 || (abs(drift) > 0.35 && consecutiveLargeDriftCount >= 1 && lastLargeDriftSign == driftSign)) {
            songTimeAnchor = hostTime
            songTimeAnchorNanos = nowNanos
            playbackRate = 1.0
            consecutiveLargeDriftCount = 0
            discontinuityToken++
        } else if (abs(drift) > 0.35) {
            consecutiveLargeDriftCount = 1
            lastLargeDriftSign = driftSign
            songTimeAnchor = currentEstimate
            songTimeAnchorNanos = nowNanos
            playbackRate = if (drift >= 0.0) 1.04 else 0.96
        } else {
            consecutiveLargeDriftCount = 0
            songTimeAnchor = currentEstimate
            songTimeAnchorNanos = nowNanos
            playbackRate = if (abs(drift) < 0.08) 1.0 else (1.0 + drift * 0.25).coerceIn(0.96, 1.04)
        }
    }

    fun syncLocalPracticeTime(time: Double, speed: Double, isDiscontinuity: Boolean) {
        val nowNanos = System.nanoTime()
        songTimeAnchor = time
        songTimeAnchorNanos = nowNanos
        playbackRate = speed.coerceIn(0.25, 2.0)
        consecutiveLargeDriftCount = 0
        if (isDiscontinuity) {
            discontinuityToken++
        }
    }

    fun resetTimeAnchor() {
        songTimeAnchorNanos = 0L
        playbackRate = 1.0
        consecutiveLargeDriftCount = 0
        discontinuityToken++
    }
}

sealed class StageSource {
    data object Live : StageSource()
    data class LocalSet(val id: String) : StageSource()
    data class LibrarySong(val id: String) : StageSource()
    data class CloudSet(val id: String) : StageSource()
}

data class JellyUiState(
    val connectionState: JellyConnectionState = JellyConnectionState.Disconnected,
    val setlist: ChartSetlistResponse? = null,
    val liveSessionSetlist: ChartSetlistResponse? = null,
    val stageSource: StageSource = StageSource.Live,
    val chartsBySongId: Map<String, SongChart> = emptyMap(),
    val pdfFilesBySongId: Map<String, File> = emptyMap(),
    val musicXmlBySongId: Map<String, ByteArray> = emptyMap(),
    val variantChartsById: Map<String, SongChart> = emptyMap(),
    val variantPdfFilesById: Map<String, File> = emptyMap(),
    val variantMusicXmlById: Map<String, ByteArray> = emptyMap(),
    val selectedVariantIdBySongId: Map<String, String> = emptyMap(),
    val liveSongIndex: Int = 0,
    val viewedSongIndex: Int = 0,
    val isFollowingLive: Boolean = true,
    val activeSectionId: String? = null,
    val nextSectionId: String? = null,
    val enqueuedSectionId: String? = null,
    val enqueuedSectionName: String? = null,
    val isLoopActive: Boolean = false,
    val loopMode: String = "none",
    val loopedSectionId: String? = null,
    val liveKey: String = "",
    val liveBPM: Double = 0.0,
    val liveTimeSignature: String = "4/4",
    val activeDirectionalCue: String? = null,
    val activePracticeSetlistId: String? = null,
    val isPracticeMixerOpen: Boolean = false,
    val practiceDownloadState: PracticeDownloadState = PracticeDownloadState.Idle,
    val settings: MusicianViewSettings = MusicianViewSettings(),
) {
    val isPracticeModeActive: Boolean
        get() = activePracticeSetlistId != null &&
            stageSource != StageSource.Live &&
            setlist?.setlistId == activePracticeSetlistId

    val currentViewedSong: ChartSetlistSongSummary?
        get() = setlist?.songs?.getOrNull(viewedSongIndex)

    val currentViewedChart: SongChart?
        get() = currentViewedSong?.let { chartsBySongId[it.songId] }

    val currentViewedPdfFile: File?
        get() = currentViewedSong?.let { pdfFilesBySongId[it.songId] }

    val liveSongSummary: ChartSetlistSongSummary?
        get() = setlist?.songs?.getOrNull(liveSongIndex)
}

class JellySyncClient(
    context: Context,
    private val browser: NsdHostBrowser,
) {
    private val appContext = context.applicationContext
    private val store = OfflineChartStore(appContext)
    val libraryStore = LibraryStore(appContext)
    val practiceStore = PracticeAudioStore(appContext)
    val practiceEngine = PracticeAudioEngine(practiceStore)
    val cloudSync = CloudFolderSyncManager(appContext)
    val updateManager = AppUpdateManager(appContext)
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var lowLatencyWifiLock: WifiManager.WifiLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val wsHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val practiceHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 6
        })
        .build()

    private val _uiState = MutableStateFlow(JellyUiState(settings = store.loadSettings()))
    val uiState: StateFlow<JellyUiState> = _uiState.asStateFlow()

    private val _transportClock = MutableStateFlow(TransportClockState())
    val transportClock: StateFlow<TransportClockState> = _transportClock.asStateFlow()

    val progressClock = SectionProgressClock()
    private val _preScrollSectionId = MutableStateFlow<String?>(null)
    val preScrollSectionId: StateFlow<String?> = _preScrollSectionId.asStateFlow()

    val sectionTransitionDuration: Double
        get() {
            val state = _uiState.value
            val rawBPM = if (state.liveBPM > 20.0) state.liveBPM else (state.currentViewedSong?.bpm ?: 120.0)
            val effectiveBPM = maxOf(20.0, rawBPM)
            val den = liveTimeSignatureDenominator.coerceAtLeast(1)
            val halfBeat = (60.0 / effectiveBPM) * (4.0 / den.toDouble()) * 0.5
            return halfBeat.coerceIn(0.28, 0.55)
        }

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var cueDismissJob: Job? = null
    private var clockJob: Job? = null
    private var clockAnchor: ClockAnchor? = null

    private var targetHost: String? = null
    private var targetPort: Int = 8085
    private var targetDisplayName: String = "PeanutButter"
    private var activePasscode: String? = null
    private var shouldAutoReconnect: Boolean = false
    private var reconnectStartedAtMs: Long? = null
    private var reconnectAttempt: Int = 0
    private val reconnectTimeoutMs: Long = 60_000L
    private val reconnectBackoffMs = longArrayOf(2_000L, 2_000L, 3_000L, 5_000L, 5_000L, 8_000L)
    private var liveTimeSignatureNumerator: Int = 4
    private var liveTimeSignatureDenominator: Int = 4
    private var predictiveNextSongId: String? = null

    private data class ClockAnchor(
        val songId: String,
        val currentTime: Double,
        val bar: Int,
        val beat: Int,
        val bpm: Double,
        val timeSigNumerator: Int,
        val timeSigDenominator: Int,
        val receivedAtNanos: Long,
    )

    init {
        val cached = store.loadCachedSetlist()
        if (cached != null) {
            val charts = mutableMapOf<String, SongChart>()
            val pdfs = mutableMapOf<String, File>()
            val xmls = mutableMapOf<String, ByteArray>()
            val vCharts = mutableMapOf<String, SongChart>()
            val vPdfs = mutableMapOf<String, File>()
            val vXmls = mutableMapOf<String, ByteArray>()
            for (song in cached.songs) {
                store.loadCachedChart(song.songId, song.chartRevisionHash)?.let { charts[song.songId] = it }
                if (song.hasPdf) {
                    store.loadCachedPdfFile(song.songId)?.let { pdfs[song.songId] = it }
                }
                store.loadCachedMusicXml(song.songId)?.let { xmls[song.songId] = it }
                for (variant in song.chartVariants) {
                    store.loadCachedChart(variant.id, variant.revisionHash)?.let { vCharts[variant.id] = it }
                    if (variant.hasPdf) {
                        store.loadCachedPdfFile(variant.id)?.let { vPdfs[variant.id] = it }
                    }
                    if (variant.hasMusicXml) {
                        store.loadCachedMusicXml(variant.id)?.let { vXmls[variant.id] = it }
                    }
                }
            }
            val initialIdx = cached.activeSongIndex.coerceIn(0, (cached.songs.size - 1).coerceAtLeast(0))
            _uiState.value = _uiState.value.copy(
                setlist = cached,
                liveSessionSetlist = cached,
                stageSource = StageSource.Live,
                chartsBySongId = charts,
                pdfFilesBySongId = pdfs,
                musicXmlBySongId = xmls,
                variantChartsById = vCharts,
                variantPdfFilesById = vPdfs,
                variantMusicXmlById = vXmls,
                viewedSongIndex = initialIdx,
            )
            applySongMetadataDefaults()
        }
        practiceEngine.onPlaybackUpdate = { time, playing ->
            handlePracticePlaybackUpdate(time, playing)
        }
    }

    private fun handlePracticePlaybackUpdate(time: Double, isPlaying: Boolean) {
        val cur = _uiState.value
        if (!cur.isPracticeModeActive) return
        val song = cur.currentViewedSong ?: return

        val curClock = _transportClock.value
        val manifest = practiceEngine.loadedSongManifest.value
        val speed = practiceEngine.mixState.value.playbackSpeed
        val rawBpm = manifest?.bpm ?: song.bpm
        val baseBPM = if (rawBpm > 20.0) rawBpm else song.bpm
        val effectiveBPM = maxOf(20.0, baseBPM * speed)

        val nextKey = if (manifest != null) {
            manifest.keyChanges.lastOrNull { time + 0.02 >= it.time }?.effectiveKey ?: manifest.effectiveKey
        } else {
            cur.liveKey
        }

        val nextTSNum: Int
        val nextTSDen: Int
        if (manifest != null) {
            val activeTS = manifest.timeSignatureChanges.lastOrNull { time + 0.02 >= it.time }
            nextTSNum = (activeTS?.numerator ?: manifest.timeSignatureNumerator).coerceAtLeast(1)
            nextTSDen = (activeTS?.denominator ?: manifest.timeSignatureDenominator).coerceAtLeast(1)
        } else {
            nextTSNum = liveTimeSignatureNumerator.coerceAtLeast(1)
            nextTSDen = liveTimeSignatureDenominator.coerceAtLeast(1)
        }
        liveTimeSignatureNumerator = nextTSNum
        liveTimeSignatureDenominator = nextTSDen
        val nextTSString = "$nextTSNum/$nextTSDen"

        val nextLooping = practiceEngine.isLoopingSection.value
        val nextLoopMode = if (nextLooping) "infinite" else "none"
        val nextLoopedId = practiceEngine.activeLoopSection.value?.id
        val nextEnqueuedId = practiceEngine.queuedSection.value?.id
        val nextEnqueuedName = practiceEngine.queuedSection.value?.name

        val sections = song.sections
        val activeIdx = sections.indexOfFirst { sec ->
            val start = sec.startTime
            val end = sec.endTime
            start != null && end != null && time >= start && time < end
        }
        var nextActiveId = cur.activeSectionId
        var nextNextId = cur.nextSectionId
        if (activeIdx >= 0) {
            nextActiveId = sections[activeIdx].id
            nextNextId = sections.getOrNull(activeIdx + 1)?.id
        } else {
            val first = sections.firstOrNull()
            if (first != null && time < (first.startTime ?: 0.0)) {
                nextActiveId = null
                nextNextId = first.id
            }
        }

        if (cur.liveKey != nextKey ||
            abs(cur.liveBPM - effectiveBPM) > 0.01 ||
            cur.liveTimeSignature != nextTSString ||
            cur.isLoopActive != nextLooping ||
            cur.loopMode != nextLoopMode ||
            cur.loopedSectionId != nextLoopedId ||
            cur.enqueuedSectionId != nextEnqueuedId ||
            cur.enqueuedSectionName != nextEnqueuedName ||
            cur.activeSectionId != nextActiveId ||
            cur.nextSectionId != nextNextId
        ) {
            _uiState.value = cur.copy(
                liveKey = nextKey,
                liveBPM = effectiveBPM,
                liveTimeSignature = nextTSString,
                isLoopActive = nextLooping,
                loopMode = nextLoopMode,
                loopedSectionId = nextLoopedId,
                enqueuedSectionId = nextEnqueuedId,
                enqueuedSectionName = nextEnqueuedName,
                activeSectionId = nextActiveId,
                nextSectionId = nextNextId,
            )
            if (_preScrollSectionId.value == nextActiveId) {
                _preScrollSectionId.value = null
            }
        }

        val activeSection = if (activeIdx >= 0) sections[activeIdx] else null
        val (newBar, newBeat) = computePracticeBarBeat(time, baseBPM, manifest, activeSection)
        val nowNanos = System.nanoTime()
        if (curClock.bar != newBar || curClock.beat != newBeat || curClock.isPlaying != isPlaying) {
            if (curClock.bar != newBar || curClock.beat != newBeat) {
                progressClock.lastBeatNanos = nowNanos
            }
            _transportClock.value = curClock.copy(
                isPlaying = isPlaying,
                bar = newBar,
                beat = newBeat,
            )
        }
        progressClock.bpm = effectiveBPM
        progressClock.timeSignatureNumerator = nextTSNum
        progressClock.timeSignatureDenominator = nextTSDen
        val est = progressClock.currentEstimatedSongTime(nowNanos)
        val needsDiscontinuity = !isPlaying || progressClock.songTimeAnchorNanos == 0L || abs(time - est) > 0.25
        if (needsDiscontinuity || abs(time - est) > 0.08 || abs(progressClock.playbackRate - speed) > 0.005) {
            progressClock.syncLocalPracticeTime(time, speed, needsDiscontinuity)
        }
        updateSectionBarProgress()
        updatePreScrollSection(time, sections, speed)
    }

    private fun computePracticeBarBeat(
        time: Double,
        baseBPM: Double,
        manifest: PracticeSongManifest?,
        activeSection: ArrangementSectionRef?,
    ): Pair<Int, Int> {
        val safeBPM = maxOf(20.0, baseBPM)
        val initNum = (manifest?.timeSignatureNumerator ?: liveTimeSignatureNumerator).coerceAtLeast(1)
        val initDen = (manifest?.timeSignatureDenominator ?: liveTimeSignatureDenominator).coerceAtLeast(1)
        val sortedChanges = (manifest?.timeSignatureChanges ?: emptyList()).sortedBy { it.time }

        var segStart = 0.0
        var accumulatedBars = 0
        var segNum = initNum
        var segDen = initDen

        for (change in sortedChanges) {
            if (change.time <= segStart + 0.0001) {
                segNum = change.numerator.coerceAtLeast(1)
                segDen = change.denominator.coerceAtLeast(1)
                continue
            }
            if (time + 0.02 < change.time) break
            val beatSec = (60.0 / safeBPM) * (4.0 / segDen.toDouble())
            val barSec = beatSec * segNum.toDouble()
            if (barSec > 0.0) {
                accumulatedBars += maxOf(0, ((change.time - segStart) / barSec).roundToInt())
            }
            segStart = change.time
            segNum = change.numerator.coerceAtLeast(1)
            segDen = change.denominator.coerceAtLeast(1)
        }

        val activeBeatSec = (60.0 / safeBPM) * (4.0 / segDen.toDouble())
        val activeBarSec = activeBeatSec * segNum.toDouble()
        if (activeBeatSec <= 0.0 || activeBarSec <= 0.0) return 1 to 1

        val startBar = activeSection?.startBar
        val secStart = activeSection?.startTime
        if (startBar != null && startBar > 0 && secStart != null && secStart >= segStart - 0.05) {
            val elapsedInSection = (time - secStart).coerceAtLeast(0.0)
            val totalBeatsInSection = floor((elapsedInSection + 0.02) / activeBeatSec).toInt()
            val barOffset = totalBeatsInSection / segNum
            val beatInBar = (totalBeatsInSection % segNum) + 1
            return (startBar + barOffset) to beatInBar
        }

        val elapsedInSeg = (time - segStart).coerceAtLeast(0.0)
        val totalBeatsInSeg = floor((elapsedInSeg + 0.02) / activeBeatSec).toInt()
        val barInSeg = totalBeatsInSeg / segNum
        val beatInBar = (totalBeatsInSeg % segNum) + 1
        return (accumulatedBars + barInSeg + 1) to beatInBar
    }

    private fun loadPracticeAudioForCurrentSongIfAvailable() {
        val cur = _uiState.value
        val setlistId = cur.activePracticeSetlistId
        val song = cur.currentViewedSong
        val manifest = if (cur.stageSource != StageSource.Live && setlistId != null) {
            practiceStore.manifest(setlistId)
        } else {
            null
        }
        val songManifest = if (song != null) manifest?.songManifest(song.songId, song.title) else null
        if (setlistId == null || song == null || songManifest == null) {
            practiceEngine.stopAndUnload()
            return
        }
        practiceEngine.loadSong(setlistId = setlistId, manifest = songManifest, sections = song.sections)
    }

    fun setPracticeMixerOpen(open: Boolean) {
        if (_uiState.value.isPracticeMixerOpen != open) {
            _uiState.value = _uiState.value.copy(isPracticeMixerOpen = open)
        }
    }

    fun togglePracticeMixer() {
        setPracticeMixerOpen(!_uiState.value.isPracticeMixerOpen)
    }

    fun songHasChart(song: ChartSetlistSongSummary, state: JellyUiState = _uiState.value): Boolean =
        state.chartsBySongId.containsKey(song.songId) ||
            state.musicXmlBySongId.containsKey(song.songId) ||
            song.chartRevisionHash != null ||
            song.hasPdf ||
            song.chartVariants.isNotEmpty()

    fun activeVariant(song: ChartSetlistSongSummary, state: JellyUiState = _uiState.value): ChartVariantSummary? {
        state.selectedVariantIdBySongId[song.songId]?.let { chosen ->
            song.chartVariants.firstOrNull { it.id == chosen }?.let { return it }
        }
        val rawPref = state.settings.preferredPartName?.trim()
        if (!rawPref.isNullOrEmpty()) {
            val prefLower = rawPref.lowercase()
            song.chartVariants.firstOrNull { it.name.trim().lowercase() == prefLower }?.let { return it }
            song.chartVariants.firstOrNull { v ->
                val vName = v.name.trim().lowercase()
                vName.isNotEmpty() && (vName.startsWith(prefLower) || vName.contains(prefLower) || prefLower.contains(vName))
            }?.let { return it }
            inferredRoleForPartNameLower(prefLower)?.let { role ->
                song.chartVariants.firstOrNull { it.instrumentRole == role }?.let { return it }
            }
        }
        return song.chartVariants.firstOrNull { it.isDefault } ?: song.chartVariants.firstOrNull()
    }

    fun chartFor(song: ChartSetlistSongSummary, state: JellyUiState = _uiState.value): SongChart? {
        activeVariant(song, state)?.let { v ->
            if (!v.isDefault) {
                state.variantChartsById[v.id]?.let { return it }
            } else {
                return state.chartsBySongId[song.songId] ?: state.variantChartsById[v.id]
            }
        }
        return state.chartsBySongId[song.songId]
    }

    fun pdfFileFor(song: ChartSetlistSongSummary, state: JellyUiState = _uiState.value): File? {
        activeVariant(song, state)?.let { v ->
            if (!v.isDefault) {
                state.variantPdfFilesById[v.id]?.let { return it }
            } else {
                return state.pdfFilesBySongId[song.songId] ?: state.variantPdfFilesById[v.id]
            }
        }
        return state.pdfFilesBySongId[song.songId]
    }

    fun musicXmlFor(song: ChartSetlistSongSummary, state: JellyUiState = _uiState.value): ByteArray? {
        activeVariant(song, state)?.let { v ->
            if (!v.isDefault) {
                state.variantMusicXmlById[v.id]?.let { return it }
            } else {
                return state.musicXmlBySongId[song.songId] ?: state.variantMusicXmlById[v.id]
            }
        }
        return state.musicXmlBySongId[song.songId]
    }

    fun drawingKeyFor(song: ChartSetlistSongSummary, state: JellyUiState = _uiState.value): String {
        val v = activeVariant(song, state)
        return if (v != null && !v.isDefault) "${song.songId}_${v.id}" else song.songId
    }

    fun availableSetlistPartNames(state: JellyUiState = _uiState.value): List<String> {
        val seen = HashSet<String>()
        val result = mutableListOf<String>()
        for (song in state.setlist?.songs.orEmpty()) {
            for (variant in song.chartVariants) {
                if (variant.isDefault) continue
                val trimmed = variant.name.trim()
                val lower = trimmed.lowercase()
                if (trimmed.isNotEmpty() && lower != "chord chart" && seen.add(lower)) {
                    result.add(trimmed)
                }
            }
        }
        return result.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    fun selectVariant(variant: ChartVariantSummary, songId: String) {
        val state = _uiState.value
        _uiState.value = state.copy(
            selectedVariantIdBySongId = state.selectedVariantIdBySongId + (songId to variant.id)
        )
        if (state.connectionState.isConnected) {
            scope.launch { ensureVariantLoaded(songId, variant) }
        }
    }

    fun setPreferredPart(partName: String?) {
        val cleaned = partName?.trim()?.takeIf { it.isNotEmpty() }
        val updatedSettings = _uiState.value.settings.copy(preferredPartName = cleaned)
        store.saveSettings(updatedSettings)
        _uiState.value = _uiState.value.copy(
            settings = updatedSettings,
            selectedVariantIdBySongId = emptyMap(),
        )
        val cur = _uiState.value
        val song = cur.currentViewedSong
        val activeVar = song?.let { activeVariant(it, cur) }
        if (cur.connectionState.isConnected && song != null && activeVar != null && (!activeVar.isDefault || activeVar.hasMusicXml)) {
            scope.launch { ensureVariantLoaded(song.songId, activeVar) }
        }
    }

    private fun inferredRoleForPartNameLower(lower: String): ChartInstrumentRole? {
        ChartInstrumentRole.entries.firstOrNull { it.displayName.lowercase() == lower }?.let { return it }
        return when {
            "violin" in lower || "viola" in lower || "cello" in lower || "strings" in lower -> ChartInstrumentRole.STRINGS
            "trumpet" in lower || "trombone" in lower || "horn" in lower || "tuba" in lower || "brass" in lower -> ChartInstrumentRole.BRASS
            "piano" in lower -> ChartInstrumentRole.PIANO
            "key" in lower || "synth" in lower -> ChartInstrumentRole.KEYS
            "vocal" in lower || "choir" in lower -> ChartInstrumentRole.VOCALS
            "acoustic" in lower -> ChartInstrumentRole.ACOUSTIC_GUITAR
            "electric" in lower -> ChartInstrumentRole.ELECTRIC_GUITAR
            "bass" in lower -> ChartInstrumentRole.BASS
            "drum" in lower || "percussion" in lower -> ChartInstrumentRole.DRUMS
            "lead" in lower -> ChartInstrumentRole.LEAD_SHEET
            "chord" in lower -> ChartInstrumentRole.CHORD_CHART
            else -> null
        }
    }

    fun isSongSkipped(song: ChartSetlistSongSummary, state: JellyUiState = _uiState.value): Boolean =
        song.skipInCharts ||
            song.songId in state.settings.locallySkippedSongIds ||
            (state.settings.skipSongsWithoutCharts && !songHasChart(song, state))

    fun isShowingLookaheadForSkippedSong(state: JellyUiState = _uiState.value): Boolean =
        state.connectionState.isConnected &&
            state.isFollowingLive &&
            predictiveNextSongId == null &&
            state.viewedSongIndex != state.liveSongIndex

    fun updateSettings(
        persist: Boolean = true,
        transform: (MusicianViewSettings) -> MusicianViewSettings,
    ) {
        val updated = transform(_uiState.value.settings)
        if (persist) {
            store.saveSettings(updated)
        }
        _uiState.value = _uiState.value.copy(settings = updated)
        syncViewedSongToLiveIfNeeded()
    }

    fun toggleLocalSkip(songId: String) {
        updateSettings { s ->
            val next = s.locallySkippedSongIds.toMutableSet()
            if (!next.add(songId)) next.remove(songId)
            s.copy(locallySkippedSongIds = next)
        }
    }

    fun setFollowingLive(follow: Boolean) {
        _uiState.value = _uiState.value.copy(isFollowingLive = follow)
        if (follow) {
            returnToLive()
        }
    }

    fun loadLastManualConnection(): Pair<String, Int> = store.loadLastManualConnection()

    val canReconnectLastHost: Boolean
        get() = !targetHost.isNullOrBlank() || store.loadLastManualConnection().first.isNotBlank()

    val lastKnownHostLabel: String
        get() = if (!targetHost.isNullOrBlank()) targetDisplayName else store.loadLastManualConnection().first

    fun reconnectLastHost() {
        val host = targetHost
        if (!host.isNullOrBlank()) {
            connect(host = host, port = targetPort, displayName = targetDisplayName, passcode = activePasscode)
            return
        }
        val (savedHost, savedPort) = store.loadLastManualConnection()
        if (savedHost.isNotBlank()) {
            connect(host = savedHost, port = savedPort, displayName = savedHost, passcode = activePasscode)
        }
    }

    fun advanceSong(delta: Int) {
        val state = _uiState.value
        val songs = state.setlist?.songs ?: return
        if (songs.isEmpty() || delta == 0) return
        val step = if (delta > 0) 1 else -1
        var candidate = state.viewedSongIndex + step
        while (candidate in songs.indices) {
            if (!isSongSkipped(songs[candidate], state)) {
                selectSong(candidate)
                return
            }
            candidate += step
        }
    }

    fun connect(discovered: DiscoveredPeanutButterHost, passcode: String? = null) {
        val cachedHost = discovered.resolvedHost
        val cachedPort = discovered.resolvedPort
        if (!cachedHost.isNullOrEmpty() && cachedPort != null && cachedPort > 0) {
            connect(host = cachedHost, port = cachedPort, displayName = discovered.name, passcode = passcode)
            return
        }
        _uiState.value = _uiState.value.copy(connectionState = JellyConnectionState.Connecting(discovered.name))
        scope.launch {
            try {
                val (host, port) = withContext(Dispatchers.IO) {
                    browser.resolveHostAndPort(discovered)
                }
                connect(host = host, port = port, displayName = discovered.name, passcode = passcode)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    connectionState = JellyConnectionState.Error("Could not resolve ${discovered.name}: ${e.localizedMessage ?: "unknown"}")
                )
            }
        }
    }

    fun exitPracticeMode() {
        practiceEngine.stopAndUnload()
        progressClock.playbackRate = 1.0
        _uiState.value = _uiState.value.copy(
            activePracticeSetlistId = null,
            isPracticeMixerOpen = false,
        )
    }

    fun purgeExpiredPracticeAudio(includeAllPast: Boolean = false): Int {
        val days = _uiState.value.settings.autoPurgePracticeDays
        if (!includeAllPast && days <= 0) return 0

        val startOfToday = CloudFolderSyncManager.startOfTodayMillis()
        val cutoff = if (includeAllPast) {
            startOfToday
        } else {
            java.util.Calendar.getInstance().apply {
                timeInMillis = startOfToday
                add(java.util.Calendar.DAY_OF_YEAR, -days)
            }.timeInMillis
        }

        val activeId = _uiState.value.activePracticeSetlistId
        var purged = 0
        for (setlistId in practiceStore.availableSetlistIds.value) {
            if (setlistId == activeId) continue

            val cloudEntry = cloudSync.cloudSetlists.value.firstOrNull { it.setlistId == setlistId }
            val localSet = libraryStore.setlists.value.firstOrNull { it.id == setlistId }
            val effectiveMillis = when {
                cloudEntry != null -> CloudFolderSyncManager.effectiveSetlistDateMillis(
                    scheduledDateIso = cloudEntry.scheduledDate,
                    setlistName = cloudEntry.setlistName,
                    fallbackMillis = CloudFolderSyncManager.parseIsoDateMillis(cloudEntry.updatedAt) ?: System.currentTimeMillis(),
                )
                localSet != null -> localSet.scheduledDateMs ?: CloudFolderSyncManager.effectiveSetlistDateMillis(
                    scheduledDateIso = null,
                    setlistName = localSet.name,
                    fallbackMillis = localSet.updatedAtMs,
                )
                else -> {
                    val manifest = practiceStore.manifest(setlistId)
                    val mod = practiceStore.manifestFile(setlistId).lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                    CloudFolderSyncManager.effectiveSetlistDateMillis(
                        scheduledDateIso = null,
                        setlistName = manifest?.setlistName.orEmpty(),
                        fallbackMillis = mod,
                    )
                }
            }

            if (effectiveMillis < cutoff) {
                practiceStore.deletePracticeAudio(setlistId)
                purged += 1
            }
        }
        return purged
    }

    fun connect(host: String, port: Int, displayName: String? = null, passcode: String? = null) {
        exitPracticeMode()
        _uiState.value = _uiState.value.copy(stageSource = StageSource.Live)
        disconnect(clearReconnect = true)
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            _uiState.value = _uiState.value.copy(connectionState = JellyConnectionState.Error("Host address is empty"))
            return
        }
        targetHost = cleanHost
        targetPort = port
        targetDisplayName = displayName ?: cleanHost
        activePasscode = passcode
        shouldAutoReconnect = true
        reconnectStartedAtMs = null
        reconnectAttempt = 0
        store.saveLastManualConnection(cleanHost, port)
        openWebSocket(cleanHost, port, passcode)
    }

    fun submitPasscode(passcode: String) {
        val host = targetHost ?: return
        connect(host = host, port = targetPort, displayName = targetDisplayName, passcode = passcode)
    }

    fun disconnect(clearReconnect: Boolean = true) {
        predictiveNextSongId = null
        stopLocalClock()
        releaseLowLatencyWifiLock()
        if (clearReconnect) {
            shouldAutoReconnect = false
            reconnectJob?.cancel()
            reconnectJob = null
            reconnectStartedAtMs = null
            reconnectAttempt = 0
        }
        webSocket?.close(1000, "Client closed")
        webSocket = null
        if (clearReconnect) {
            _uiState.value = _uiState.value.copy(connectionState = JellyConnectionState.Disconnected)
        }
    }

    fun selectSong(index: Int) {
        val songs = _uiState.value.setlist?.songs ?: return
        if (index !in songs.indices) return
        predictiveNextSongId = null
        val followedIdx = resolveFollowedSongIndex(_uiState.value.liveSongIndex)
        val follow = (index == followedIdx) && _uiState.value.connectionState.isConnected
        if (!follow || index != _uiState.value.liveSongIndex) {
            stopLocalClock()
            _uiState.value = _uiState.value.copy(
                viewedSongIndex = index,
                isFollowingLive = follow,
                activeSectionId = null,
                nextSectionId = null,
                enqueuedSectionId = null,
                enqueuedSectionName = null,
            )
        } else {
            _uiState.value = _uiState.value.copy(
                viewedSongIndex = index,
                isFollowingLive = true,
            )
        }
        applySongMetadataDefaults()
        if (_uiState.value.isPracticeModeActive) {
            loadPracticeAudioForCurrentSongIfAvailable()
        }
    }

    fun returnToLive() {
        practiceEngine.stopAndUnload()
        progressClock.playbackRate = 1.0
        predictiveNextSongId = null
        val cur = _uiState.value.copy(
            activePracticeSetlistId = null,
            isPracticeMixerOpen = false,
        )
        val activeSetlist = if (cur.stageSource != StageSource.Live && cur.liveSessionSetlist != null) {
            cur.liveSessionSetlist
        } else {
            cur.setlist
        }
        val stateWithLiveSet = cur.copy(
            stageSource = StageSource.Live,
            setlist = activeSetlist,
        )
        val targetIdx = resolveFollowedSongIndex(stateWithLiveSet.liveSongIndex, stateWithLiveSet)
        if (targetIdx != stateWithLiveSet.liveSongIndex) {
            stopLocalClock()
            _uiState.value = stateWithLiveSet.copy(
                isFollowingLive = true,
                viewedSongIndex = targetIdx,
                activeSectionId = null,
                nextSectionId = null,
                enqueuedSectionId = null,
                enqueuedSectionName = null,
            )
        } else {
            _uiState.value = stateWithLiveSet.copy(
                isFollowingLive = true,
                viewedSongIndex = targetIdx,
            )
        }
        applySongMetadataDefaults()
    }

    fun openLibrarySong(entry: LibrarySongEntry) {
        practiceEngine.stopAndUnload()
        val payload = libraryStore.buildSingleSongPayload(entry)
        applyBuiltPayload(payload, StageSource.LibrarySong(entry.id), initialIndex = 0, practiceSetlistId = null)
    }

    private fun firstChartedSongIndex(
        songs: List<ChartSetlistSongSummary>,
        state: JellyUiState,
    ): Int {
        val visibleIdx = songs.indexOfFirst { !isSongSkipped(it, state) && songHasChart(it, state) }
        if (visibleIdx >= 0) return visibleIdx
        val anyIdx = songs.indexOfFirst { songHasChart(it, state) }
        return if (anyIdx >= 0) anyIdx else 0
    }

    fun openLocalSetlist(setlist: LocalSetlist, initialIndex: Int? = null) {
        val hasPractice = practiceStore.hasPracticeAudio(setlist.id)
        val practiceManifest = if (hasPractice) practiceStore.manifest(setlist.id) else null
        val payload = libraryStore.buildSetlistPayload(setlist, practiceManifest)
        applyBuiltPayload(
            payload = payload,
            source = StageSource.LocalSet(setlist.id),
            initialIndex = initialIndex,
            practiceSetlistId = if (hasPractice) setlist.id else null,
        )
        if (hasPractice) {
            loadPracticeAudioForCurrentSongIfAvailable()
        } else {
            practiceEngine.stopAndUnload()
        }
    }

    fun openCloudSetlist(entry: JellyCloudSetlistIndexEntry) {
        exitPracticeMode()
        scope.launch {
            val bundle = cloudSync.loadCloudBundle(entry) ?: return@launch
            val saved = libraryStore.importBundle(bundle)
            val hasPractice = practiceStore.hasPracticeAudio(entry.setlistId)
            val practiceManifest = if (hasPractice) practiceStore.manifest(entry.setlistId) else null
            val payload = libraryStore.buildSetlistPayload(saved, practiceManifest)
            applyBuiltPayload(
                payload = payload,
                source = StageSource.CloudSet(entry.setlistId),
                initialIndex = null,
                practiceSetlistId = if (hasPractice) entry.setlistId else null,
            )
            if (hasPractice) {
                loadPracticeAudioForCurrentSongIfAvailable()
            } else {
                practiceEngine.stopAndUnload()
            }
        }
    }

    suspend fun refreshOpenCloudSetIfIdle() {
        val cur = _uiState.value
        val source = cur.stageSource as? StageSource.CloudSet ?: return
        if (practiceEngine.isPlaying.value) return
        val entry = cloudSync.cloudSetlists.value.firstOrNull { it.setlistId == source.id } ?: return
        val preservedIndex = cur.viewedSongIndex
        val bundle = cloudSync.loadCloudBundle(entry) ?: return
        val saved = libraryStore.importBundle(bundle)
        val hasPractice = practiceStore.hasPracticeAudio(entry.setlistId)
        val practiceManifest = if (hasPractice) practiceStore.manifest(entry.setlistId) else null
        val payload = libraryStore.buildSetlistPayload(saved, practiceManifest)
        applyBuiltPayload(
            payload = payload,
            source = StageSource.CloudSet(entry.setlistId),
            initialIndex = preservedIndex,
            practiceSetlistId = if (hasPractice) entry.setlistId else null,
        )
    }

    private fun applyBuiltPayload(
        payload: BuiltSetlistPayload,
        source: StageSource,
        initialIndex: Int?,
        practiceSetlistId: String?,
    ) {
        predictiveNextSongId = null
        stopLocalClock()
        val cur = _uiState.value
        val updatedState = cur.copy(
            stageSource = source,
            activePracticeSetlistId = practiceSetlistId,
            isPracticeMixerOpen = if (practiceSetlistId == null) false else cur.isPracticeMixerOpen,
            setlist = payload.response,
            chartsBySongId = cur.chartsBySongId + payload.charts,
            pdfFilesBySongId = cur.pdfFilesBySongId + payload.pdfFiles,
            musicXmlBySongId = cur.musicXmlBySongId + payload.musicXmls,
            variantChartsById = cur.variantChartsById + payload.variantCharts,
            variantPdfFilesById = cur.variantPdfFilesById + payload.variantPdfFiles,
            variantMusicXmlById = cur.variantMusicXmlById + payload.variantMusicXmls,
            isFollowingLive = false,
            activeSectionId = null,
            nextSectionId = null,
            enqueuedSectionId = null,
            enqueuedSectionName = null,
        )
        val clampedIdx = if (payload.response.songs.isEmpty()) {
            0
        } else {
            initialIndex?.coerceIn(0, payload.response.songs.lastIndex)
                ?: firstChartedSongIndex(payload.response.songs, updatedState)
        }
        _uiState.value = updatedState.copy(viewedSongIndex = clampedIdx)
        applySongMetadataDefaults()
    }

    fun saveCurrentLiveSetToLibrary(): LocalSetlist? {
        val cur = _uiState.value
        val liveSet = cur.liveSessionSetlist ?: cur.setlist ?: return null
        return libraryStore.saveSetlistFromLive(
            setlist = liveSet,
            chartsBySongId = cur.chartsBySongId,
            pdfFilesBySongId = cur.pdfFilesBySongId,
            musicXmlBySongId = cur.musicXmlBySongId,
            variantChartsById = cur.variantChartsById,
            variantPdfFilesById = cur.variantPdfFilesById,
            variantMusicXmlById = cur.variantMusicXmlById,
        )
    }

    fun saveSongToLibrary(song: ChartSetlistSongSummary): LibrarySongEntry? {
        val cur = _uiState.value
        val chart = cur.chartsBySongId[song.songId] ?: return null
        val pdfBytes = cur.pdfFilesBySongId[song.songId]?.takeIf { it.exists() }?.readBytes()
        val xmlBytes = cur.musicXmlBySongId[song.songId]
        val vCharts = mutableMapOf<String, SongChart>()
        val vPdfs = mutableMapOf<String, ByteArray>()
        val vXmls = mutableMapOf<String, ByteArray>()
        for (v in song.chartVariants) {
            cur.variantChartsById[v.id]?.let { vCharts[v.id] = it }
            cur.variantPdfFilesById[v.id]?.takeIf { it.exists() }?.readBytes()?.let { vPdfs[v.id] = it }
            cur.variantMusicXmlById[v.id]?.let { vXmls[v.id] = it }
        }
        return libraryStore.upsertSong(
            chart = chart,
            songId = song.songId,
            sourceSongId = song.sourceSongId,
            bpm = song.bpm,
            timeSigNum = song.timeSignatureNumerator,
            timeSigDen = song.timeSignatureDenominator,
            pdfBytes = pdfBytes,
            musicXmlBytes = xmlBytes,
            variants = song.chartVariants,
            variantCharts = vCharts,
            variantPdfs = vPdfs,
            variantMusicXmls = vXmls,
        )
    }

    fun importPracticeArchiveStream(inputStream: InputStream): String {
        val imported = practiceStore.importJellyPracticeArchive(inputStream)
        val savedSet = libraryStore.importBundle(
            bundle = imported.bundle,
            preservingSetlistId = imported.manifest.setlistId,
            practiceManifest = imported.manifest,
            pdfsBySongId = imported.pdfsBySongId,
            variantPdfsById = imported.variantPdfsById,
        )
        openLocalSetlist(savedSet, initialIndex = 0)
        return "Imported practice set \"${savedSet.name}\""
    }

    fun importFilesToLibrary(files: List<Pair<String, ByteArray>>): String {
        val practiceFiles = files.filter { it.first.substringAfterLast('.', "").equals("jellypractice", ignoreCase = true) }
        val otherFiles = files.filterNot { it.first.substringAfterLast('.', "").equals("jellypractice", ignoreCase = true) }

        var lastSummary = ""
        for ((_, bytes) in practiceFiles) {
            val imported = practiceStore.importJellyPracticeArchive(bytes)
            val savedSet = libraryStore.importBundle(
                bundle = imported.bundle,
                preservingSetlistId = imported.manifest.setlistId,
                practiceManifest = imported.manifest,
                pdfsBySongId = imported.pdfsBySongId,
                variantPdfsById = imported.variantPdfsById,
            )
            openLocalSetlist(savedSet, initialIndex = 0)
            lastSummary = "Imported practice set \"${savedSet.name}\""
        }

        if (otherFiles.isNotEmpty()) {
            val result = libraryStore.importFiles(otherFiles)
            if (result.importedSetlist != null) {
                openLocalSetlist(result.importedSetlist, initialIndex = 0)
            } else if (result.importedSongs.isNotEmpty()) {
                openLibrarySong(result.importedSongs.first())
            }
            lastSummary = result.summaryMessage
        }
        return lastSummary.ifEmpty { "Nothing imported" }
    }

    fun downloadCurrentLiveSetForPractice() {
        val cur = _uiState.value
        val sourceSet = cur.liveSessionSetlist ?: cur.setlist
        if (!cur.connectionState.isConnected || sourceSet == null) {
            _uiState.value = cur.copy(practiceDownloadState = PracticeDownloadState.Failed("Connect to PeanutButter first."))
            return
        }
        if (cur.practiceDownloadState.isActive) return

        _uiState.value = cur.copy(practiceDownloadState = PracticeDownloadState.Preparing("Preparing stems on PeanutButter…"))

        scope.launch(Dispatchers.IO) {
            try {
                val baseReq = makeHttpRequest("/api/charts/practice/prepare") ?: run {
                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Failed("Invalid host configuration."))
                    }
                    return@launch
                }
                val prepReq = baseReq.newBuilder().post(ByteArray(0).toRequestBody(null)).build()
                val (prepCode, prepBody) = httpClient.newCall(prepReq).execute().use { resp ->
                    resp.code to (resp.body?.string() ?: "")
                }
                if (prepCode != 200) {
                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Failed("PeanutButter does not support Practice export yet."))
                    }
                    return@launch
                }

                var status = json.decodeFromString<PracticePrepareStatus>(prepBody)
                var prepPolls = 0
                while ((status.status == "preparing" || status.status == "idle") && prepPolls < 600) {
                    prepPolls++
                    val msg = if (status.status == "idle" || status.totalSongs == 0) {
                        "Preparing stems on PeanutButter…"
                    } else {
                        val label = status.currentSongTitle ?: "song ${status.completedSongs + 1}/${maxOf(1, status.totalSongs)}"
                        "Baking $label (${status.completedSongs}/${maxOf(1, status.totalSongs)})…"
                    }
                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Preparing(msg))
                    }
                    delay(750L)
                    val pollReq = (makeHttpRequest("/api/charts/practice/prepare") ?: break).newBuilder()
                        .post(ByteArray(0).toRequestBody(null))
                        .build()
                    val pollBody = httpClient.newCall(pollReq).execute().use { it.body?.string() ?: "" }
                    if (pollBody.isNotEmpty()) {
                        status = json.decodeFromString(pollBody)
                    }
                }

                if (status.status == "error") {
                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Failed(status.errorMessage ?: "Failed to bake stems."))
                    }
                    return@launch
                }

                val manReq = makeHttpRequest("/api/charts/practice/manifest") ?: return@launch
                var manifest: PracticeSetManifest? = null
                for (attempt in 0 until 600) {
                    val (code, body) = httpClient.newCall(manReq).execute().use { resp ->
                        resp.code to (resp.body?.string() ?: "")
                    }
                    if (code == 200) {
                        manifest = json.decodeFromString<PracticeSetManifest>(body)
                        break
                    } else if (code == 202) {
                        val accepted = runCatching { json.decodeFromString<PracticePrepareStatus>(body) }.getOrNull()
                        if (accepted != null) {
                            if (accepted.status == "error") {
                                withContext(Dispatchers.Main) {
                                    _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Failed(accepted.errorMessage ?: "Failed to bake stems."))
                                }
                                return@launch
                            }
                            val msg = if (accepted.totalSongs > 0) {
                                val label = accepted.currentSongTitle ?: "song ${accepted.completedSongs + 1}/${maxOf(1, accepted.totalSongs)}"
                                "Baking $label (${accepted.completedSongs}/${maxOf(1, accepted.totalSongs)})…"
                            } else {
                                "Preparing stems on PeanutButter…"
                            }
                            withContext(Dispatchers.Main) {
                                _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Preparing(msg))
                            }
                        }
                        delay(750L)
                    } else {
                        withContext(Dispatchers.Main) {
                            _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Failed("Could not fetch practice manifest (HTTP $code)."))
                        }
                        return@launch
                    }
                }

                val resolvedManifest = manifest ?: run {
                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(practiceDownloadState = PracticeDownloadState.Failed("Timed out waiting for practice manifest."))
                    }
                    return@launch
                }

                val stemTasks = resolvedManifest.songs.flatMap { song ->
                    song.stems.map { stem -> song to stem }
                }
                val totalStems = maxOf(1, stemTasks.size)
                val completedStems = AtomicInteger(0)
                val semaphore = Semaphore(4)

                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        practiceDownloadState = PracticeDownloadState.Downloading(0f, "Downloading $totalStems stems…")
                    )
                }

                coroutineScope {
                    stemTasks.map { (song, stem) ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val existing = practiceStore.stemFile(resolvedManifest.setlistId, song.songId, stem.id)
                                val expectedSize = stem.fileSizeBytes
                                val alreadyCached = expectedSize != null && expectedSize > 0L && existing.exists() && existing.length() == expectedSize
                                if (!alreadyCached) {
                                    val stemReq = makeHttpRequest("/api/charts/practice/song/${song.songId}/stem/${stem.id}")
                                    if (stemReq != null) {
                                        practiceHttpClient.newCall(stemReq).execute().use { resp ->
                                            if (resp.code == 200) {
                                                val stream = resp.body?.byteStream()
                                                if (stream != null) {
                                                    practiceStore.saveStemStream(stream, resolvedManifest.setlistId, song.songId, stem.id)
                                                }
                                            }
                                        }
                                    }
                                }
                                val done = completedStems.incrementAndGet()
                                val prog = done.toFloat() / totalStems.toFloat()
                                val detail = "Downloading ${song.title} — ${stem.name} ($done/$totalStems)"
                                withContext(Dispatchers.Main) {
                                    _uiState.value = _uiState.value.copy(
                                        practiceDownloadState = PracticeDownloadState.Downloading(prog, detail)
                                    )
                                }
                            }
                        }
                    }.awaitAll()
                }

                practiceStore.saveManifest(resolvedManifest)

                withContext(Dispatchers.Main) {
                    val latest = _uiState.value
                    libraryStore.saveSetlistFromLive(
                        setlist = sourceSet,
                        chartsBySongId = latest.chartsBySongId,
                        pdfFilesBySongId = latest.pdfFilesBySongId,
                        musicXmlBySongId = latest.musicXmlBySongId,
                        variantChartsById = latest.variantChartsById,
                        variantPdfFilesById = latest.variantPdfFilesById,
                        variantMusicXmlById = latest.variantMusicXmlById,
                        setlistIdOverride = resolvedManifest.setlistId,
                        setlistNameOverride = resolvedManifest.setlistName,
                        practiceManifest = resolvedManifest,
                    )
                    _uiState.value = _uiState.value.copy(
                        practiceDownloadState = PracticeDownloadState.Completed("Saved \"${resolvedManifest.setlistName}\" for Practice!")
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        practiceDownloadState = PracticeDownloadState.Failed(e.localizedMessage ?: "Practice download failed.")
                    )
                }
            }
        }
    }

    fun clearLiveCache() {
        store.clearCachedSetlistAndCharts()
        val cur = _uiState.value
        val clearedStage = cur.stageSource == StageSource.Live
        _uiState.value = cur.copy(
            liveSessionSetlist = null,
            setlist = if (clearedStage) null else cur.setlist,
            liveSongIndex = if (clearedStage) 0 else cur.liveSongIndex,
            viewedSongIndex = if (clearedStage) 0 else cur.viewedSongIndex,
            activeSectionId = null,
            nextSectionId = null,
            enqueuedSectionId = null,
            enqueuedSectionName = null,
        )
    }

    fun loadDemoChart() {
        val demoChordPro = """
            {title: Amazing Grace (Demo)}
            {artist: Public Domain}
            {key: G}

            [Intro]
            [G]   [G7]   [C]   [G]

            [Verse 1]
            A[G]mazing [G7]grace how [C]sweet the [G]sound
            That saved a [Em]wretch like [D]me
            I [G]once was [G7]lost but [C]now am [G]found
            Was blind but [D]now I [G]see

            [Verse 2]
            'Twas [G]grace that [G7]taught my [C]heart to [G]fear
            And grace my [Em]fears re[D]lieved
            How [G]precious [G7]did that [C]grace ap[G]pear
            The hour I [D]first be[G]lieved

            [Verse 3]
            Through [G]many [G7]dangers, [C]toils and [G]snares
            I have al[Em]ready [D]come
            'Tis [G]grace hath [G7]brought me [C]safe thus [G]far
            And grace will [D]lead me [G]home

            [Outro]
            [G]   [C]   [D]   [G]
        """.trimIndent()
        exitPracticeMode()
        disconnect(clearReconnect = true)
        val chart = ChordProParser.parse(demoChordPro, defaultTitle = "Amazing Grace (Demo)", defaultKey = "G")
        val sections = chart.sections.map {
            ArrangementSectionRef(id = it.id, name = it.name, abbreviation = it.abbreviation)
        }
        val summary = ChartSetlistSongSummary(
            songId = chart.id,
            title = chart.title,
            artist = chart.artist,
            bpm = 72.0,
            originalKey = chart.baseKey,
            effectiveKey = chart.baseKey,
            transposeSemitones = 0,
            timeSignatureNumerator = 3,
            timeSignatureDenominator = 4,
            sections = sections,
            chartRevisionHash = chart.revisionHash,
            hasPdf = false,
        )
        val response = ChartSetlistResponse(
            setlistId = UUID.randomUUID().toString(),
            setlistName = "Demo Setlist",
            activeSongIndex = 0,
            songs = listOf(summary),
        )
        _uiState.value = _uiState.value.copy(
            stageSource = StageSource.Live,
            setlist = response,
            chartsBySongId = _uiState.value.chartsBySongId + (chart.id to chart),
            liveSongIndex = 0,
            viewedSongIndex = 0,
            isFollowingLive = false,
            activeSectionId = sections.firstOrNull()?.id,
            nextSectionId = sections.getOrNull(1)?.id,
            enqueuedSectionId = null,
            enqueuedSectionName = null,
        )
        applySongMetadataDefaults()
    }

    fun importOfflineBytes(fileName: String, bytes: ByteArray) {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext == "jellyset") {
            val bundle = json.decodeFromString<JellySetlistBundle>(bytes.toString(Charsets.UTF_8))
            disconnect(clearReconnect = true)
            val response = ChartSetlistResponse(
                protocolVersion = CHART_SYNC_PROTOCOL_VERSION,
                setlistId = bundle.setlistId,
                setlistName = bundle.setlistName,
                activeSongIndex = 0,
                songs = bundle.songs,
            )
            val nextCharts = _uiState.value.chartsBySongId.toMutableMap()
            for ((key, chart) in bundle.charts) {
                nextCharts[key] = chart
                store.saveCachedChart(chart, key)
            }
            store.saveCachedSetlist(response)
            _uiState.value = _uiState.value.copy(
                setlist = response,
                chartsBySongId = nextCharts,
                liveSongIndex = 0,
                viewedSongIndex = 0,
                isFollowingLive = false,
            )
            applySongMetadataDefaults()
            return
        }

        val chart = if (ext == "jellychart") {
            json.decodeFromString<SongChart>(bytes.toString(Charsets.UTF_8))
        } else {
            val text = bytes.toString(Charsets.UTF_8)
            val fallbackTitle = fileName.substringBeforeLast('.')
            val isChordPro = text.contains('{') || Regex("\\[[A-G][#b♯♭]?[^\\]]*\\]").containsMatchIn(text)
            if (isChordPro) {
                ChordProParser.parse(text, defaultTitle = fallbackTitle, defaultKey = "C")
            } else {
                PlainTextChartParser.parse(text, defaultTitle = fallbackTitle, defaultKey = "C")
            }
        }
        disconnect(clearReconnect = true)
        val sections = chart.sections.map {
            ArrangementSectionRef(id = it.id, name = it.name, abbreviation = it.abbreviation)
        }
        val summary = ChartSetlistSongSummary(
            songId = chart.id,
            title = chart.title.ifEmpty { fileName.substringBeforeLast('.') },
            artist = chart.artist,
            bpm = 120.0,
            originalKey = chart.baseKey,
            effectiveKey = chart.baseKey,
            transposeSemitones = 0,
            sections = sections,
            chartRevisionHash = chart.revisionHash,
            hasPdf = false,
        )
        val response = ChartSetlistResponse(
            setlistId = UUID.randomUUID().toString(),
            setlistName = "Offline Import",
            activeSongIndex = 0,
            songs = listOf(summary),
        )
        store.saveCachedChart(chart, chart.id)
        store.saveCachedSetlist(response)
        _uiState.value = _uiState.value.copy(
            stageSource = StageSource.Live,
            setlist = response,
            chartsBySongId = _uiState.value.chartsBySongId + (chart.id to chart),
            liveSongIndex = 0,
            viewedSongIndex = 0,
            isFollowingLive = false,
        )
        applySongMetadataDefaults()
    }

    fun loadDrawings(drawingKey: String, legacyFallbackSongId: String? = null): List<InkStroke> =
        store.loadDrawingStrokes(drawingKey, legacyFallbackSongId)

    fun saveDrawings(drawingKey: String, strokes: List<InkStroke>) {
        store.saveDrawingStrokes(strokes, drawingKey)
    }

    private fun openWebSocket(host: String, port: Int, passcode: String?) {
        _uiState.value = _uiState.value.copy(connectionState = JellyConnectionState.Connecting(targetDisplayName))
        val request = Request.Builder().url("ws://$host:$port/ws").build()
        val socket = wsHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val hello = ChartClientHello(
                    role = ChartClientRole.CHARTS,
                    deviceName = Build.MODEL ?: "Android",
                    protocolVersion = CHART_SYNC_PROTOCOL_VERSION,
                    passcode = passcode,
                )
                webSocket.send(json.encodeToString(hello))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch {
                    if (this@JellySyncClient.webSocket !== webSocket) return@launch
                    handleIncomingText(text)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch {
                    if (this@JellySyncClient.webSocket !== webSocket) return@launch
                    handleSocketFailure(t)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scope.launch {
                    if (this@JellySyncClient.webSocket !== webSocket) return@launch
                    if (shouldAutoReconnect && code != 1000) {
                        handleSocketFailure(IllegalStateException(reason.ifEmpty { "Connection closed" }))
                    }
                }
            }
        })
        this.webSocket = socket
    }

    private fun handleIncomingText(text: String) {
        if (text.contains("\"welcome\"")) {
            val welcome = runCatching { json.decodeFromString<ChartServerWelcome>(text) }.getOrNull()
            if (welcome != null && welcome.type == "welcome") {
                reconnectStartedAtMs = null
                reconnectAttempt = 0
                acquireLowLatencyWifiLock()
                _uiState.value = _uiState.value.copy(
                    connectionState = JellyConnectionState.Connected(welcome.hostName),
                    isFollowingLive = true,
                )
                scope.launch { fetchSetlistAndCharts() }
                return
            }
        }

        val event = runCatching { json.decodeFromString<ChartSyncEvent>(text) }.getOrNull() ?: return
        val state = _uiState.value

        when (event) {
            is ChartSyncEvent.AuthRequired -> {
                shouldAutoReconnect = false
                disconnect(clearReconnect = false)
                targetHost?.let { host ->
                    _uiState.value = _uiState.value.copy(
                        connectionState = JellyConnectionState.AuthRequired(host, targetPort, targetDisplayName)
                    )
                }
            }
            is ChartSyncEvent.AuthFailed -> {
                shouldAutoReconnect = false
                disconnect(clearReconnect = false)
                _uiState.value = _uiState.value.copy(
                    connectionState = JellyConnectionState.Error(
                        if (event.locked) "Too many attempts. Wait 30s." else "Incorrect passcode"
                    )
                )
            }
            is ChartSyncEvent.SetlistUpdated -> {
                predictiveNextSongId = null
                _uiState.value = _uiState.value.copy(liveSongIndex = event.activeSongIndex)
                syncViewedSongToLiveIfNeeded()
                scope.launch { fetchSetlistAndCharts() }
            }
            is ChartSyncEvent.SongChanged -> {
                predictiveNextSongId = null
                stopLocalClock()
                _uiState.value = _uiState.value.copy(
                    liveSongIndex = event.songIndex,
                    activeSectionId = null,
                    nextSectionId = null,
                    enqueuedSectionId = null,
                    enqueuedSectionName = null,
                )
                syncViewedSongToLiveIfNeeded()
                val cur = _uiState.value
                if (cur.isFollowingLive && cur.currentViewedSong?.songId == event.songId) {
                    liveTimeSignatureNumerator = event.timeSignatureNumerator.coerceAtLeast(1)
                    liveTimeSignatureDenominator = event.timeSignatureDenominator.coerceAtLeast(1)
                    _uiState.value = cur.copy(
                        liveKey = event.effectiveKey,
                        liveBPM = event.bpm,
                        liveTimeSignature = "${event.timeSignatureNumerator}/${event.timeSignatureDenominator}",
                    )
                }
                scope.launch {
                    ensureChartLoaded(event.songId, event.chartRevisionHash, null)
                    val s = _uiState.value.setlist?.songs?.firstOrNull { it.songId == event.songId }
                    val activeVar = s?.let { activeVariant(it) }
                    if (s != null && activeVar != null && (!activeVar.isDefault || activeVar.hasMusicXml)) {
                        ensureVariantLoaded(event.songId, activeVar)
                    }
                    syncViewedSongToLiveIfNeeded()
                }
            }
            is ChartSyncEvent.SectionStarted -> {
                if (state.isFollowingLive && state.currentViewedSong?.songId == event.songId) {
                    _uiState.value = state.copy(
                        activeSectionId = event.sectionId,
                        enqueuedSectionId = if (state.enqueuedSectionId == event.sectionId) null else state.enqueuedSectionId,
                        enqueuedSectionName = if (state.enqueuedSectionId == event.sectionId) null else state.enqueuedSectionName,
                    )
                    if (_preScrollSectionId.value == event.sectionId) {
                        _preScrollSectionId.value = null
                    }
                    updateSectionBarProgress()
                }
            }
            is ChartSyncEvent.SectionNext -> {
                if (state.isFollowingLive && state.currentViewedSong?.songId == event.songId) {
                    _uiState.value = state.copy(nextSectionId = event.sectionId)
                }
            }
            is ChartSyncEvent.SectionEnqueued -> {
                if (state.isFollowingLive && state.currentViewedSong?.songId == event.songId) {
                    _uiState.value = state.copy(
                        enqueuedSectionId = event.sectionId,
                        enqueuedSectionName = event.sectionName,
                    )
                }
            }
            is ChartSyncEvent.LoopChanged -> {
                if (state.isFollowingLive && state.currentViewedSong?.songId == event.songId) {
                    _uiState.value = state.copy(
                        isLoopActive = event.isLoopActive,
                        loopMode = event.loopMode,
                        loopedSectionId = event.loopedSectionId,
                    )
                    if (event.isLoopActive) _preScrollSectionId.value = null
                } else if (state.isFollowingLive && event.isLoopActive && predictiveNextSongId != null) {
                    predictiveNextSongId = null
                    _preScrollSectionId.value = null
                    _uiState.value = state.copy(
                        isLoopActive = true,
                        loopMode = event.loopMode,
                        loopedSectionId = event.loopedSectionId,
                    )
                    syncViewedSongToLiveIfNeeded()
                }
            }
            is ChartSyncEvent.KeyChanged -> {
                if (state.isFollowingLive && state.currentViewedSong?.songId == event.songId) {
                    _uiState.value = state.copy(liveKey = event.effectiveKey)
                }
            }
            is ChartSyncEvent.TempoChanged -> {
                if (state.isFollowingLive && state.currentViewedSong?.songId == event.songId) {
                    liveTimeSignatureNumerator = event.timeSignatureNumerator.coerceAtLeast(1)
                    liveTimeSignatureDenominator = event.timeSignatureDenominator.coerceAtLeast(1)
                    _uiState.value = state.copy(
                        liveBPM = event.bpm,
                        liveTimeSignature = "${event.timeSignatureNumerator}/${event.timeSignatureDenominator}",
                    )
                    clockAnchor?.takeIf { it.songId == event.songId }?.let { existing ->
                        val elapsedSec = ((System.nanoTime() - existing.receivedAtNanos).coerceAtLeast(0L)) / 1_000_000_000.0
                        clockAnchor = existing.copy(
                            currentTime = existing.currentTime + elapsedSec,
                            bar = _transportClock.value.bar,
                            beat = _transportClock.value.beat,
                            bpm = if (event.bpm > 20.0) event.bpm else existing.bpm,
                            timeSigNumerator = liveTimeSignatureNumerator,
                            timeSigDenominator = liveTimeSignatureDenominator,
                            receivedAtNanos = System.nanoTime(),
                        )
                    }
                    updateSectionBarProgress()
                }
            }
            is ChartSyncEvent.DirectionalCueFired -> {
                if (state.isFollowingLive && state.currentViewedSong?.songId == event.songId) {
                    _uiState.value = state.copy(activeDirectionalCue = event.label)
                    cueDismissJob?.cancel()
                    cueDismissJob = scope.launch {
                        delay(3_000L)
                        _uiState.value = _uiState.value.copy(activeDirectionalCue = null)
                    }
                }
            }
            is ChartSyncEvent.TransportTick -> {
                val predicted = predictiveNextSongId
                if (predicted != null && event.songId != predicted) {
                    if (!event.isPlaying) {
                        predictiveNextSongId = null
                        _transportClock.value = _transportClock.value.copy(isPlaying = false)
                        stopLocalClock()
                        syncViewedSongToLiveIfNeeded()
                    }
                    return
                }
                if (!state.isFollowingLive || state.currentViewedSong?.songId != event.songId) {
                    if (_transportClock.value.isPlaying != event.isPlaying) {
                        _transportClock.value = _transportClock.value.copy(isPlaying = event.isPlaying)
                    }
                    stopLocalClock()
                    return
                }
                val prevBar = _transportClock.value.bar
                val prevBeat = _transportClock.value.beat
                _transportClock.value = _transportClock.value.copy(
                    isPlaying = event.isPlaying,
                    bar = event.bar,
                    beat = event.beat,
                )
                if (event.isPlaying) {
                    val effectiveBPM = if (state.liveBPM > 20.0) state.liveBPM else (state.currentViewedSong?.bpm ?: 120.0)
                    val nowNanos = System.nanoTime()
                    progressClock.syncTransportTime(event.currentTime, nowNanos)
                    progressClock.bpm = effectiveBPM
                    progressClock.timeSignatureNumerator = liveTimeSignatureNumerator.coerceAtLeast(1)
                    progressClock.timeSignatureDenominator = liveTimeSignatureDenominator.coerceAtLeast(1)
                    if (event.bar > prevBar || (event.bar == prevBar && event.beat > prevBeat) || progressClock.lastBeatNanos == 0L) {
                        progressClock.lastBeatNanos = nowNanos
                    }
                    clockAnchor = ClockAnchor(
                        songId = event.songId,
                        currentTime = event.currentTime,
                        bar = event.bar,
                        beat = event.beat,
                        bpm = effectiveBPM,
                        timeSigNumerator = liveTimeSignatureNumerator,
                        timeSigDenominator = liveTimeSignatureDenominator,
                        receivedAtNanos = nowNanos,
                    )
                    updateSectionBarProgress()
                    updatePreScrollSection(event.currentTime, state.currentViewedSong?.sections.orEmpty())
                    startLocalClock()
                } else {
                    stopLocalClock()
                }
            }
            is ChartSyncEvent.Heartbeat -> Unit
        }
    }

    private fun handleSocketFailure(error: Throwable) {
        stopLocalClock()
        releaseLowLatencyWifiLock()
        webSocket = null
        val host = targetHost
        if (!shouldAutoReconnect || host == null) {
            _uiState.value = _uiState.value.copy(
                connectionState = JellyConnectionState.Error(error.localizedMessage ?: "Socket error")
            )
            return
        }
        val now = System.currentTimeMillis()
        if (reconnectStartedAtMs == null) {
            reconnectStartedAtMs = now
        }
        val startedAt = reconnectStartedAtMs ?: now
        val elapsedMs = now - startedAt
        if (elapsedMs >= reconnectTimeoutMs) {
            shouldAutoReconnect = false
            reconnectJob?.cancel()
            reconnectJob = null
            reconnectStartedAtMs = null
            reconnectAttempt = 0
            _uiState.value = _uiState.value.copy(connectionState = JellyConnectionState.Disconnected)
            return
        }

        val rawDelay = reconnectBackoffMs[minOf(reconnectAttempt, reconnectBackoffMs.lastIndex)]
        val delayMs = minOf(rawDelay, maxOf(500L, reconnectTimeoutMs - elapsedMs))
        reconnectAttempt += 1
        val remainingSec = maxOf(1, ((reconnectTimeoutMs - elapsedMs) / 1000.0).roundToInt())

        _uiState.value = _uiState.value.copy(
            connectionState = JellyConnectionState.Connecting("$targetDisplayName (reconnecting, ${remainingSec}s)")
        )
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!shouldAutoReconnect) return@launch
            val currentElapsed = System.currentTimeMillis() - (reconnectStartedAtMs ?: System.currentTimeMillis())
            if (currentElapsed >= reconnectTimeoutMs) {
                shouldAutoReconnect = false
                reconnectJob = null
                reconnectStartedAtMs = null
                reconnectAttempt = 0
                _uiState.value = _uiState.value.copy(connectionState = JellyConnectionState.Disconnected)
                return@launch
            }
            openWebSocket(host, targetPort, activePasscode)
        }
    }

    private fun acquireLowLatencyWifiLock() {
        if (lowLatencyWifiLock?.isHeld == true) return
        runCatching {
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            val lock = wifiManager?.createWifiLock(mode, "JellyLowLatencyLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            lowLatencyWifiLock = lock
        }
    }

    private fun releaseLowLatencyWifiLock() {
        runCatching {
            if (lowLatencyWifiLock?.isHeld == true) {
                lowLatencyWifiLock?.release()
            }
        }
        lowLatencyWifiLock = null
    }

    private fun makeHttpRequest(path: String): Request? {
        val host = targetHost ?: return null
        val builder = Request.Builder().url("http://$host:$targetPort$path")
        activePasscode?.takeIf { it.isNotEmpty() }?.let {
            builder.addHeader("X-Charts-Passcode", it)
        }
        return builder.build()
    }

    private suspend fun fetchSetlistAndCharts() {
        val req = makeHttpRequest("/api/charts/setlist") ?: return
        try {
            val body = withContext(Dispatchers.IO) {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) resp.body?.string() else null
                }
            } ?: return
            val decoded = json.decodeFromString<ChartSetlistResponse>(body)
            store.saveCachedSetlist(decoded)
            val cur = _uiState.value
            _uiState.value = cur.copy(
                liveSessionSetlist = decoded,
                setlist = if (cur.stageSource == StageSource.Live) decoded else cur.setlist,
                liveSongIndex = decoded.activeSongIndex,
            )
            syncViewedSongToLiveIfNeeded()
            applySongMetadataDefaults()
            updateSectionBarProgress()

            for (song in decoded.songs) {
                ensureChartLoaded(song.songId, song.chartRevisionHash, song.hasPdf)
                for (variant in song.chartVariants) {
                    if (!variant.isDefault || variant.hasMusicXml) {
                        ensureVariantLoaded(song.songId, variant)
                    }
                }
            }
            if (_uiState.value.settings.autoSaveSyncedChartsToLibrary) {
                for (song in decoded.songs) {
                    saveSongToLibrary(song)
                }
            }
            syncViewedSongToLiveIfNeeded()
        } catch (_: Exception) {
        }
    }

    private fun updatedDefaultVariantCharts(
        state: JellyUiState,
        songId: String,
        chart: SongChart,
    ): Map<String, SongChart> {
        val songs = state.liveSessionSetlist?.songs.orEmpty() + state.setlist?.songs.orEmpty()
        val defaultIds = songs.filter { it.songId == songId }
            .mapNotNull { s -> s.chartVariants.firstOrNull { it.isDefault }?.id }
        if (defaultIds.isEmpty()) return state.variantChartsById
        val next = state.variantChartsById.toMutableMap()
        for (id in defaultIds) {
            next[id] = chart
        }
        return next
    }

    private suspend fun ensureChartLoaded(songId: String, revisionHash: String?, hasPdfHint: Boolean?) {
        store.loadCachedChart(songId, revisionHash)?.let { cached ->
            val updatedVariants = updatedDefaultVariantCharts(_uiState.value, songId, cached)
            _uiState.value = _uiState.value.copy(
                chartsBySongId = _uiState.value.chartsBySongId + (songId to cached),
                variantChartsById = updatedVariants,
            )
            when (cached.sourceFormat) {
                ChartSourceFormat.PDF -> {
                    val pdfFile = store.loadCachedPdfFile(songId)
                    if (pdfFile != null) {
                        _uiState.value = _uiState.value.copy(
                            pdfFilesBySongId = _uiState.value.pdfFilesBySongId + (songId to pdfFile)
                        )
                        return
                    }
                }
                ChartSourceFormat.MUSIC_XML -> {
                    val xml = store.loadCachedMusicXml(songId)
                    if (xml != null) {
                        _uiState.value = _uiState.value.copy(
                            musicXmlBySongId = _uiState.value.musicXmlBySongId + (songId to xml)
                        )
                        return
                    }
                }
                ChartSourceFormat.STRUCTURED -> return
            }
        }

        if (revisionHash == null && hasPdfHint != true) return
        val req = makeHttpRequest("/api/charts/song/$songId") ?: return
        try {
            val body = withContext(Dispatchers.IO) {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) resp.body?.string() else null
                }
            } ?: return
            val chart = json.decodeFromString<SongChart>(body)
            store.saveCachedChart(chart, songId)
            val updatedVariants = updatedDefaultVariantCharts(_uiState.value, songId, chart)
            _uiState.value = _uiState.value.copy(
                chartsBySongId = _uiState.value.chartsBySongId + (songId to chart),
                variantChartsById = updatedVariants,
            )
            when (chart.sourceFormat) {
                ChartSourceFormat.PDF -> fetchPdf(songId)
                ChartSourceFormat.MUSIC_XML -> fetchMusicXml(songId)
                ChartSourceFormat.STRUCTURED -> Unit
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun ensureVariantLoaded(songId: String, variant: ChartVariantSummary) {
        store.loadCachedChart(variant.id, variant.revisionHash)?.let { cached ->
            _uiState.value = _uiState.value.copy(
                variantChartsById = _uiState.value.variantChartsById + (variant.id to cached)
            )
            when (cached.sourceFormat) {
                ChartSourceFormat.PDF -> {
                    val pdfFile = store.loadCachedPdfFile(variant.id)
                    if (pdfFile != null) {
                        _uiState.value = _uiState.value.copy(
                            variantPdfFilesById = _uiState.value.variantPdfFilesById + (variant.id to pdfFile)
                        )
                        return
                    }
                }
                ChartSourceFormat.MUSIC_XML -> {
                    val xml = store.loadCachedMusicXml(variant.id)
                    if (xml != null) {
                        _uiState.value = _uiState.value.copy(
                            variantMusicXmlById = _uiState.value.variantMusicXmlById + (variant.id to xml)
                        )
                        return
                    }
                }
                ChartSourceFormat.STRUCTURED -> return
            }
        }

        val req = makeHttpRequest("/api/charts/song/$songId/variant/${variant.id}") ?: return
        try {
            val body = withContext(Dispatchers.IO) {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) resp.body?.string() else null
                }
            } ?: return
            val chart = json.decodeFromString<SongChart>(body)
            store.saveCachedChart(chart, variant.id)
            _uiState.value = _uiState.value.copy(
                variantChartsById = _uiState.value.variantChartsById + (variant.id to chart)
            )
            when (chart.sourceFormat) {
                ChartSourceFormat.PDF -> fetchVariantPdf(songId, variant.id)
                ChartSourceFormat.MUSIC_XML -> fetchVariantMusicXml(songId, variant.id)
                ChartSourceFormat.STRUCTURED -> Unit
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchPdf(songId: String) {
        val req = makeHttpRequest("/api/charts/song/$songId/pdf") ?: return
        try {
            val bytes = withContext(Dispatchers.IO) {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) resp.body?.bytes() else null
                }
            } ?: return
            store.saveCachedPdf(bytes, songId)
            store.loadCachedPdfFile(songId)?.let { file ->
                _uiState.value = _uiState.value.copy(
                    pdfFilesBySongId = _uiState.value.pdfFilesBySongId + (songId to file)
                )
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchMusicXml(songId: String) {
        val req = makeHttpRequest("/api/charts/song/$songId/musicxml") ?: return
        try {
            val bytes = withContext(Dispatchers.IO) {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) resp.body?.bytes() else null
                }
            } ?: return
            store.saveCachedMusicXml(bytes, songId)
            _uiState.value = _uiState.value.copy(
                musicXmlBySongId = _uiState.value.musicXmlBySongId + (songId to bytes)
            )
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchVariantPdf(songId: String, variantId: String) {
        val req = makeHttpRequest("/api/charts/song/$songId/variant/$variantId/pdf") ?: return
        try {
            val bytes = withContext(Dispatchers.IO) {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) resp.body?.bytes() else null
                }
            } ?: return
            store.saveCachedPdf(bytes, variantId)
            store.loadCachedPdfFile(variantId)?.let { file ->
                _uiState.value = _uiState.value.copy(
                    variantPdfFilesById = _uiState.value.variantPdfFilesById + (variantId to file)
                )
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchVariantMusicXml(songId: String, variantId: String) {
        val req = makeHttpRequest("/api/charts/song/$songId/variant/$variantId/musicxml") ?: return
        try {
            val bytes = withContext(Dispatchers.IO) {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) resp.body?.bytes() else null
                }
            } ?: return
            store.saveCachedMusicXml(bytes, variantId)
            _uiState.value = _uiState.value.copy(
                variantMusicXmlById = _uiState.value.variantMusicXmlById + (variantId to bytes)
            )
        } catch (_: Exception) {
        }
    }

    private fun resolveFollowedSongIndex(liveIdx: Int, state: JellyUiState = _uiState.value): Int {
        val songs = state.setlist?.songs ?: return 0
        if (songs.isEmpty()) return 0
        val clamped = liveIdx.coerceIn(0, songs.lastIndex)
        if (!isSongSkipped(songs[clamped], state)) return clamped
        for (idx in (clamped + 1) until songs.size) {
            if (!isSongSkipped(songs[idx], state)) return idx
        }
        for (idx in (clamped - 1) downTo 0) {
            if (!isSongSkipped(songs[idx], state)) return idx
        }
        return clamped
    }

    private fun syncViewedSongToLiveIfNeeded() {
        val state = _uiState.value
        if (!state.isFollowingLive) return
        val songs = state.setlist?.songs ?: return
        if (songs.isEmpty()) return
        val targetIdx = resolveFollowedSongIndex(state.liveSongIndex, state)
        if (state.viewedSongIndex != targetIdx) {
            if (targetIdx != state.liveSongIndex) {
                stopLocalClock()
                _uiState.value = state.copy(
                    viewedSongIndex = targetIdx,
                    activeSectionId = null,
                    nextSectionId = null,
                    enqueuedSectionId = null,
                    enqueuedSectionName = null,
                )
            } else {
                _uiState.value = state.copy(viewedSongIndex = targetIdx)
            }
            applySongMetadataDefaults()
        }
    }

    private fun applySongMetadataDefaults() {
        val state = _uiState.value
        val song = state.currentViewedSong ?: return
        liveTimeSignatureNumerator = song.timeSignatureNumerator.coerceAtLeast(1)
        liveTimeSignatureDenominator = song.timeSignatureDenominator.coerceAtLeast(1)
        _uiState.value = state.copy(
            liveKey = song.effectiveKey,
            liveBPM = song.bpm,
            liveTimeSignature = "${song.timeSignatureNumerator}/${song.timeSignatureDenominator}",
        )
    }

    // MARK: - Event-Scheduled Beat Clock, Lookahead & Stage 2 Transitions

    private fun startLocalClock() {
        clockJob?.cancel()
        clockJob = scope.launch {
            while (isActive) {
                tickLocalClock()
                val delayMs = (nextClockWakeupDelay() * 1000.0).toLong().coerceAtLeast(15L)
                delay(delayMs)
            }
        }
    }

    private fun stopLocalClock() {
        clockJob?.cancel()
        clockJob = null
        clockAnchor = null
        _preScrollSectionId.value = null
        progressClock.resetTimeAnchor()
        progressClock.activeSectionStartTime = null
        progressClock.activeSectionDuration = null
        progressClock.activeSectionFillDuration = null
        val cur = _transportClock.value
        if (cur.sectionBar != 0 || cur.sectionTotalBars != 0) {
            _transportClock.value = cur.copy(sectionBar = 0, sectionTotalBars = 0)
        }
    }

    private fun updateSectionBarProgress() {
        val state = _uiState.value
        val curClock = _transportClock.value
        val song = state.currentViewedSong
        val secId = state.activeSectionId
        val sec = if (secId != null) song?.sections?.firstOrNull { it.id == secId } else null

        if (!curClock.isPlaying || (!state.isFollowingLive && !state.isPracticeModeActive) || (state.stageSource != StageSource.Live && !state.isPracticeModeActive) || song == null || sec == null) {
            progressClock.activeSectionStartTime = null
            progressClock.activeSectionDuration = null
            progressClock.activeSectionFillDuration = null
            if (curClock.sectionBar != 0 || curClock.sectionTotalBars != 0) {
                _transportClock.value = curClock.copy(sectionBar = 0, sectionTotalBars = 0)
            }
            return
        }

        val startBar = sec.startBar
        val barCount = sec.barCount
        val start = sec.startTime
        val end = sec.endTime

        if (start != null && end != null && end > start) {
            val duration = end - start
            progressClock.activeSectionStartTime = start
            progressClock.activeSectionDuration = duration
            val secIdx = song.sections.indexOfFirst { it.id == secId }
            val hasUpcomingTarget = !state.isLoopActive && (state.enqueuedSectionId != null || (secIdx >= 0 && secIdx + 1 < song.sections.size))
            progressClock.activeSectionFillDuration = if (hasUpcomingTarget) {
                val speed = if (state.isPracticeModeActive) practiceEngine.mixState.value.playbackSpeed else 1.0
                val songTimeLead = sectionTransitionDuration * speed.coerceIn(0.25, 2.0)
                val effectiveLead = minOf(songTimeLead, maxOf(0.08, duration * 0.4))
                maxOf(0.15, duration - effectiveLead)
            } else {
                duration
            }
        } else {
            progressClock.activeSectionStartTime = null
            progressClock.activeSectionDuration = null
            progressClock.activeSectionFillDuration = null
        }

        val totalBars: Int
        val currentSecBar: Int

        if (startBar != null && barCount != null && startBar > 0 && barCount > 0) {
            // Exact beat-grid bar coordinates from host (tempo-change & time-signature aware).
            totalBars = maxOf(1, barCount)
            currentSecBar = (curClock.bar - startBar + 1).coerceIn(1, totalBars)
        } else if (start != null && end != null && end > start) {
            // Fallback for hosts that don't yet send startBar/barCount:
            // Use time elapsed within THIS section (immune to earlier tempo/time-sig changes).
            val bpm = if (state.liveBPM > 20.0) state.liveBPM else if (song.bpm > 20.0) song.bpm else 120.0
            val tsNum = liveTimeSignatureNumerator.coerceAtLeast(1)
            val tsDen = liveTimeSignatureDenominator.coerceAtLeast(1)
            val barSec = (60.0 / bpm) * (4.0 / tsDen.toDouble()) * tsNum.toDouble()
            if (barSec <= 0.0) return

            totalBars = maxOf(1, ((end - start) / barSec).roundToInt())
            val anchor = clockAnchor
            if (state.isPracticeModeActive) {
                val elapsedInSection = (practiceEngine.playhead.currentTime - start).coerceAtLeast(0.0)
                currentSecBar = (kotlin.math.floor((elapsedInSection + 0.08) / barSec).toInt() + 1).coerceIn(1, totalBars)
            } else if (anchor != null && anchor.songId == song.songId) {
                val elapsedSec = ((System.nanoTime() - anchor.receivedAtNanos).coerceAtLeast(0L)) / 1_000_000_000.0
                val estimatedTime = anchor.currentTime + elapsedSec
                val elapsedInSection = (estimatedTime - start).coerceAtLeast(0.0)
                currentSecBar = (kotlin.math.floor((elapsedInSection + 0.08) / barSec).toInt() + 1).coerceIn(1, totalBars)
            } else {
                val sectionStartBar = (start / barSec).roundToInt() + 1
                currentSecBar = (curClock.bar - sectionStartBar + 1).coerceIn(1, totalBars)
            }
        } else {
            if (curClock.sectionBar != 0 || curClock.sectionTotalBars != 0) {
                _transportClock.value = curClock.copy(sectionBar = 0, sectionTotalBars = 0)
            }
            return
        }

        if (curClock.sectionBar != currentSecBar || curClock.sectionTotalBars != totalBars) {
            _transportClock.value = curClock.copy(sectionBar = currentSecBar, sectionTotalBars = totalBars)
        }
    }

    private fun updatePreScrollSection(
        currentTime: Double,
        sections: List<ArrangementSectionRef>,
        playbackSpeed: Double = 1.0,
    ) {
        val state = _uiState.value
        val activeId = state.activeSectionId
        val activeIdx = if (activeId != null) sections.indexOfFirst { it.id == activeId } else -1
        val activeStart = if (activeIdx >= 0) sections[activeIdx].startTime else null
        val activeEnd = if (activeIdx >= 0) sections[activeIdx].endTime else null

        if (!_transportClock.value.isPlaying || state.isLoopActive || activeId == null || activeStart == null || activeEnd == null || activeEnd <= activeStart) {
            if (_preScrollSectionId.value != null) _preScrollSectionId.value = null
            return
        }

        val targetId = state.enqueuedSectionId ?: sections.getOrNull(activeIdx + 1)?.id
        if (targetId == null || targetId == activeId) {
            if (_preScrollSectionId.value != null) _preScrollSectionId.value = null
            return
        }

        val songTimeLead = sectionTransitionDuration * playbackSpeed.coerceIn(0.25, 2.0)
        val effectiveLead = minOf(songTimeLead, maxOf(0.08, (activeEnd - activeStart) * 0.4))
        val remaining = activeEnd - currentTime
        if (remaining <= effectiveLead && remaining > -0.30) {
            if (_preScrollSectionId.value != targetId) _preScrollSectionId.value = targetId
        } else if (_preScrollSectionId.value != null) {
            _preScrollSectionId.value = null
        }
    }

    private fun beatDuration(anchor: ClockAnchor): Double {
        if (anchor.bpm <= 20.0) return 0.5
        return (60.0 / anchor.bpm) * (4.0 / anchor.timeSigDenominator.coerceAtLeast(1))
    }

    private fun seamlessTransitionTriggerTime(song: ChartSetlistSongSummary, bpm: Double, state: JellyUiState): Double? {
        val songs = state.setlist?.songs ?: return null
        if (state.liveSongIndex + 1 >= songs.size) return null
        val tType = song.transitionType ?: return null
        if (tType != "autoLink" && tType != "overlap" && tType != "crossfade") return null
        val startTime = song.transitionStartTime ?: return null
        if (startTime <= 0.0) return null
        val earlyLead = if (tType == "autoLink" && bpm > 20.0 && state.settings.autoLinkLookaheadBeats > 0) {
            (60.0 / bpm) * state.settings.autoLinkLookaheadBeats
        } else {
            0.0
        }
        return (startTime - earlyLead).coerceAtLeast(0.0)
    }

    private fun nextClockWakeupDelay(): Double {
        val anchor = clockAnchor ?: return 0.25
        val state = _uiState.value
        val elapsed = ((System.nanoTime() - anchor.receivedAtNanos).coerceAtLeast(0L)) / 1_000_000_000.0

        var nextDelay = 0.25
        if (anchor.bpm > 20.0) {
            val bd = beatDuration(anchor)
            val nextBeatIndex = floor((elapsed - BEAT_FALLBACK_GRACE_SECONDS).coerceAtLeast(0.0) / bd) + 1.0
            val nextBeatTime = nextBeatIndex * bd + BEAT_FALLBACK_GRACE_SECONDS
            nextDelay = minOf(nextDelay, (nextBeatTime - elapsed + 0.003).coerceAtLeast(0.015))
        }
        if (!state.isLoopActive) {
            val activeId = state.activeSectionId
            val activeSec = if (activeId != null) state.currentViewedSong?.sections?.firstOrNull { it.id == activeId } else null
            val activeStart = activeSec?.startTime
            val activeEnd = activeSec?.endTime
            if (activeStart != null && activeEnd != null && activeEnd > activeStart && (state.enqueuedSectionId != null || state.nextSectionId != null)) {
                val effectiveLead = minOf(sectionTransitionDuration, maxOf(0.08, (activeEnd - activeStart) * 0.4))
                val untilPreScroll = (activeEnd - effectiveLead) - (anchor.currentTime + elapsed)
                if (untilPreScroll > 0.005) {
                    nextDelay = minOf(nextDelay, untilPreScroll + 0.003)
                }
            }
        }
        if (!state.isLoopActive && state.enqueuedSectionId == null) {
            val nextId = state.nextSectionId
            val nextStart = state.currentViewedSong?.sections?.firstOrNull { it.id == nextId }?.startTime
            if (nextStart != null) {
                val until = nextStart - (anchor.currentTime + elapsed)
                if (until > 0.005) nextDelay = minOf(nextDelay, until + 0.003)
            }
        }
        if (predictiveNextSongId == null && !state.isLoopActive && state.enqueuedSectionId == null) {
            val song = state.currentViewedSong
            val triggerTime = song?.let { seamlessTransitionTriggerTime(it, anchor.bpm, state) }
            if (triggerTime != null) {
                val until = triggerTime - (anchor.currentTime + elapsed)
                if (until > 0.005) nextDelay = minOf(nextDelay, until + 0.003)
            }
        }
        return nextDelay.coerceIn(0.015, 0.5)
    }

    private fun tickLocalClock() {
        val anchor = clockAnchor ?: return
        val state = _uiState.value
        if (!_transportClock.value.isPlaying || !state.isFollowingLive) return
        if (state.currentViewedSong?.songId != anchor.songId) return

        val elapsed = ((System.nanoTime() - anchor.receivedAtNanos).coerceAtLeast(0L)) / 1_000_000_000.0
        if (anchor.bpm > 20.0 && anchor.timeSigNumerator > 0 && elapsed >= BEAT_FALLBACK_GRACE_SECONDS) {
            val bd = beatDuration(anchor)
            val beatsElapsed = floor((elapsed - BEAT_FALLBACK_GRACE_SECONDS) / bd).toInt()
            if (beatsElapsed > 0) {
                val totalZeroBasedBeat = (anchor.beat - 1).coerceAtLeast(0) + beatsElapsed
                val newBar = anchor.bar + (totalZeroBasedBeat / anchor.timeSigNumerator)
                val newBeat = (totalZeroBasedBeat % anchor.timeSigNumerator) + 1
                val curClock = _transportClock.value
                if (curClock.bar != newBar || curClock.beat != newBeat) {
                    progressClock.lastBeatNanos = System.nanoTime()
                    _transportClock.value = curClock.copy(bar = newBar, beat = newBeat)
                }
            }
        }
        updateSectionBarProgress()

        // Predictive Stage 2 flip
        val songs = state.setlist?.songs
        val song = state.currentViewedSong
        if (predictiveNextSongId == null &&
            !state.isLoopActive &&
            state.enqueuedSectionId == null &&
            songs != null &&
            song != null &&
            state.liveSongIndex + 1 < songs.size
        ) {
            val triggerTime = seamlessTransitionTriggerTime(song, anchor.bpm, state)
            if (triggerTime != null && (anchor.currentTime + elapsed) >= triggerTime) {
                val nextLiveIdx = state.liveSongIndex + 1
                val targetIdx = resolveFollowedSongIndex(nextLiveIdx, state)
                predictiveNextSongId = songs[nextLiveIdx].songId
                stopLocalClock()
                _uiState.value = state.copy(
                    viewedSongIndex = targetIdx,
                    enqueuedSectionId = null,
                    enqueuedSectionName = null,
                    activeSectionId = if (targetIdx == nextLiveIdx) songs[nextLiveIdx].sections.firstOrNull()?.id else null,
                    nextSectionId = if (targetIdx == nextLiveIdx) songs[nextLiveIdx].sections.getOrNull(1)?.id else null,
                )
                applySongMetadataDefaults()
                return
            }
        }

        // Zero-lag section lookahead
        if (!state.isLoopActive && state.enqueuedSectionId == null) {
            val nextId = state.nextSectionId
            val sections = state.currentViewedSong?.sections
            if (nextId != null && sections != null) {
                val nextIdx = sections.indexOfFirst { it.id == nextId }
                val nextStart = if (nextIdx >= 0) sections[nextIdx].startTime else null
                if (nextStart != null && (anchor.currentTime + elapsed) >= nextStart) {
                    _uiState.value = state.copy(
                        activeSectionId = nextId,
                        nextSectionId = sections.getOrNull(nextIdx + 1)?.id,
                    )
                    if (_preScrollSectionId.value == nextId) {
                        _preScrollSectionId.value = null
                    }
                    updateSectionBarProgress()
                }
            }
        }
        updatePreScrollSection(anchor.currentTime + elapsed, _uiState.value.currentViewedSong?.sections.orEmpty())
    }

    companion object {
        private const val BEAT_FALLBACK_GRACE_SECONDS = 0.08

        fun formatBPM(bpm: Double): String {
            val rounded = (bpm * 100.0).roundToInt() / 100.0
            if (abs(rounded - rounded.roundToInt()) < 0.005) {
                return "${rounded.roundToInt()}"
            }
            if (abs(rounded * 10.0 - (rounded * 10.0).roundToInt()) < 0.05) {
                return String.format("%.1f", rounded)
            }
            return String.format("%.2f", rounded)
        }
    }
}
