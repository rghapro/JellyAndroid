package com.peanutbutter.jelly.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.pm.PackageInfoCompat
import com.peanutbutter.jelly.chartkit.AccidentalPreference
import com.peanutbutter.jelly.chartkit.ChartDisplayMode
import com.peanutbutter.jelly.chartkit.ChartInstrumentRole
import com.peanutbutter.jelly.chartkit.ChartLine
import com.peanutbutter.jelly.chartkit.ChartLineKind
import com.peanutbutter.jelly.chartkit.ChartVariantSummary
import com.peanutbutter.jelly.chartkit.ChordNotationMode
import com.peanutbutter.jelly.chartkit.ChartSourceFormat
import com.peanutbutter.jelly.chartkit.ChordFormatter
import com.peanutbutter.jelly.chartkit.ChordLyricSegment
import com.peanutbutter.jelly.chartkit.GroupedChartSection
import com.peanutbutter.jelly.chartkit.MusicalKey
import com.peanutbutter.jelly.chartkit.ResolvedChartSection
import com.peanutbutter.jelly.chartkit.SectionMapper
import com.peanutbutter.jelly.chartkit.SongChart
import com.peanutbutter.jelly.sync.AppUpdateState
import com.peanutbutter.jelly.sync.InkPoint
import com.peanutbutter.jelly.sync.InkStroke
import com.peanutbutter.jelly.sync.JellySyncClient
import com.peanutbutter.jelly.sync.JellyUiState
import com.peanutbutter.jelly.sync.PdfScrollDirection
import com.peanutbutter.jelly.sync.SectionProgressColorStyle
import com.peanutbutter.jelly.sync.StageTheme
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartStageScreen(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    onOpenConnect: () -> Unit,
    onToggleSidebar: () -> Unit,
) {
    var isQuickSettingsOpen by remember { mutableStateOf(false) }
    var isFullSettingsOpen by remember { mutableStateOf(false) }
    var isClearCacheConfirmOpen by remember { mutableStateOf(false) }
    var isEditingInk by remember { mutableStateOf(false) }
    var isInkEraserMode by remember { mutableStateOf(false) }
    var selectedInkColorArgb by remember { mutableLongStateOf(0xFFFFB300L) }
    var inkUndoNonce by remember { mutableIntStateOf(0) }
    var inkClearNonce by remember { mutableIntStateOf(0) }
    var manualScrollSectionId by remember { mutableStateOf<String?>(null) }

    val theme = uiState.settings.stageTheme
    val song = uiState.currentViewedSong
    val chart = uiState.currentViewedChart
    val effectiveLiveKey = remember(uiState.liveKey, song?.effectiveKey, chart?.baseKey) {
        val raw = uiState.liveKey.ifEmpty { song?.effectiveKey ?: chart?.baseKey ?: "C" }
        MusicalKey.parse(raw) ?: MusicalKey.parse("C")!!
    }
    val chartBaseKey = remember(chart?.baseKey, song?.originalKey, effectiveLiveKey) {
        MusicalKey.parse(chart?.baseKey ?: song?.originalKey ?: "C") ?: effectiveLiveKey
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JellyTheme.stageBackground(theme)),
    ) {
        StageHeaderBar(
            syncClient = syncClient,
            uiState = uiState,
            effectiveLiveKey = effectiveLiveKey,
            isEditingInk = isEditingInk,
            isQuickSettingsOpen = isQuickSettingsOpen,
            onQuickSettingsOpenChange = { isQuickSettingsOpen = it },
            onOpenFullSettings = {
                isQuickSettingsOpen = false
                isFullSettingsOpen = true
            },
            onToggleSidebar = onToggleSidebar,
            onToggleInk = { isEditingInk = !isEditingInk },
        )

        if (syncClient.isShowingLookaheadForSkippedSong(uiState) && uiState.liveSongSummary?.skipInCharts != true) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF3F51B5).copy(alpha = 0.8f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "UP NEXT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.Black,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF29B6F6))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Text(
                    text = "Now Playing: ${uiState.liveSongSummary?.title ?: "Skipped Track"} (Skipped)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }

        val songs = uiState.setlist?.songs.orEmpty()
        val visibleSongEntries = remember(
            songs,
            uiState.viewedSongIndex,
            uiState.settings.locallySkippedSongIds,
            uiState.settings.skipSongsWithoutCharts,
            uiState.chartsBySongId,
        ) {
            songs.mapIndexedNotNull { idx, s ->
                if (!syncClient.isSongSkipped(s, uiState) || idx == uiState.viewedSongIndex) {
                    idx to s
                } else {
                    null
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (visibleSongEntries.isNotEmpty()) {
                val currentPagePos = visibleSongEntries.indexOfFirst { it.first == uiState.viewedSongIndex }.coerceAtLeast(0)
                val pagerState = rememberPagerState(
                    initialPage = currentPagePos,
                    pageCount = { visibleSongEntries.size },
                )

                LaunchedEffect(uiState.viewedSongIndex, uiState.setlist?.setlistId, visibleSongEntries.size) {
                    val targetPage = visibleSongEntries.indexOfFirst { it.first == uiState.viewedSongIndex }
                    if (targetPage >= 0 && pagerState.currentPage != targetPage && !pagerState.isScrollInProgress) {
                        pagerState.scrollToPage(targetPage)
                    }
                }

                LaunchedEffect(pagerState.settledPage) {
                    val entry = visibleSongEntries.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
                    if (entry.first != uiState.viewedSongIndex) {
                        syncClient.selectSong(entry.first)
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isEditingInk,
                    key = { visibleSongEntries[it].first },
                    modifier = Modifier.fillMaxSize(),
                ) { pageIndex ->
                    val (songIdx, pageSong) = visibleSongEntries[pageIndex]
                    val isViewedPage = songIdx == uiState.viewedSongIndex
                    val isLiveFollowedPage = uiState.isFollowingLive && songIdx == uiState.liveSongIndex
                    val isPlaybackActive = isLiveFollowedPage || (uiState.isPracticeModeActive && isViewedPage)
                    val pageChart = syncClient.chartFor(pageSong, uiState)
                    val pageDrawingKey = syncClient.drawingKeyFor(pageSong, uiState)
                    val pageLiveKey = remember(pageSong.effectiveKey, pageChart?.baseKey, uiState.liveKey, isViewedPage) {
                        val raw = if (isViewedPage && uiState.liveKey.isNotEmpty()) {
                            uiState.liveKey
                        } else {
                            pageSong.effectiveKey.ifEmpty { pageChart?.baseKey ?: "C" }
                        }
                        MusicalKey.parse(raw) ?: MusicalKey.parse("C")!!
                    }
                    val pageBaseKey = remember(pageChart?.baseKey, pageSong.originalKey, pageLiveKey) {
                        MusicalKey.parse(pageChart?.baseKey ?: pageSong.originalKey) ?: pageLiveKey
                    }

                    if (pageChart != null) {
                        val resolvedSections = remember(pageSong.sections, pageChart) {
                            SectionMapper.resolve(pageSong.sections, pageChart)
                        }
                        val groupedSections = remember(resolvedSections) {
                            SectionMapper.groupConsecutive(resolvedSections)
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            val preScrollSectionId by syncClient.preScrollSectionId.collectAsState()
                            val transportClock by syncClient.transportClock.collectAsState()
                            SectionPillsStrip(
                                syncClient = syncClient,
                                resolvedSections = resolvedSections,
                                activeSectionId = if (isPlaybackActive) uiState.activeSectionId else null,
                                enqueuedSectionId = if (isPlaybackActive) uiState.enqueuedSectionId else null,
                                nextSectionId = if (isPlaybackActive) uiState.nextSectionId else null,
                                isPlaying = isPlaybackActive && transportClock.isPlaying,
                                theme = theme,
                                onSelectSection = { secId ->
                                    if (uiState.isPracticeModeActive && isViewedPage) {
                                        if (!syncClient.practiceEngine.isPlaying.value) {
                                            manualScrollSectionId = secId
                                        }
                                        resolvedSections.firstOrNull { it.arrangementSection.id == secId }?.let {
                                            syncClient.practiceEngine.selectOrQueueSection(it.arrangementSection)
                                        }
                                    } else {
                                        manualScrollSectionId = secId
                                    }
                                },
                            )

                            if (isPlaybackActive) {
                                uiState.enqueuedSectionName?.let { enqueuedName ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(JellyTheme.pbQueuedCyan)
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "NEXT: ${enqueuedName.uppercase()}",
                                            color = Color.Black,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 15.sp,
                                        )
                                    }
                                }

                                uiState.activeDirectionalCue?.let { cue ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF29B6F6).copy(alpha = 0.85f))
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Default.Campaign, contentDescription = null, tint = Color.White)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = cue.uppercase(),
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 16.sp,
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                val pdfFile = syncClient.pdfFileFor(pageSong, uiState)
                                val xmlBytes = syncClient.musicXmlFor(pageSong, uiState)
                                if (pageChart.sourceFormat == ChartSourceFormat.PDF && pdfFile != null) {
                                    PdfChartView(
                                        syncClient = syncClient,
                                        songId = pageSong.songId,
                                        drawingKey = pageDrawingKey,
                                        pdfFile = pdfFile,
                                        chart = pageChart,
                                        resolvedSections = resolvedSections,
                                        activeSectionId = if (isLiveFollowedPage) uiState.activeSectionId else null,
                                        preScrollSectionId = if (isLiveFollowedPage) preScrollSectionId else null,
                                        manualScrollSectionId = if (isViewedPage) manualScrollSectionId else null,
                                        showAnnotations = uiState.settings.showAnnotations,
                                        isEditingInk = isEditingInk && isViewedPage,
                                        isEraserMode = isInkEraserMode,
                                        penColorArgb = selectedInkColorArgb,
                                        undoNonce = if (isViewedPage) inkUndoNonce else 0,
                                        clearNonce = if (isViewedPage) inkClearNonce else 0,
                                        invertColors = uiState.settings.isPdfInverted(pageSong.songId),
                                        scrollDirection = uiState.settings.pdfScrollDirection,
                                        theme = theme,
                                        onClearManualScroll = { manualScrollSectionId = null },
                                    )
                                } else if (pageChart.sourceFormat == ChartSourceFormat.MUSIC_XML && xmlBytes != null) {
                                    val pageCapo = uiState.settings.effectiveCapo(pageSong.songId)
                                    val rawDelta = pageBaseKey.root.semitonesTo(pageLiveKey.root) - pageCapo
                                    val normalizedDelta = ((rawDelta % 12) + 12) % 12
                                    val signedDelta = if (normalizedDelta > 6) normalizedDelta - 12 else normalizedDelta
                                    val zoom = (uiState.settings.fontSizeSp / 18f).coerceIn(0.65f, 1.6f).toDouble()
                                    MusicXmlChartView(
                                        syncClient = syncClient,
                                        chartKey = pageDrawingKey,
                                        legacyFallbackSongId = pageSong.songId,
                                        musicXmlBytes = xmlBytes,
                                        chart = pageChart,
                                        resolvedSections = resolvedSections,
                                        transposeSemitones = signedDelta,
                                        darkTheme = theme.isDark,
                                        zoomScale = zoom,
                                        activeSectionId = if (isLiveFollowedPage) uiState.activeSectionId else null,
                                        manualScrollSectionId = if (isViewedPage) manualScrollSectionId else null,
                                        showAnnotations = uiState.settings.showAnnotations,
                                        isEditingInk = isEditingInk && isViewedPage,
                                        isEraserMode = isInkEraserMode,
                                        penColorArgb = selectedInkColorArgb,
                                        undoNonce = if (isViewedPage) inkUndoNonce else 0,
                                        clearNonce = if (isViewedPage) inkClearNonce else 0,
                                        onClearManualScroll = { manualScrollSectionId = null },
                                    )
                                } else {
                                    key(pageDrawingKey) {
                                        StructuredChartScrollView(
                                            syncClient = syncClient,
                                            uiState = uiState,
                                            songId = pageSong.songId,
                                            drawingKey = pageDrawingKey,
                                            groupedSections = groupedSections,
                                            chartBaseKey = pageBaseKey,
                                            effectiveLiveKey = pageLiveKey,
                                            capo = uiState.settings.effectiveCapo(pageSong.songId),
                                            isLiveActive = isPlaybackActive,
                                            isViewedPage = isViewedPage,
                                            manualScrollSectionId = if (isViewedPage) manualScrollSectionId else null,
                                            showAnnotations = uiState.settings.showAnnotations,
                                            isEditingInk = isEditingInk && isViewedPage,
                                            isEraserMode = isInkEraserMode,
                                            penColorArgb = selectedInkColorArgb,
                                            undoNonce = if (isViewedPage) inkUndoNonce else 0,
                                            clearNonce = if (isViewedPage) inkClearNonce else 0,
                                            onClearManualScroll = { manualScrollSectionId = null },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        EmptyStageView(
                            songTitle = pageSong.title,
                            onOpenConnect = onOpenConnect,
                            onLoadDemo = { syncClient.loadDemoChart() },
                        )
                    }
                }
            } else {
                EmptyStageView(
                    songTitle = song?.title,
                    onOpenConnect = onOpenConnect,
                    onLoadDemo = { syncClient.loadDemoChart() },
                )
            }

            if (isEditingInk && song != null) {
                InkToolbar(
                    theme = theme,
                    isEraserMode = isInkEraserMode,
                    selectedColorArgb = selectedInkColorArgb,
                    onSelectPen = { isInkEraserMode = false },
                    onSelectEraser = { isInkEraserMode = true },
                    onSelectColor = { color ->
                        selectedInkColorArgb = color
                        isInkEraserMode = false
                    },
                    onUndo = { inkUndoNonce += 1 },
                    onClear = { inkClearNonce += 1 },
                    onDone = {
                        isEditingInk = false
                        isInkEraserMode = false
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                )
            }
        }
    }

    if (isFullSettingsOpen) {
        FullSettingsDialog(
            syncClient = syncClient,
            uiState = uiState,
            currentSongId = song?.songId,
            onRequestClearCache = { isClearCacheConfirmOpen = true },
            onClose = { isFullSettingsOpen = false },
        )
    }

    if (isClearCacheConfirmOpen) {
        AlertDialog(
            onDismissRequest = { isClearCacheConfirmOpen = false },
            title = { Text("Clear Cached Live Charts?") },
            text = {
                Text("This removes the last synced live setlist from this device. Your Library, Custom Sets, and Ink notes are kept.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        syncClient.clearLiveCache()
                        isClearCacheConfirmOpen = false
                    }
                ) {
                    Text("Clear Cached Charts", color = JellyTheme.pbRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { isClearCacheConfirmOpen = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StageHeaderBar(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    effectiveLiveKey: MusicalKey,
    isEditingInk: Boolean,
    isQuickSettingsOpen: Boolean,
    onQuickSettingsOpenChange: (Boolean) -> Unit,
    onOpenFullSettings: () -> Unit,
    onToggleSidebar: () -> Unit,
    onToggleInk: () -> Unit,
) {
    val theme = uiState.settings.stageTheme
    val dark = theme.isDark
    val song = uiState.currentViewedSong
    val activeVariant = song?.let { syncClient.activeVariant(it, uiState) }
    val currentChart = song?.let { syncClient.chartFor(it, uiState) }
    var isVariantMenuOpen by remember { mutableStateOf(false) }

    val activeCapo = uiState.settings.effectiveCapo(song?.songId)
    val keyValue = if (uiState.settings.effectiveNotationMode(song?.songId) != ChordNotationMode.NASHVILLE_NUMBERS && activeCapo > 0) {
        val shapeKey = effectiveLiveKey.transposed(bySemitones = -activeCapo)
        "${effectiveLiveKey.displayName} (Capo $activeCapo -> ${shapeKey.displayName})"
    } else {
        effectiveLiveKey.displayName
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(JellyTheme.headerBackground(theme)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1: Fixed 42.dp height (Menu + Title + Actions)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onToggleSidebar, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Setlist")
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = song?.title ?: "Jelly Charts",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (song != null && song.chartVariants.size > 1) {
                    Box {
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .widthIn(max = 200.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(JellyTheme.controlFill(theme))
                                .border(1.dp, JellyTheme.controlBorder(theme), RoundedCornerShape(6.dp))
                                .clickable { isVariantMenuOpen = true }
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = variantFormatIcon(activeVariant?.sourceFormat ?: ChartSourceFormat.STRUCTURED),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = activeVariant?.name ?: "Chart",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Switch Chart",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = isVariantMenuOpen,
                            onDismissRequest = { isVariantMenuOpen = false },
                        ) {
                            for (variant in song.chartVariants) {
                                val label = if (variant.instrumentRole != ChartInstrumentRole.OTHER &&
                                    !variant.name.equals(variant.instrumentRole.displayName, ignoreCase = true)
                                ) {
                                    "${variant.name} (${variant.instrumentRole.displayName})"
                                } else {
                                    variant.name
                                }
                                val isSelected = activeVariant?.id == variant.id
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.Check else variantFormatIcon(variant.sourceFormat),
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        isVariantMenuOpen = false
                                        syncClient.selectVariant(variant, song.songId)
                                    },
                                )
                            }
                            val pref = uiState.settings.preferredPartName
                            val canPreferCurrent = activeVariant != null &&
                                !activeVariant.isDefault &&
                                !activeVariant.name.equals(pref, ignoreCase = true)
                            if (canPreferCurrent || pref != null) {
                                HorizontalDivider()
                                if (canPreferCurrent && activeVariant != null) {
                                    DropdownMenuItem(
                                        text = { Text("Always Prefer \"${activeVariant.name}\"") },
                                        leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = JellyTheme.pbAmber) },
                                        onClick = {
                                            isVariantMenuOpen = false
                                            syncClient.setPreferredPart(activeVariant.name)
                                        },
                                    )
                                }
                                if (pref != null) {
                                    DropdownMenuItem(
                                        text = { Text("Clear Preferred Part ($pref)", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Default.StarOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            isVariantMenuOpen = false
                                            syncClient.setPreferredPart(null)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (song != null && currentChart?.sourceFormat == ChartSourceFormat.STRUCTURED) {
                    val activeNotation = uiState.settings.effectiveNotationMode(song.songId)
                    val isNashville = activeNotation == ChordNotationMode.NASHVILLE_NUMBERS
                    Box(
                        modifier = Modifier
                            .size(width = 80.dp, height = 36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isNashville) JellyTheme.pbBlue.copy(alpha = 0.18f) else JellyTheme.controlFill(theme))
                            .border(
                                1.dp,
                                if (isNashville) JellyTheme.pbBlue.copy(alpha = 0.6f) else JellyTheme.controlBorder(theme),
                                RoundedCornerShape(6.dp),
                            )
                            .clickable {
                                val nextMode = if (isNashville) ChordNotationMode.CHORDS else ChordNotationMode.NASHVILLE_NUMBERS
                                syncClient.updateSettings { it.withSongNotationMode(song.songId, nextMode) }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isNashville) "123" else "CHORDS",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isNashville) JellyTheme.pbBlue else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (song != null) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isEditingInk) JellyTheme.pbAmber.copy(alpha = 0.20f) else JellyTheme.controlFill(theme))
                            .border(
                                1.dp,
                                if (isEditingInk) JellyTheme.pbAmber.copy(alpha = 0.6f) else JellyTheme.controlBorder(theme),
                                RoundedCornerShape(6.dp),
                            )
                            .clickable(onClick = onToggleInk),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Draw,
                            contentDescription = "Ink Notes",
                            tint = if (isEditingInk) JellyTheme.pbAmberText else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(JellyTheme.controlFill(theme))
                            .border(1.dp, JellyTheme.controlBorder(theme), RoundedCornerShape(6.dp))
                            .clickable { onQuickSettingsOpenChange(true) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Quick Settings",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    QuickSettingsMenu(
                        expanded = isQuickSettingsOpen,
                        syncClient = syncClient,
                        uiState = uiState,
                        currentSongId = song?.songId,
                        isPdfChart = currentChart?.sourceFormat == ChartSourceFormat.PDF,
                        onDismiss = { onQuickSettingsOpenChange(false) },
                        onOpenFullSettings = onOpenFullSettings,
                    )
                }
            }

            // Row 2: Fixed 34.dp height (Metadata + Beat/Bar pills)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(start = 44.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val defaultKey = remember(song?.effectiveKey) {
                    val raw = song?.effectiveKey?.trim().orEmpty()
                    if (raw.isEmpty()) "" else (MusicalKey.parse(raw)?.displayName ?: raw)
                }
                val liveKeyNormalized = remember(uiState.liveKey) {
                    val raw = uiState.liveKey.trim()
                    if (raw.isEmpty()) "" else (MusicalKey.parse(raw)?.displayName ?: raw)
                }
                val isKeyChanged = defaultKey.isNotEmpty() && liveKeyNormalized.isNotEmpty() && liveKeyNormalized != defaultKey
                val keyLabelColor by animateColorAsState(
                    targetValue = if (isKeyChanged) {
                        if (dark) JellyTheme.pbAmberText else JellyTheme.pbGoldChordLight
                    } else {
                        JellyTheme.mutedText(theme)
                    },
                    animationSpec = tween(150),
                    label = "keyLabel",
                )
                val keyValueColor by animateColorAsState(
                    targetValue = if (isKeyChanged) {
                        if (dark) JellyTheme.pbAmberText else JellyTheme.pbGoldChordLight
                    } else {
                        JellyTheme.pbBlue
                    },
                    animationSpec = tween(150),
                    label = "keyValue",
                )
                val keyBgColor by animateColorAsState(
                    targetValue = if (isKeyChanged) JellyTheme.pbAmber.copy(alpha = 0.22f) else JellyTheme.readoutFill(theme),
                    animationSpec = tween(150),
                    label = "keyBg",
                )
                val keyBorderColor by animateColorAsState(
                    targetValue = if (isKeyChanged) JellyTheme.pbAmber.copy(alpha = 0.65f) else JellyTheme.controlBorder(theme),
                    animationSpec = tween(150),
                    label = "keyBorder",
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(keyBgColor)
                        .border(if (isKeyChanged) 1.5.dp else 1.dp, keyBorderColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "KEY",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = keyLabelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = keyValue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = keyValueColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                if (uiState.liveBPM > 0.0) {
                    val defaultTS = song?.let { "${maxOf(1, it.timeSignatureNumerator)}/${maxOf(1, it.timeSignatureDenominator)}" } ?: ""
                    val isTimeSigChanged = defaultTS.isNotEmpty() && uiState.liveTimeSignature.isNotEmpty() && uiState.liveTimeSignature != defaultTS
                    val tsTextColor by animateColorAsState(
                        targetValue = if (isTimeSigChanged) {
                            if (dark) JellyTheme.pbAmberText else JellyTheme.pbGoldChordLight
                        } else {
                            if (dark) Color(0xFFC7C7CC) else JellyTheme.mutedText(theme)
                        },
                        animationSpec = tween(150),
                        label = "tsText",
                    )
                    val tsBgColor by animateColorAsState(
                        targetValue = if (isTimeSigChanged) JellyTheme.pbAmber.copy(alpha = 0.22f) else JellyTheme.readoutFill(theme),
                        animationSpec = tween(150),
                        label = "tsBg",
                    )
                    val tsBorderColor by animateColorAsState(
                        targetValue = if (isTimeSigChanged) JellyTheme.pbAmber.copy(alpha = 0.65f) else JellyTheme.controlBorder(theme),
                        animationSpec = tween(150),
                        label = "tsBorder",
                    )
                    Text(
                        text = "${JellySyncClient.formatBPM(uiState.liveBPM)} BPM • ${uiState.liveTimeSignature}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = tsTextColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(tsBgColor)
                            .border(if (isTimeSigChanged) 1.5.dp else 1.dp, tsBorderColor, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (!syncClient.isShowingLookaheadForSkippedSong(uiState)) {
                    TransportBeatBadge(
                        syncClient = syncClient,
                        showBarBeatPill = uiState.settings.showBarBeatPill,
                        showSectionBarPill = uiState.settings.showSectionBarPill,
                    )
                }
                if (uiState.isLoopActive) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(JellyTheme.pbAmber.copy(alpha = 0.18f))
                            .border(1.dp, JellyTheme.pbAmber.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Repeat, contentDescription = null, tint = JellyTheme.pbAmberText, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (uiState.loopMode == "infinite") "∞ LOOP" else "1X LOOP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = JellyTheme.pbAmberText,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (song != null && currentChart?.sourceFormat == ChartSourceFormat.PDF) {
                    val isInverted = uiState.settings.isPdfInverted(song.songId)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isInverted) JellyTheme.pbBlue.copy(alpha = 0.18f) else JellyTheme.controlFill(theme))
                            .border(
                                1.dp,
                                if (isInverted) JellyTheme.pbBlue.copy(alpha = 0.6f) else JellyTheme.controlBorder(theme),
                                RoundedCornerShape(6.dp),
                            )
                            .clickable {
                                syncClient.updateSettings { it.withPdfInverted(song.songId, !isInverted) }
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contrast,
                            contentDescription = null,
                            tint = if (isInverted) JellyTheme.pbBlue else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "INVERT",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isInverted) JellyTheme.pbBlue else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = JellyTheme.divider(theme))
    }
}

private fun variantFormatIcon(format: ChartSourceFormat) = when (format) {
    ChartSourceFormat.STRUCTURED -> Icons.Default.Description
    ChartSourceFormat.PDF -> Icons.Default.PictureAsPdf
    ChartSourceFormat.MUSIC_XML -> Icons.Default.MusicNote
}

@Composable
private fun TransportBeatBadge(
    syncClient: JellySyncClient,
    showBarBeatPill: Boolean,
    showSectionBarPill: Boolean,
) {
    val clock by syncClient.transportClock.collectAsState()
    if (clock.isPlaying && (showBarBeatPill || (showSectionBarPill && clock.sectionTotalBars > 0))) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBarBeatPill) {
                Text(
                    text = String.format("%03d.%d", clock.bar, clock.beat),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = JellyTheme.pbBlue,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(JellyTheme.pbBlue.copy(alpha = 0.15f))
                        .border(1.dp, JellyTheme.pbBlue.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            if (showSectionBarPill && clock.sectionBar > 0 && clock.sectionTotalBars > 0) {
                val isLastBar = clock.sectionBar >= clock.sectionTotalBars
                val badgeColor = if (isLastBar) JellyTheme.pbAmber else JellyTheme.pbBlue
                val textColor = if (isLastBar) JellyTheme.pbAmberText else JellyTheme.pbBlue
                Text(
                    text = "BAR ${clock.sectionBar}/${clock.sectionTotalBars}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = if (isLastBar) 0.22f else 0.15f))
                        .border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun rememberQueuedBeatFlash(
    syncClient: JellySyncClient,
    isActive: Boolean,
    isPlaying: Boolean,
): Boolean {
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(isActive, isPlaying) {
        if (!isActive || !isPlaying) {
            flash = false
            return@LaunchedEffect
        }
        while (isActive) {
            withFrameNanos {
                val next = syncClient.progressClock.isBeatFlashing(System.nanoTime(), isPlaying)
                if (flash != next) flash = next
            }
        }
    }
    return flash
}

@Composable
private fun SectionPillsStrip(
    syncClient: JellySyncClient,
    resolvedSections: List<ResolvedChartSection>,
    activeSectionId: String?,
    enqueuedSectionId: String?,
    nextSectionId: String?,
    isPlaying: Boolean,
    theme: StageTheme,
    onSelectSection: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activeSectionId, resolvedSections) {
        val id = activeSectionId ?: return@LaunchedEffect
        val idx = resolvedSections.indexOfFirst { it.arrangementSection.id == id }
        if (idx >= 0) {
            val offsetPx = -(listState.layoutInfo.viewportSize.width / 3)
            listState.animateScrollToItem(index = idx, scrollOffset = offsetPx)
        }
    }

    Column {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .background(JellyTheme.roadmapBackground(theme))
                .padding(vertical = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            lazyRowItemsIndexed(
                items = resolvedSections,
                key = { idx, item -> "${item.arrangementSection.id}_$idx" },
            ) { _, item ->
                val secId = item.arrangementSection.id
                val isActive = activeSectionId == secId
                val isEnqueued = enqueuedSectionId == secId
                val isNext = nextSectionId == secId
                val pillColor = parseHexColor(item.arrangementSection.colorHex) ?: Color.Gray
                if (isEnqueued) {
                    val beatFlash = rememberQueuedBeatFlash(syncClient, isActive = true, isPlaying = isPlaying)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (beatFlash) Color.White else JellyTheme.pbQueuedPillRest)
                            .border(
                                width = 2.dp,
                                color = if (beatFlash) Color.White else JellyTheme.pbQueuedCyan,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .clickable { onSelectSection(secId) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = item.arrangementSection.abbreviation,
                            color = if (beatFlash) Color.Black else Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    val borderColor = when {
                        isActive -> Color.White
                        isNext -> JellyTheme.pbBlue
                        else -> Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(pillColor.copy(alpha = if (isActive) 1f else 0.42f))
                            .border(
                                width = if (isActive) 2.dp else 1.5.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .clickable { onSelectSection(secId) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = item.arrangementSection.abbreviation,
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = JellyTheme.divider(theme))
    }
}

@Composable
private fun StructuredChartScrollView(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    songId: String,
    drawingKey: String,
    groupedSections: List<GroupedChartSection>,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
    capo: Int,
    isLiveActive: Boolean,
    isViewedPage: Boolean,
    manualScrollSectionId: String?,
    showAnnotations: Boolean,
    isEditingInk: Boolean,
    isEraserMode: Boolean = false,
    penColorArgb: Long = 0xFFFFB300L,
    undoNonce: Int = 0,
    clearNonce: Int = 0,
    onClearManualScroll: () -> Unit,
) {
    val twoColumn = uiState.settings.twoColumnLayout
    val scrollState = rememberScrollState()
    val cardPositions = remember(songId) { mutableMapOf<String, Int>() }
    val preScrollSectionId by syncClient.preScrollSectionId.collectAsState()
    val transportClock by syncClient.transportClock.collectAsState()
    var lastScrolledGroupId by remember(songId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun scrollToArrangementSection(sectionId: String, force: Boolean = false) {
        val targetGroupId = groupedSections.firstOrNull { it.contains(sectionId) }?.id ?: sectionId
        if (!force && targetGroupId == lastScrolledGroupId) return
        val targetY = cardPositions[targetGroupId] ?: return
        lastScrolledGroupId = targetGroupId
        val durationMs = (syncClient.sectionTransitionDuration * 1000.0).roundToInt().coerceIn(280, 550)
        scope.launch {
            scrollState.animateScrollTo(
                value = (targetY - 18).coerceAtLeast(0),
                animationSpec = tween(durationMillis = durationMs, easing = EaseInOut),
            )
        }
    }

    LaunchedEffect(songId, twoColumn) {
        lastScrolledGroupId = null
        scrollState.scrollTo(0)
    }

    LaunchedEffect(preScrollSectionId, uiState.isFollowingLive, uiState.isPracticeModeActive, isLiveActive) {
        if (isLiveActive && (uiState.isFollowingLive || uiState.isPracticeModeActive)) {
            preScrollSectionId?.let { scrollToArrangementSection(it, force = false) }
        }
    }

    LaunchedEffect(uiState.activeSectionId, uiState.isFollowingLive, uiState.isPracticeModeActive, songId, isLiveActive) {
        if (isLiveActive && (uiState.isFollowingLive || uiState.isPracticeModeActive)) {
            uiState.activeSectionId?.let { scrollToArrangementSection(it, force = false) }
        }
    }

    LaunchedEffect(uiState.isPracticeMixerOpen, isViewedPage) {
        if (isViewedPage && uiState.isPracticeModeActive && uiState.isPracticeMixerOpen) {
            uiState.activeSectionId?.let { scrollToArrangementSection(it, force = true) }
        }
    }

    LaunchedEffect(manualScrollSectionId, isViewedPage) {
        if (!isViewedPage) return@LaunchedEffect
        manualScrollSectionId?.let {
            scrollToArrangementSection(it, force = true)
            onClearManualScroll()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState, enabled = !isEditingInk),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (twoColumn) {
                val (leftColumn, rightColumn) = splitIntoTwoColumns(
                    groups = groupedSections,
                    overrides = uiState.settings.columnOverridesBySongId[songId].orEmpty(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        for (group in leftColumn) {
                            val isActive = isLiveActive && group.contains(uiState.activeSectionId)
                            val isHighlighted = isLiveActive && group.contains(preScrollSectionId ?: uiState.activeSectionId)
                            SectionCard(
                                syncClient = syncClient,
                                group = group,
                                isActive = isActive,
                                isHighlighted = isHighlighted,
                                highlightDurationMs = (minOf(0.28, syncClient.sectionTransitionDuration) * 1000.0).roundToInt(),
                                isEnqueued = isLiveActive && group.contains(uiState.enqueuedSectionId),
                                isPlaying = isLiveActive && transportClock.isPlaying,
                                activeSectionId = uiState.activeSectionId,
                                activePartIndex = if (isLiveActive) group.activePartIndex(uiState.activeSectionId) else null,
                                settings = uiState.settings,
                                notationMode = uiState.settings.effectiveNotationMode(songId),
                                chartBaseKey = chartBaseKey,
                                effectiveLiveKey = effectiveLiveKey,
                                capo = capo,
                                allowColumnMove = true,
                                currentColumn = 0,
                                onMoveColumn = { targetCol ->
                                    moveCardToColumn(syncClient, uiState, songId, groupedSections, group.id, targetCol)
                                },
                                onPracticeTap = if (uiState.isPracticeModeActive) {
                                    { syncClient.practiceEngine.selectOrQueueSection(group.primaryArrangementSection) }
                                } else null,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    cardPositions[group.id] = coords.positionInParent().y.roundToInt()
                                },
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        for (group in rightColumn) {
                            val isActive = isLiveActive && group.contains(uiState.activeSectionId)
                            val isHighlighted = isLiveActive && group.contains(preScrollSectionId ?: uiState.activeSectionId)
                            SectionCard(
                                syncClient = syncClient,
                                group = group,
                                isActive = isActive,
                                isHighlighted = isHighlighted,
                                highlightDurationMs = (minOf(0.28, syncClient.sectionTransitionDuration) * 1000.0).roundToInt(),
                                isEnqueued = isLiveActive && group.contains(uiState.enqueuedSectionId),
                                isPlaying = isLiveActive && transportClock.isPlaying,
                                activeSectionId = uiState.activeSectionId,
                                activePartIndex = if (isLiveActive) group.activePartIndex(uiState.activeSectionId) else null,
                                settings = uiState.settings,
                                notationMode = uiState.settings.effectiveNotationMode(songId),
                                chartBaseKey = chartBaseKey,
                                effectiveLiveKey = effectiveLiveKey,
                                capo = capo,
                                allowColumnMove = true,
                                currentColumn = 1,
                                onMoveColumn = { targetCol ->
                                    moveCardToColumn(syncClient, uiState, songId, groupedSections, group.id, targetCol)
                                },
                                onPracticeTap = if (uiState.isPracticeModeActive) {
                                    { syncClient.practiceEngine.selectOrQueueSection(group.primaryArrangementSection) }
                                } else null,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    cardPositions[group.id] = coords.positionInParent().y.roundToInt()
                                },
                            )
                        }
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val singleColCardWidthDp = (maxWidth.value - 40f).coerceAtLeast(0f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        for (group in groupedSections) {
                            val isActive = isLiveActive && group.contains(uiState.activeSectionId)
                            val isHighlighted = isLiveActive && group.contains(preScrollSectionId ?: uiState.activeSectionId)
                            SectionCard(
                                syncClient = syncClient,
                                group = group,
                                isActive = isActive,
                                isHighlighted = isHighlighted,
                                highlightDurationMs = (minOf(0.28, syncClient.sectionTransitionDuration) * 1000.0).roundToInt(),
                                isEnqueued = isLiveActive && group.contains(uiState.enqueuedSectionId),
                                isPlaying = isLiveActive && transportClock.isPlaying,
                                activeSectionId = uiState.activeSectionId,
                                activePartIndex = if (isLiveActive) group.activePartIndex(uiState.activeSectionId) else null,
                                settings = uiState.settings,
                                notationMode = uiState.settings.effectiveNotationMode(songId),
                                chartBaseKey = chartBaseKey,
                                effectiveLiveKey = effectiveLiveKey,
                                capo = capo,
                                allowColumnMove = false,
                                currentColumn = 0,
                                onMoveColumn = {},
                                onPracticeTap = if (uiState.isPracticeModeActive) {
                                    { syncClient.practiceEngine.selectOrQueueSection(group.primaryArrangementSection) }
                                } else null,
                                singleColumnCardWidthDp = if (uiState.settings.splitLongSectionsInSingleColumn) singleColCardWidthDp else null,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    cardPositions[group.id] = coords.positionInParent().y.roundToInt()
                                },
                            )
                        }
                    }
                }
            }

            if (showAnnotations) {
                InkAnnotationCanvas(
                    syncClient = syncClient,
                    drawingKey = drawingKey,
                    legacyFallbackSongId = songId,
                    isEditing = isEditingInk,
                    isEraserMode = isEraserMode,
                    penColorArgb = penColorArgb,
                    undoNonce = undoNonce,
                    clearNonce = clearNonce,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }
}

private fun splitIntoTwoColumns(
    groups: List<GroupedChartSection>,
    overrides: Map<String, Int>,
): Pair<List<GroupedChartSection>, List<GroupedChartSection>> {
    if (groups.size <= 1) return groups to emptyList()
    val weights = groups.map { ((it.chartSection?.lines?.size ?: 1) + 2).coerceAtLeast(2) }
    val total = weights.sum()
    var bestIdx = 1
    var bestDiff = Int.MAX_VALUE
    var running = 0
    for (idx in 1 until groups.size) {
        running += weights[idx - 1]
        val diff = abs((total - running) - running)
        if (diff < bestDiff) {
            bestDiff = diff
            bestIdx = idx
        }
    }
    if (overrides.isEmpty()) {
        return groups.subList(0, bestIdx) to groups.subList(bestIdx, groups.size)
    }
    val left = mutableListOf<GroupedChartSection>()
    val right = mutableListOf<GroupedChartSection>()
    groups.forEachIndexed { idx, g ->
        val defaultCol = if (idx < bestIdx) 0 else 1
        val col = overrides[g.id] ?: defaultCol
        if (col == 0) left.add(g) else right.add(g)
    }
    return left to right
}

private fun moveCardToColumn(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    songId: String,
    allGroups: List<GroupedChartSection>,
    groupId: String,
    targetColumn: Int,
) {
    syncClient.updateSettings { s ->
        val existingMap = s.columnOverridesBySongId[songId]?.toMutableMap() ?: run {
            val (l, r) = splitIntoTwoColumns(allGroups, emptyMap())
            mutableMapOf<String, Int>().apply {
                l.forEach { put(it.id, 0) }
                r.forEach { put(it.id, 1) }
            }
        }
        existingMap[groupId] = targetColumn
        s.copy(columnOverridesBySongId = s.columnOverridesBySongId + (songId to existingMap))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionCard(
    syncClient: JellySyncClient,
    group: GroupedChartSection,
    isActive: Boolean,
    isHighlighted: Boolean,
    highlightDurationMs: Int,
    isEnqueued: Boolean,
    isPlaying: Boolean,
    activeSectionId: String?,
    activePartIndex: Int?,
    settings: com.peanutbutter.jelly.sync.MusicianViewSettings,
    notationMode: ChordNotationMode,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
    capo: Int,
    allowColumnMove: Boolean,
    currentColumn: Int,
    onMoveColumn: (Int) -> Unit,
    onPracticeTap: (() -> Unit)? = null,
    singleColumnCardWidthDp: Float? = null,
    modifier: Modifier = Modifier,
) {
    val theme = settings.stageTheme
    val accent = parseHexColor(group.primaryArrangementSection.colorHex) ?: JellyTheme.pbBlue
    val beatFlash = rememberQueuedBeatFlash(syncClient, isActive = isEnqueued, isPlaying = isPlaying)
    val animSpec = tween<Color>(durationMillis = highlightDurationMs.coerceAtLeast(150), easing = EaseOut)
    val targetBgColor = JellyTheme.cardBackground(theme, isHighlighted)
    val bgColor by animateColorAsState(targetValue = targetBgColor, animationSpec = animSpec, label = "cardBg")
    val targetHeaderBgColor = JellyTheme.cardHeaderBackground(theme, accent, isHighlighted)
    val headerBgColor by animateColorAsState(targetValue = targetHeaderBgColor, animationSpec = animSpec, label = "headerBg")
    val targetBorderColor = if (isHighlighted) accent else JellyTheme.divider(theme)
    val animatedBorderColor by animateColorAsState(targetValue = targetBorderColor, animationSpec = animSpec, label = "cardBorder")
    val borderColor = when {
        isEnqueued -> if (beatFlash && theme != StageTheme.LIGHT) Color.White else JellyTheme.pbQueuedCyan
        else -> animatedBorderColor
    }
    val targetDividerColor = if (isHighlighted) accent.copy(alpha = 0.35f) else JellyTheme.divider(theme)
    val dividerColor by animateColorAsState(targetValue = targetDividerColor, animationSpec = animSpec, label = "headerDiv")
    val queuedTintColor = if (isEnqueued) {
        if (beatFlash) JellyTheme.pbQueuedFillFlash.copy(alpha = if (theme == StageTheme.LIGHT) 0.24f else 0.30f)
        else JellyTheme.pbQueuedFillRest.copy(alpha = if (theme == StageTheme.LIGHT) 0.12f else 0.16f)
    } else Color.Transparent
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(bgColor)
                .then(if (isEnqueued) Modifier.background(queuedTintColor) else Modifier)
                .border(
                    width = if (isEnqueued || isHighlighted) 2.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(8.dp),
                )
                .then(
                    if (allowColumnMove) {
                        Modifier.combinedClickable(
                            onClick = { onPracticeTap?.invoke() },
                            onLongClick = { menuExpanded = true },
                        )
                    } else if (onPracticeTap != null) {
                        Modifier.clickable { onPracticeTap() }
                    } else {
                        Modifier
                    }
                ),
        ) {
            // Card Header Bar (outside progress fill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBgColor)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = group.primaryArrangementSection.name.uppercase(),
                    fontSize = (settings.fontSizeSp * 0.68f).coerceAtLeast(12f).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.6.sp,
                    color = accent,
                )
                group.sliceLabel?.let { sliceLabel ->
                    Text(
                        text = sliceLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = JellyTheme.pbAmberText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(JellyTheme.pbAmber.copy(alpha = 0.18f))
                            .border(1.dp, JellyTheme.pbAmber.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (group.spanCount > 1) {
                    val partIdx = if (isActive) activePartIndex else null
                    if (partIdx != null) {
                        Text(
                            text = "${partIdx + 1} / ${group.spanCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(accent)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    } else {
                        Text(
                            text = "×${group.spanCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = JellyTheme.mutedText(theme),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(JellyTheme.controlFill(theme))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (isEnqueued) {
                    Text(
                        text = "NEXT",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.Black,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (beatFlash) Color.White else JellyTheme.pbQueuedCyan)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            HorizontalDivider(color = dividerColor)

            // Body Container (progress fill lives ONLY here)
            Box(modifier = Modifier.fillMaxWidth()) {
                if (isActive && settings.showSectionProgressFill) {
                    SectionProgressFillBackground(
                        syncClient = syncClient,
                        activeSectionId = activeSectionId,
                        fillColor = JellyTheme.sectionProgressFillColor(
                            theme = theme,
                            accent = accent,
                            style = settings.sectionProgressColorStyle,
                            intensityPercent = settings.sectionProgressFillIntensity,
                        ),
                        modifier = Modifier.matchParentSize(),
                    )
                }

                val chartSection = group.chartSection
                val splitCols = if (chartSection != null) {
                    splitLinesForWideCard(
                        lines = chartSection.lines,
                        cardWidthDp = singleColumnCardWidthDp,
                        fontSizeSp = settings.fontSizeSp,
                    )
                } else null

                if (splitCols != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            for (line in splitCols.first) {
                                ChartLineView(
                                    line = line,
                                    settings = settings,
                                    notationMode = notationMode,
                                    chartBaseKey = chartBaseKey,
                                    effectiveLiveKey = effectiveLiveKey,
                                    capo = capo,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            for (line in splitCols.second) {
                                ChartLineView(
                                    line = line,
                                    settings = settings,
                                    notationMode = notationMode,
                                    chartBaseKey = chartBaseKey,
                                    effectiveLiveKey = effectiveLiveKey,
                                    capo = capo,
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (chartSection != null) {
                            for (line in chartSection.lines) {
                                ChartLineView(
                                    line = line,
                                    settings = settings,
                                    notationMode = notationMode,
                                    chartBaseKey = chartBaseKey,
                                    effectiveLiveKey = effectiveLiveKey,
                                    capo = capo,
                                )
                            }
                        } else {
                            Text(
                                text = "—",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = JellyTheme.mutedText(theme),
                            )
                        }
                    }
                }
            }
        }

        if (allowColumnMove && menuExpanded) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(if (currentColumn == 0) "Move to Right Column" else "Move to Left Column") },
                    onClick = {
                        menuExpanded = false
                        onMoveColumn(if (currentColumn == 0) 1 else 0)
                    },
                )
            }
        }
    }
}

private fun splitLinesForWideCard(
    lines: List<ChartLine>,
    cardWidthDp: Float?,
    fontSizeSp: Float,
): Pair<List<ChartLine>, List<ChartLine>>? {
    if (cardWidthDp == null || cardWidthDp < 540f) return null
    val nonEmptyCount = lines.count { it.kind != ChartLineKind.EMPTY }
    if (nonEmptyCount < 5) return null

    val halfColWidth = (cardWidthDp.toDouble() - 28.0 - 24.0) / 2.0
    for (line in lines) {
        val lyricLen = line.plainLyrics.length
        val chordLen = line.segments.mapNotNull { it.chord }.joinToString("  ").length
        val estimatedWidth = maxOf(lyricLen, chordLen).toDouble() * fontSizeSp.toDouble() * 0.58 + 16.0
        if (estimatedWidth > halfColWidth) return null
    }

    var splitIndex = (lines.size + 1) / 2
    while (splitIndex < lines.size && lines[splitIndex].kind == ChartLineKind.EMPTY) {
        splitIndex++
    }
    if (splitIndex <= 0 || splitIndex >= lines.size) return null
    return lines.subList(0, splitIndex) to lines.subList(splitIndex, lines.size)
}

@Composable
private fun SectionProgressFillBackground(
    syncClient: JellySyncClient,
    activeSectionId: String?,
    fillColor: Color,
    modifier: Modifier = Modifier,
) {
    val clock by syncClient.transportClock.collectAsState()
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(clock.isPlaying) {
        if (!clock.isPlaying) {
            progress = 0f
            return@LaunchedEffect
        }
        var lastSectionId: String? = null
        var lastToken = -1
        var highWater = 0f
        while (isActive) {
            withFrameNanos { _ ->
                val nowNanos = System.nanoTime()
                val pc = syncClient.progressClock
                val start = pc.activeSectionStartTime
                val duration = pc.activeSectionFillDuration ?: pc.activeSectionDuration
                val raw = if (start != null && duration != null && duration > 0.05) {
                    val est = pc.currentEstimatedSongTime(nowNanos)
                    ((est - start) / duration).toFloat().coerceIn(0f, 1f)
                } else {
                    val cur = syncClient.transportClock.value
                    if (cur.sectionTotalBars > 0) {
                        val num = pc.timeSignatureNumerator.coerceAtLeast(1).toDouble()
                        val den = pc.timeSignatureDenominator.coerceAtLeast(1).toDouble()
                        val effectiveBpm = if (pc.bpm > 20.0) pc.bpm else 120.0
                        val beatDur = (60.0 / effectiveBpm) * (4.0 / den)
                        val subBeat = if (beatDur > 0.0 && pc.lastBeatNanos > 0L) {
                            (((nowNanos - pc.lastBeatNanos).coerceAtLeast(0L) / 1_000_000_000.0) / beatDur).coerceIn(0.0, 0.99)
                        } else {
                            0.0
                        }
                        val barZero = (cur.sectionBar - 1).coerceAtLeast(0).toDouble()
                        val beatZero = (cur.beat - 1).coerceAtLeast(0).toDouble()
                        val totalBeats = cur.sectionTotalBars * num
                        val currentBeats = (barZero * num) + beatZero + subBeat
                        (currentBeats / totalBeats.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                }
                val token = pc.discontinuityToken
                if (activeSectionId != lastSectionId || token != lastToken) {
                    lastSectionId = activeSectionId
                    lastToken = token
                    highWater = raw
                } else if (raw > highWater) {
                    highWater = raw
                }
                progress = highWater
            }
        }
    }

    if (clock.isPlaying && progress > 0f) {
        Box(modifier = modifier) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = progress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(fillColor),
            )
        }
    }
}

@Composable
private fun ChartLineView(
    line: ChartLine,
    settings: com.peanutbutter.jelly.sync.MusicianViewSettings,
    notationMode: ChordNotationMode,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
    capo: Int,
) {
    val fontSize = settings.fontSizeSp
    val chordColor = if (settings.stageTheme.isDark) JellyTheme.pbGoldChordDark else JellyTheme.pbGoldChordLight
    val displayMode = settings.displayMode

    when (line.kind) {
        ChartLineKind.EMPTY -> Spacer(Modifier.height((fontSize * 0.4f).dp))
        ChartLineKind.COMMENT -> if (displayMode != ChartDisplayMode.CHORDS_ONLY) {
            Text(
                text = line.plainLyrics,
                fontSize = (fontSize * 0.85f).sp,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            )
        }
        ChartLineKind.LYRICS_ONLY -> if (displayMode != ChartDisplayMode.CHORDS_ONLY) {
            Text(
                text = line.plainLyrics,
                fontSize = fontSize.sp,
            )
        }
        ChartLineKind.CHORDS_ONLY, ChartLineKind.LYRIC_AND_CHORDS -> {
            if (displayMode == ChartDisplayMode.LYRICS_ONLY) {
                if (line.kind == ChartLineKind.LYRIC_AND_CHORDS) {
                    Text(text = line.plainLyrics, fontSize = fontSize.sp)
                }
            } else {
                WrappingChordLineView(
                    segments = line.segments,
                    showLyrics = displayMode == ChartDisplayMode.CHORDS_AND_LYRICS && line.kind == ChartLineKind.LYRIC_AND_CHORDS,
                    fontSize = fontSize,
                    chordColor = chordColor,
                    chartBaseKey = chartBaseKey,
                    effectiveLiveKey = effectiveLiveKey,
                    capo = capo,
                    notationMode = notationMode,
                    accidentalPreference = settings.accidentalPreference,
                )
            }
        }
    }
}

private fun buildStyledChordText(
    rawChord: String,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
    capo: Int,
    notationMode: ChordNotationMode,
    accidentalPreference: AccidentalPreference,
    fontSize: Float,
): AnnotatedString {
    val parts = ChordFormatter.formatTokenParts(
        rawChord = rawChord,
        fromKey = chartBaseKey,
        toKey = effectiveLiveKey,
        capo = capo,
        notation = notationMode,
        accidentalPreference = accidentalPreference,
    ) ?: return AnnotatedString(rawChord)

    if (parts.isNashville && parts.nashvilleSuperscriptQuality.isNotEmpty()) {
        return buildAnnotatedString {
            append(parts.root)
            append(parts.nashvilleBaselineQuality)
            withStyle(
                SpanStyle(
                    fontSize = (fontSize * 0.60f).sp,
                    baselineShift = BaselineShift(0.32f),
                )
            ) {
                append(parts.nashvilleSuperscriptQuality)
            }
            if (parts.bass != null) {
                append("/${parts.bass}")
            }
        }
    }
    return AnnotatedString(parts.plainText)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WrappingChordLineView(
    segments: List<ChordLyricSegment>,
    showLyrics: Boolean,
    fontSize: Float,
    chordColor: Color,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
    capo: Int,
    notationMode: ChordNotationMode,
    accidentalPreference: AccidentalPreference,
) {
    val chordGap = (fontSize * 0.35f).coerceAtLeast(6f).dp
    val styledChords = remember(segments, chartBaseKey, effectiveLiveKey, capo, notationMode, accidentalPreference, fontSize) {
        segments.map { seg ->
            seg.chord?.takeIf { it.isNotEmpty() }?.let { raw ->
                buildStyledChordText(
                    rawChord = raw,
                    chartBaseKey = chartBaseKey,
                    effectiveLiveKey = effectiveLiveKey,
                    capo = capo,
                    notationMode = notationMode,
                    accidentalPreference = accidentalPreference,
                    fontSize = fontSize,
                )
            }
        }
    }

    if (!showLyrics) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy((fontSize * 0.65f).coerceAtLeast(12f).dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (styled in styledChords) {
                if (styled != null) {
                    Text(
                        text = styled,
                        fontSize = (fontSize * 0.86f).sp,
                        lineHeight = (fontSize * 1.25f).sp,
                        fontWeight = FontWeight.Bold,
                        color = chordColor,
                        maxLines = 1,
                    )
                }
            }
        }
    } else {
        val wordUnits = remember(segments) {
            buildWordUnits(segments)
        }
        val styledByRaw = remember(segments, styledChords) {
            buildMap {
                segments.forEachIndexed { idx, seg ->
                    val raw = seg.chord?.takeIf { it.isNotEmpty() }
                    val styled = styledChords.getOrNull(idx)
                    if (raw != null && styled != null) {
                        put(raw, styled)
                    }
                }
            }
        }
        val chordSpacerHeight = with(LocalDensity.current) { (fontSize * 1.25f).sp.toDp() }
        FlowRow(
            horizontalArrangement = Arrangement.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            wordUnits.forEachIndexed { unitIdx, unit ->
                if (unit.size == 1) {
                    val seg = unit[0]
                    val isLast = unitIdx == wordUnits.lastIndex
                    ChordLyricPiece(
                        styledChord = seg.chord?.let { styledByRaw[it] },
                        lyric = seg.lyric,
                        fontSize = fontSize,
                        chordColor = chordColor,
                        chordSpacerHeight = chordSpacerHeight,
                        chordTrailingGap = if (isLast) 0.dp else chordGap,
                        modifier = Modifier.align(Alignment.Bottom),
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.align(Alignment.Bottom),
                    ) {
                        unit.forEachIndexed { pieceIdx, seg ->
                            val isLast = unitIdx == wordUnits.lastIndex && pieceIdx == unit.lastIndex
                            val styledChord = seg.chord?.let { styledByRaw[it] }
                            val hasChord = styledChord != null && styledChord.isNotEmpty()
                            val nextSeg = unit.getOrNull(pieceIdx + 1)
                            val continuesMidWord = hasChord &&
                                nextSeg != null &&
                                seg.lyric.isNotEmpty() &&
                                nextSeg.lyric.isNotEmpty() &&
                                seg.lyric.last() !in setOf(' ', '\t', '-', '—', '–') &&
                                nextSeg.lyric.first() !in setOf(' ', '\t', '-', '—', '–')
                            val midWordGap = (fontSize * 0.22f).coerceAtLeast(4f).dp
                            ChordLyricPiece(
                                styledChord = styledChord,
                                lyric = seg.lyric,
                                fontSize = fontSize,
                                chordColor = chordColor,
                                chordSpacerHeight = chordSpacerHeight,
                                chordTrailingGap = if (isLast) 0.dp else if (continuesMidWord) midWordGap else chordGap,
                                continuesMidWord = continuesMidWord,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChordLyricPiece(
    styledChord: AnnotatedString?,
    lyric: String,
    fontSize: Float,
    chordColor: Color,
    chordSpacerHeight: Dp,
    chordTrailingGap: Dp,
    continuesMidWord: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hasChord = styledChord != null && styledChord.isNotEmpty()
    val hasLyric = lyric.isNotEmpty()
    val gapPx = with(LocalDensity.current) { if (hasChord) chordTrailingGap.roundToPx() else 0 }
    val vSpacingPx = with(LocalDensity.current) { 2.dp.roundToPx() }

    Layout(
        modifier = modifier,
        content = {
            if (hasChord) {
                Text(
                    text = styledChord!!,
                    fontSize = (fontSize * 0.86f).sp,
                    lineHeight = (fontSize * 1.25f).sp,
                    fontWeight = FontWeight.Bold,
                    color = chordColor,
                    maxLines = 1,
                    modifier = Modifier.padding(end = chordTrailingGap),
                )
            } else {
                Spacer(Modifier.height(chordSpacerHeight))
            }
            Text(
                text = lyric.ifEmpty { " " },
                fontSize = fontSize.sp,
                maxLines = 1,
            )
            if (continuesMidWord) {
                Text(
                    text = "-",
                    fontSize = fontSize.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                )
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val chordPlaceable = measurables[0].measure(loose)
        val lyricPlaceable = measurables[1].measure(loose)
        val hyphenPlaceable = if (measurables.size > 2) measurables[2].measure(loose) else null

        val width = maxOf(chordPlaceable.width, lyricPlaceable.width)
        val height = chordPlaceable.height + vSpacingPx + lyricPlaceable.height
        layout(width, height) {
            chordPlaceable.placeRelative(0, 0)
            val chordVisualWidth = if (hasChord) (chordPlaceable.width - gapPx).coerceAtLeast(0) else 0
            val lyricX = if (hasChord && hasLyric && chordVisualWidth > lyricPlaceable.width) {
                ((chordVisualWidth - lyricPlaceable.width) / 2).coerceAtLeast(0)
            } else {
                0
            }
            val lyricY = chordPlaceable.height + vSpacingPx
            lyricPlaceable.placeRelative(lyricX, lyricY)

            if (hyphenPlaceable != null) {
                val rightStart = lyricX + lyricPlaceable.width
                val rightGap = width - rightStart
                if (rightGap >= hyphenPlaceable.width + 4) {
                    val hyphenX = rightStart + (rightGap - hyphenPlaceable.width) / 2
                    hyphenPlaceable.placeRelative(hyphenX, lyricY)
                }
            }
        }
    }
}

private fun buildWordUnits(segments: List<ChordLyricSegment>): List<List<ChordLyricSegment>> {
    val pieces = mutableListOf<ChordLyricSegment>()
    for (seg in segments) {
        if (seg.lyric.isEmpty()) {
            pieces.add(seg)
            continue
        }
        val runs = splitIntoWordRuns(seg.lyric)
        runs.forEachIndexed { idx, run ->
            pieces.add(ChordLyricSegment(chord = if (idx == 0) seg.chord else null, lyric = run))
        }
    }
    val units = mutableListOf<MutableList<ChordLyricSegment>>()
    for (piece in pieces) {
        val current = units.lastOrNull()
        val prev = current?.lastOrNull()
        if (current == null || prev == null || prev.lyric.isEmpty() || piece.lyric.isEmpty() ||
            prev.lyric.last().isWhitespace() || piece.lyric.first().isWhitespace()
        ) {
            units.add(mutableListOf(piece))
        } else {
            current.add(piece)
        }
    }
    return units
}

private fun splitIntoWordRuns(text: String): List<String> {
    val runs = mutableListOf<String>()
    var idx = 0
    while (idx < text.length) {
        val start = idx
        while (idx < text.length && !text[idx].isWhitespace()) idx++
        while (idx < text.length && text[idx].isWhitespace()) idx++
        runs.add(text.substring(start, idx))
    }
    return runs
}

@Composable
private fun PdfChartView(
    syncClient: JellySyncClient,
    songId: String,
    drawingKey: String,
    pdfFile: File,
    chart: SongChart,
    resolvedSections: List<ResolvedChartSection>,
    activeSectionId: String?,
    preScrollSectionId: String? = null,
    manualScrollSectionId: String?,
    showAnnotations: Boolean,
    isEditingInk: Boolean,
    isEraserMode: Boolean = false,
    penColorArgb: Long = 0xFFFFB300L,
    undoNonce: Int = 0,
    clearNonce: Int = 0,
    invertColors: Boolean,
    scrollDirection: PdfScrollDirection = PdfScrollDirection.VERTICAL,
    theme: StageTheme,
    onClearManualScroll: () -> Unit,
) {
    val listState = rememberLazyListState()
    val bitmaps = remember(songId, pdfFile.absolutePath) {
        renderPdfPages(pdfFile)
    }
    val pdfPagerState = rememberPagerState(initialPage = 0, pageCount = { bitmaps.size.coerceAtLeast(1) })
    val invertColorFilter = remember(invertColors) {
        if (invertColors) {
            ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        } else {
            null
        }
    }

    DisposableEffect(bitmaps) {
        onDispose {
            bitmaps.forEach { it.recycle() }
        }
    }

    suspend fun scrollToArrangementSection(sectionId: String) {
        if (chart.pdfSectionAnchors.isEmpty() || bitmaps.isEmpty()) return
        val chartSecId = resolvedSections.firstOrNull { it.arrangementSection.id == sectionId }?.chartSection?.id
        val anchor = chart.pdfSectionAnchors.firstOrNull {
            it.chartSectionId == chartSecId || it.chartSectionId == sectionId
        }
        val pageIndex = (anchor?.pageIndex ?: 0).coerceIn(0, bitmaps.lastIndex)
        if (scrollDirection == PdfScrollDirection.HORIZONTAL) {
            pdfPagerState.animateScrollToPage(pageIndex)
        } else {
            val bmpHeight = bitmaps[pageIndex].height
            val offset = ((anchor?.normalizedY ?: 0.0) * bmpHeight).roundToInt()
            listState.animateScrollToItem(index = pageIndex, scrollOffset = offset)
        }
    }

    var lastScrolledSectionId by remember(songId, scrollDirection) { mutableStateOf<String?>(null) }

    LaunchedEffect(preScrollSectionId, scrollDirection) {
        if (scrollDirection == PdfScrollDirection.VERTICAL) {
            val pre = preScrollSectionId ?: return@LaunchedEffect
            if (pre != lastScrolledSectionId) {
                lastScrolledSectionId = pre
                scrollToArrangementSection(pre)
            }
        }
    }

    LaunchedEffect(activeSectionId, scrollDirection) {
        val active = activeSectionId ?: return@LaunchedEffect
        if (active != lastScrolledSectionId) {
            lastScrolledSectionId = active
            scrollToArrangementSection(active)
        }
    }

    LaunchedEffect(manualScrollSectionId, scrollDirection) {
        manualScrollSectionId?.let {
            lastScrolledSectionId = it
            scrollToArrangementSection(it)
            onClearManualScroll()
        }
    }

    if (scrollDirection == PdfScrollDirection.HORIZONTAL) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(JellyTheme.stageBackground(theme)),
        ) {
            if (bitmaps.isNotEmpty()) {
                HorizontalPager(
                    state = pdfPagerState,
                    userScrollEnabled = !isEditingInk && bitmaps.size > 1,
                    modifier = Modifier.fillMaxSize(),
                ) { pageIdx ->
                    val bmp = bitmaps[pageIdx]
                    val aspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceAtLeast(0.1f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(modifier = Modifier.aspectRatio(aspect)) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                colorFilter = invertColorFilter,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (showAnnotations) {
                                InkAnnotationCanvas(
                                    syncClient = syncClient,
                                    drawingKey = "${drawingKey}_page_$pageIdx",
                                    legacyFallbackSongId = if (pageIdx == 0) songId else "",
                                    isEditing = isEditingInk,
                                    isEraserMode = isEraserMode,
                                    penColorArgb = penColorArgb,
                                    undoNonce = undoNonce,
                                    clearNonce = clearNonce,
                                    normalizedCoordinates = true,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                        }
                    }
                }
            }
            if (!isEditingInk && bitmaps.size > 1) {
                Text(
                    text = "Page ${pdfPagerState.currentPage + 1} / ${bitmaps.size}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .clip(CircleShape)
                        .background(JellyTheme.modalCardBackground(theme).copy(alpha = 0.88f))
                        .border(1.dp, JellyTheme.controlBorder(theme), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    } else {
        LazyColumn(
            state = listState,
            userScrollEnabled = !isEditingInk,
            modifier = Modifier
                .fillMaxSize()
                .background(JellyTheme.stageBackground(theme)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(bitmaps) { pageIdx, bmp ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        colorFilter = invertColorFilter,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (showAnnotations) {
                        InkAnnotationCanvas(
                            syncClient = syncClient,
                            drawingKey = "${drawingKey}_page_$pageIdx",
                            legacyFallbackSongId = if (pageIdx == 0) songId else "",
                            isEditing = isEditingInk,
                            isEraserMode = isEraserMode,
                            penColorArgb = penColorArgb,
                            undoNonce = undoNonce,
                            clearNonce = clearNonce,
                            normalizedCoordinates = true,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
        }
    }
}

private fun renderPdfPages(file: File): List<Bitmap> {
    val result = mutableListOf<Bitmap>()
    runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val width = (page.width * 2).coerceAtLeast(1024)
                        val height = (page.height * (width.toFloat() / page.width)).roundToInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        result.add(bmp)
                    }
                }
            }
        }
    }
    return result
}

@Composable
internal fun InkAnnotationCanvas(
    syncClient: JellySyncClient,
    drawingKey: String,
    legacyFallbackSongId: String,
    isEditing: Boolean,
    isEraserMode: Boolean = false,
    penColorArgb: Long = 0xFFFFB300L,
    undoNonce: Int = 0,
    clearNonce: Int = 0,
    modifier: Modifier = Modifier.fillMaxSize(),
    normalizedCoordinates: Boolean = false,
    scrollOffsetY: Float = 0f,
) {
    val strokes = remember(drawingKey, legacyFallbackSongId) {
        mutableStateListOf<InkStroke>().apply {
            addAll(syncClient.loadDrawings(drawingKey, legacyFallbackSongId))
        }
    }
    val currentPoints = remember { mutableStateListOf<InkPoint>() }
    var eraserPosition by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current
    val eraserRadiusPx = with(density) { 22.dp.toPx() }

    LaunchedEffect(undoNonce) {
        if (isEditing && undoNonce > 0 && strokes.isNotEmpty()) {
            strokes.removeAt(strokes.lastIndex)
            syncClient.saveDrawings(drawingKey, strokes.toList())
        }
    }

    LaunchedEffect(clearNonce) {
        if (isEditing && clearNonce > 0 && strokes.isNotEmpty()) {
            strokes.clear()
            syncClient.saveDrawings(drawingKey, emptyList())
        }
    }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .then(
                if (isEditing) {
                    Modifier.pointerInput(drawingKey, normalizedCoordinates, scrollOffsetY, isEraserMode, penColorArgb) {
                        fun toStoredPoint(x: Float, y: Float): InkPoint {
                            return if (normalizedCoordinates && size.width > 0 && size.height > 0) {
                                InkPoint(x / size.width.toFloat(), y / size.height.toFloat())
                            } else {
                                InkPoint(x, y + scrollOffsetY)
                            }
                        }

                        fun toScreenPoint(pt: InkPoint): Offset {
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            return if (normalizedCoordinates) {
                                Offset(pt.x * w, pt.y * h)
                            } else {
                                Offset(pt.x, pt.y - scrollOffsetY)
                            }
                        }

                        fun eraseNear(touch: Offset) {
                            val removed = strokes.removeAll { stroke ->
                                stroke.points.any { pt ->
                                    (toScreenPoint(pt) - touch).getDistance() <= eraserRadiusPx
                                }
                            }
                            if (removed) {
                                syncClient.saveDrawings(drawingKey, strokes.toList())
                            }
                        }

                        if (isEraserMode) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    eraserPosition = offset
                                    eraseNear(offset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    eraserPosition = change.position
                                    eraseNear(change.position)
                                },
                                onDragEnd = { eraserPosition = null },
                                onDragCancel = { eraserPosition = null },
                            )
                        } else {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentPoints.clear()
                                    currentPoints.add(toStoredPoint(offset.x, offset.y))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    currentPoints.add(toStoredPoint(change.position.x, change.position.y))
                                },
                                onDragEnd = {
                                    if (currentPoints.isNotEmpty()) {
                                        strokes.add(InkStroke(points = currentPoints.toList(), colorArgb = penColorArgb))
                                        currentPoints.clear()
                                        syncClient.saveDrawings(drawingKey, strokes.toList())
                                    }
                                },
                                onDragCancel = { currentPoints.clear() },
                            )
                        }
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (isEditing && isEraserMode) {
                    Modifier.pointerInput(drawingKey, normalizedCoordinates, scrollOffsetY) {
                        detectTapGestures(
                            onTap = { offset ->
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                fun toScreen(pt: InkPoint): Offset = if (normalizedCoordinates) {
                                    Offset(pt.x * w, pt.y * h)
                                } else {
                                    Offset(pt.x, pt.y - scrollOffsetY)
                                }
                                val removed = strokes.removeAll { stroke ->
                                    stroke.points.any { pt -> (toScreen(pt) - offset).getDistance() <= eraserRadiusPx }
                                }
                                if (removed) {
                                    syncClient.saveDrawings(drawingKey, strokes.toList())
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            ),
    ) {
        fun drawStroke(pts: List<InkPoint>, colorArgb: Long, width: Float) {
            if (pts.size < 2) return
            val w = size.width
            val h = size.height
            fun mapX(x: Float): Float = if (normalizedCoordinates) x * w else x
            fun mapY(y: Float): Float = if (normalizedCoordinates) y * h else (y - scrollOffsetY)
            val path = Path().apply {
                moveTo(mapX(pts.first().x), mapY(pts.first().y))
                for (p in pts.drop(1)) lineTo(mapX(p.x), mapY(p.y))
            }
            drawPath(
                path = path,
                color = Color(colorArgb),
                style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        for (s in strokes) drawStroke(s.points, s.colorArgb, s.strokeWidth)
        if (currentPoints.isNotEmpty()) drawStroke(currentPoints, penColorArgb, 5f)
        eraserPosition?.let { pos ->
            drawCircle(
                color = Color.White.copy(alpha = 0.75f),
                radius = eraserRadiusPx,
                center = pos,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

@Composable
private fun InkToolbar(
    theme: StageTheme,
    isEraserMode: Boolean,
    selectedColorArgb: Long,
    onSelectPen: () -> Unit,
    onSelectEraser: () -> Unit,
    onSelectColor: (Long) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contrastColor = if (theme.isDark) 0xFFFFFFFFL else 0xFF111827L
    val palette = listOf(0xFFFFB300L, 0xFF4099FFL, 0xFFFF453AL, contrastColor)

    Row(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(JellyTheme.modalCardBackground(theme))
            .border(1.dp, JellyTheme.controlBorder(theme), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Pen tool
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (!isEraserMode) JellyTheme.pbBlue.copy(alpha = 0.20f) else Color.Transparent)
                .border(
                    1.dp,
                    if (!isEraserMode) JellyTheme.pbBlue else Color.Transparent,
                    RoundedCornerShape(8.dp),
                )
                .clickable(onClick = onSelectPen)
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Pen",
                tint = if (!isEraserMode) JellyTheme.pbBlue else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Pen",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (!isEraserMode) JellyTheme.pbBlue else MaterialTheme.colorScheme.onSurface,
            )
        }

        // Eraser tool
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (isEraserMode) JellyTheme.pbAmber.copy(alpha = 0.22f) else Color.Transparent)
                .border(
                    1.dp,
                    if (isEraserMode) JellyTheme.pbAmber else Color.Transparent,
                    RoundedCornerShape(8.dp),
                )
                .clickable(onClick = onSelectEraser)
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Default.CleaningServices,
                contentDescription = "Eraser",
                tint = if (isEraserMode) JellyTheme.pbAmberText else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Erase",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isEraserMode) JellyTheme.pbAmberText else MaterialTheme.colorScheme.onSurface,
            )
        }

        VerticalDivider(modifier = Modifier.height(22.dp), color = JellyTheme.divider(theme))

        // Color swatches
        for (colorArgb in palette) {
            val isSelected = !isEraserMode && selectedColorArgb == colorArgb
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(colorArgb))
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) JellyTheme.pbBlue else JellyTheme.controlBorder(theme),
                        shape = CircleShape,
                    )
                    .clickable { onSelectColor(colorArgb) },
            )
        }

        VerticalDivider(modifier = Modifier.height(22.dp), color = JellyTheme.divider(theme))

        IconButton(onClick = onUndo, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Clear All", tint = JellyTheme.pbRed, modifier = Modifier.size(18.dp))
        }

        Button(
            onClick = onDone,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp),
        ) {
            Text("Done", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private enum class JellySettingsTab(val label: String, val compactLabel: String) {
    CHART_AND_DISPLAY("Chart & Display", "Display"),
    LIVE_SYNC_AND_PARTS("Live Sync & Parts", "Live Sync"),
    STORAGE_AND_ABOUT("Storage & About", "Storage"),
}

@Composable
private fun ResettableSliderSection(
    title: String,
    value: Float,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueSuffix: String,
    onLiveChange: ((Float) -> Unit)? = null,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val touchSlopPx = with(density) { 28.dp.toPx() }

    var sliderValue by remember(value) { mutableFloatStateOf(value) }
    var lastLiveInt by remember(value) { mutableIntStateOf(value.roundToInt()) }
    var lastLiveEmitMs by remember { mutableLongStateOf(0L) }
    var suppressSliderUntilMs by remember { mutableLongStateOf(0L) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            sliderValue = defaultValue
                            lastLiveInt = defaultValue.roundToInt()
                            onCommit(defaultValue)
                        }
                    )
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "${sliderValue.roundToInt()}$valueSuffix",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = JellyTheme.pbBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(JellyTheme.pbBlue.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(defaultValue, touchSlopPx) {
                    var lastTapUpMs = 0L
                    var downMs = 0L
                    var downPos = Offset.Zero
                    var movedTooFar = false
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull() ?: continue
                            if (change.changedToDown()) {
                                downMs = SystemClock.uptimeMillis()
                                downPos = change.position
                                movedTooFar = false
                            } else if (change.pressed) {
                                if ((change.position - downPos).getDistance() > touchSlopPx) {
                                    movedTooFar = true
                                }
                            } else if (change.changedToUp()) {
                                val now = SystemClock.uptimeMillis()
                                val isQuickTap = !movedTooFar && (now - downMs) < 300L
                                if (isQuickTap) {
                                    if (lastTapUpMs != 0L && (now - lastTapUpMs) < 420L) {
                                        lastTapUpMs = 0L
                                        change.consume()
                                        suppressSliderUntilMs = now + 250L
                                        sliderValue = defaultValue
                                        lastLiveInt = defaultValue.roundToInt()
                                        onCommit(defaultValue)
                                    } else {
                                        lastTapUpMs = now
                                    }
                                } else {
                                    lastTapUpMs = 0L
                                }
                            }
                        }
                    }
                },
        ) {
            Slider(
                value = sliderValue,
                onValueChange = { next ->
                    if (SystemClock.uptimeMillis() < suppressSliderUntilMs) return@Slider
                    sliderValue = next
                    if (onLiveChange != null) {
                        val snappedInt = next.roundToInt()
                        val now = SystemClock.uptimeMillis()
                        if (snappedInt != lastLiveInt && (now - lastLiveEmitMs) >= 50L) {
                            lastLiveInt = snappedInt
                            lastLiveEmitMs = now
                            val snapped = snappedInt.toFloat().coerceIn(valueRange.start, valueRange.endInclusive)
                            onLiveChange(snapped)
                        }
                    }
                },
                onValueChangeFinished = {
                    if (SystemClock.uptimeMillis() < suppressSliderUntilMs) return@Slider
                    val snapped = sliderValue.roundToInt().toFloat()
                        .coerceIn(valueRange.start, valueRange.endInclusive)
                    sliderValue = snapped
                    lastLiveInt = snapped.roundToInt()
                    onCommit(snapped)
                },
                valueRange = valueRange,
                steps = 0,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = JellyTheme.pbBlue,
                    inactiveTrackColor = Color.Gray.copy(alpha = 0.28f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun <T> InlineDropdownRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    theme: StageTheme,
    menuBackground: Color,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selected }?.second ?: ""

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(selectedLabel, fontSize = 14.sp, color = JellyTheme.pbBlue)
                Icon(
                    imageVector = if (expanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = JellyTheme.pbBlue,
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(menuBackground)
                    .border(1.dp, JellyTheme.controlBorder(theme), RoundedCornerShape(8.dp)),
            ) {
                options.forEachIndexed { idx, (optValue, optLabel) ->
                    val isSelected = optValue == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expanded = false
                                onSelect(optValue)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = optLabel,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) JellyTheme.pbBlue else MaterialTheme.colorScheme.onSurface,
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = JellyTheme.pbBlue,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (idx < options.lastIndex) {
                        HorizontalDivider(color = JellyTheme.divider(theme))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSettingsMenu(
    expanded: Boolean,
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    currentSongId: String?,
    isPdfChart: Boolean,
    onDismiss: () -> Unit,
    onOpenFullSettings: () -> Unit,
) {
    val s = uiState.settings
    val theme = s.stageTheme

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .width(320.dp)
            .background(JellyTheme.modalBackground(theme)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "QUICK SETTINGS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = JellyTheme.mutedText(theme),
            )

            if (currentSongId != null) {
                val songCapo = s.effectiveCapo(currentSongId)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Capo: $songCapo", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { syncClient.updateSettings { it.withSongCapo(currentSongId, songCapo - 1) } },
                            enabled = songCapo > 0,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp),
                        ) { Text("-") }
                        OutlinedButton(
                            onClick = { syncClient.updateSettings { it.withSongCapo(currentSongId, songCapo + 1) } },
                            enabled = songCapo < 7,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp),
                        ) { Text("+") }
                    }
                }
            }

            ResettableSliderSection(
                title = "Text Size",
                value = s.fontSizeSp,
                defaultValue = 18f,
                valueRange = 13f..30f,
                valueSuffix = " sp",
                onCommit = { newVal -> syncClient.updateSettings { it.copy(fontSizeSp = newVal) } },
            )

            InlineDropdownRow(
                label = "Display",
                options = listOf(
                    ChartDisplayMode.CHORDS_AND_LYRICS to "Chords + Lyrics",
                    ChartDisplayMode.CHORDS_ONLY to "Chords Only",
                    ChartDisplayMode.LYRICS_ONLY to "Lyrics Only",
                ),
                selected = s.displayMode,
                theme = theme,
                menuBackground = JellyTheme.modalCardBackground(theme),
                onSelect = { mode -> syncClient.updateSettings { it.copy(displayMode = mode) } },
            )

            InlineDropdownRow(
                label = "Theme",
                options = StageTheme.entries.map { it to it.displayName },
                selected = s.stageTheme,
                theme = theme,
                menuBackground = JellyTheme.modalCardBackground(theme),
                onSelect = { preset -> syncClient.updateSettings { it.withStageTheme(preset) } },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("2-Column Layout", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = s.twoColumnLayout,
                    onCheckedChange = { checked -> syncClient.updateSettings { it.copy(twoColumnLayout = checked) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "2-Column Long Sections",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (s.twoColumnLayout) 0.42f else 1f),
                )
                Switch(
                    checked = s.splitLongSectionsInSingleColumn,
                    enabled = !s.twoColumnLayout,
                    onCheckedChange = { checked ->
                        syncClient.updateSettings { it.copy(splitLongSectionsInSingleColumn = checked) }
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show Ink Notes", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = s.showAnnotations,
                    onCheckedChange = { checked -> syncClient.updateSettings { it.copy(showAnnotations = checked) } },
                )
            }

            if (isPdfChart && currentSongId != null) {
                val isInv = s.isPdfInverted(currentSongId)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Invert PDF Colors", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = isInv,
                        onCheckedChange = { checked -> syncClient.updateSettings { it.withPdfInverted(currentSongId, checked) } },
                    )
                }
            }

            HorizontalDivider(color = JellyTheme.divider(theme))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenFullSettings)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = JellyTheme.pbBlue, modifier = Modifier.size(18.dp))
                    Text("Settings...", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = JellyTheme.pbBlue)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = JellyTheme.mutedText(theme), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun FullSettingsDialog(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    currentSongId: String?,
    onRequestClearCache: () -> Unit,
    onClose: () -> Unit,
) {
    val s = uiState.settings
    val theme = s.stageTheme
    val isCompactPhone = LocalConfiguration.current.screenWidthDp < 600
    var selectedTab by remember { mutableStateOf(JellySettingsTab.CHART_AND_DISPLAY) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ConfigureDialogSystemBars(theme.isDark)
        Column(
            modifier = Modifier
                .then(
                    if (isCompactPhone) {
                        Modifier
                            .fillMaxWidth(0.96f)
                            .fillMaxHeight(0.90f)
                    } else {
                        Modifier
                            .widthIn(min = 340.dp, max = 720.dp)
                            .fillMaxWidth(0.92f)
                            .heightIn(min = 420.dp, max = 640.dp)
                    }
                )
                .clip(RoundedCornerShape(12.dp))
                .background(JellyTheme.modalBackground(theme))
                .border(1.dp, JellyTheme.controlBorder(theme), RoundedCornerShape(12.dp)),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(JellyTheme.modalHeaderBackground(theme))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = JellyTheme.pbBlue, modifier = Modifier.size(18.dp))
                    Text("Settings", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onClose,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Text("Done", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            HorizontalDivider(color = JellyTheme.divider(theme))

            // Sidebar + Detail Pane (horizontal tab strip on phones)
            if (isCompactPhone) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(JellyTheme.modalSidebarBackground(theme))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (tab in JellySettingsTab.entries) {
                        val isSelected = selectedTab == tab
                        val tabIcon = when (tab) {
                            JellySettingsTab.CHART_AND_DISPLAY -> Icons.Default.MusicNote
                            JellySettingsTab.LIVE_SYNC_AND_PARTS -> Icons.Default.Podcasts
                            JellySettingsTab.STORAGE_AND_ABOUT -> Icons.Default.Storage
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) JellyTheme.pbBlue else Color.Transparent)
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tabIcon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = tab.compactLabel,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                HorizontalDivider(color = JellyTheme.divider(theme))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (selectedTab) {
                        JellySettingsTab.CHART_AND_DISPLAY -> ChartAndDisplayTab(
                            syncClient = syncClient,
                            uiState = uiState,
                            currentSongId = currentSongId,
                            theme = theme,
                        )
                        JellySettingsTab.LIVE_SYNC_AND_PARTS -> LiveSyncAndPartsTab(
                            syncClient = syncClient,
                            uiState = uiState,
                            theme = theme,
                        )
                        JellySettingsTab.STORAGE_AND_ABOUT -> StorageAndAboutTab(
                            syncClient = syncClient,
                            theme = theme,
                            onRequestClearCache = onRequestClearCache,
                        )
                    }
                }
            } else {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .width(190.dp)
                            .fillMaxHeight()
                            .background(JellyTheme.modalSidebarBackground(theme))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (tab in JellySettingsTab.entries) {
                            val isSelected = selectedTab == tab
                            val tabIcon = when (tab) {
                                JellySettingsTab.CHART_AND_DISPLAY -> Icons.Default.MusicNote
                                JellySettingsTab.LIVE_SYNC_AND_PARTS -> Icons.Default.Podcasts
                                JellySettingsTab.STORAGE_AND_ABOUT -> Icons.Default.Storage
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) JellyTheme.pbBlue else Color.Transparent)
                                    .clickable { selectedTab = tab }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    imageVector = tabIcon,
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = tab.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    VerticalDivider(color = JellyTheme.divider(theme))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        when (selectedTab) {
                            JellySettingsTab.CHART_AND_DISPLAY -> ChartAndDisplayTab(
                                syncClient = syncClient,
                                uiState = uiState,
                                currentSongId = currentSongId,
                                theme = theme,
                            )
                            JellySettingsTab.LIVE_SYNC_AND_PARTS -> LiveSyncAndPartsTab(
                                syncClient = syncClient,
                                uiState = uiState,
                                theme = theme,
                            )
                            JellySettingsTab.STORAGE_AND_ABOUT -> StorageAndAboutTab(
                                syncClient = syncClient,
                                theme = theme,
                                onRequestClearCache = onRequestClearCache,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    theme: StageTheme,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(JellyTheme.modalCardBackground(theme))
            .border(1.dp, JellyTheme.controlBorder(theme), RoundedCornerShape(8.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            color = JellyTheme.mutedText(theme),
        )
        content()
    }
}

@Composable
private fun ChartAndDisplayTab(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    currentSongId: String?,
    theme: StageTheme,
) {
    val s = uiState.settings
    val isPdfChart = uiState.currentViewedChart?.sourceFormat == ChartSourceFormat.PDF

    SettingsCard(title = "Notation & Capo", theme = theme) {
        if (currentSongId != null) {
            val songNotation = s.effectiveNotationMode(currentSongId)
            val hasOverride = s.notationModeOverridesBySongId.containsKey(currentSongId)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("This Song", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (hasOverride) {
                    TextButton(
                        onClick = {
                            syncClient.updateSettings {
                                it.copy(notationModeOverridesBySongId = it.notationModeOverridesBySongId - currentSongId)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text("Reset", fontSize = 12.sp) }
                }
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = songNotation == ChordNotationMode.CHORDS,
                    onClick = { syncClient.updateSettings { it.withSongNotationMode(currentSongId, ChordNotationMode.CHORDS) } },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("Chords") }
                SegmentedButton(
                    selected = songNotation == ChordNotationMode.NASHVILLE_NUMBERS,
                    onClick = { syncClient.updateSettings { it.withSongNotationMode(currentSongId, ChordNotationMode.NASHVILLE_NUMBERS) } },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Numbers") }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Default (All Songs)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = s.notationMode == ChordNotationMode.CHORDS,
                    onClick = { syncClient.updateSettings { it.copy(notationMode = ChordNotationMode.CHORDS) } },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("Chords") }
                SegmentedButton(
                    selected = s.notationMode == ChordNotationMode.NASHVILLE_NUMBERS,
                    onClick = { syncClient.updateSettings { it.copy(notationMode = ChordNotationMode.NASHVILLE_NUMBERS) } },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Numbers") }
            }
        }

        if (currentSongId != null) {
            val songCapo = s.effectiveCapo(currentSongId)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Capo (This Song): $songCapo", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { syncClient.updateSettings { it.withSongCapo(currentSongId, songCapo - 1) } },
                        enabled = songCapo > 0,
                    ) { Text("-") }
                    OutlinedButton(
                        onClick = { syncClient.updateSettings { it.withSongCapo(currentSongId, songCapo + 1) } },
                        enabled = songCapo < 7,
                    ) { Text("+") }
                }
            }
        }

        InlineDropdownRow(
            label = "Accidentals",
            options = listOf(
                AccidentalPreference.AUTO to "Auto",
                AccidentalPreference.FLATS to "Flats (b)",
                AccidentalPreference.SHARPS to "Sharps (#)",
            ),
            selected = s.accidentalPreference,
            theme = theme,
            menuBackground = JellyTheme.modalBackground(theme),
            onSelect = { pref -> syncClient.updateSettings { it.copy(accidentalPreference = pref) } },
        )
    }

    SettingsCard(title = "Layout, Theme & Ink", theme = theme) {
        InlineDropdownRow(
            label = "Display",
            options = listOf(
                ChartDisplayMode.CHORDS_AND_LYRICS to "Chords + Lyrics",
                ChartDisplayMode.CHORDS_ONLY to "Chords Only",
                ChartDisplayMode.LYRICS_ONLY to "Lyrics Only",
            ),
            selected = s.displayMode,
            theme = theme,
            menuBackground = JellyTheme.modalBackground(theme),
            onSelect = { mode -> syncClient.updateSettings { it.copy(displayMode = mode) } },
        )

        ResettableSliderSection(
            title = "Text Size (double-tap to reset)",
            value = s.fontSizeSp,
            defaultValue = 18f,
            valueRange = 13f..30f,
            valueSuffix = " sp",
            onCommit = { newVal -> syncClient.updateSettings { it.copy(fontSizeSp = newVal) } },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("2-Column Layout", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = s.twoColumnLayout,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(twoColumnLayout = checked) } },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "2-Column Long Sections",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (s.twoColumnLayout) 0.42f else 1f),
            )
            Switch(
                checked = s.splitLongSectionsInSingleColumn,
                enabled = !s.twoColumnLayout,
                onCheckedChange = { checked ->
                    syncClient.updateSettings { it.copy(splitLongSectionsInSingleColumn = checked) }
                },
            )
        }
        if (s.twoColumnLayout && currentSongId != null && s.columnOverridesBySongId.containsKey(currentSongId)) {
            TextButton(
                onClick = {
                    syncClient.updateSettings {
                        it.copy(columnOverridesBySongId = it.columnOverridesBySongId - currentSongId)
                    }
                }
            ) {
                Text("Reset Column Layout", color = JellyTheme.pbRed)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Theme", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val themes = StageTheme.entries
                themes.forEachIndexed { idx, preset ->
                    SegmentedButton(
                        selected = s.stageTheme == preset,
                        onClick = { syncClient.updateSettings { it.withStageTheme(preset) } },
                        shape = SegmentedButtonDefaults.itemShape(idx, themes.size),
                    ) { Text(preset.displayName, maxLines = 1) }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Show Ink Notes", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = s.showAnnotations,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(showAnnotations = checked) } },
            )
        }

        if (isPdfChart && currentSongId != null) {
            val isInv = s.isPdfInverted(currentSongId)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Invert PDF Colors", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = isInv,
                    onCheckedChange = { checked -> syncClient.updateSettings { it.withPdfInverted(currentSongId, checked) } },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("PDF Scrolling", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val dirs = PdfScrollDirection.entries
                dirs.forEachIndexed { idx, dir ->
                    SegmentedButton(
                        selected = s.pdfScrollDirection == dir,
                        onClick = { syncClient.updateSettings { it.copy(pdfScrollDirection = dir) } },
                        shape = SegmentedButtonDefaults.itemShape(idx, dirs.size),
                    ) { Text(dir.displayName, maxLines = 1) }
                }
            }
        }
    }

    SettingsCard(title = "Section & Song Progress", theme = theme) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Bar & Beat Counter", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = s.showBarBeatPill,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(showBarBeatPill = checked) } },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Section Bar Count", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = s.showSectionBarPill,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(showSectionBarPill = checked) } },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Section Progress Fill", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = s.showSectionProgressFill,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(showSectionProgressFill = checked) } },
            )
        }

        if (s.showSectionProgressFill) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Fill Color", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val styles = SectionProgressColorStyle.entries
                    styles.forEachIndexed { idx, style ->
                        SegmentedButton(
                            selected = s.sectionProgressColorStyle == style,
                            onClick = { syncClient.updateSettings { it.copy(sectionProgressColorStyle = style) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, styles.size),
                        ) { Text(style.displayName, maxLines = 1) }
                    }
                }
            }

            ResettableSliderSection(
                title = "Fill Intensity (double-tap to reset)",
                value = s.sectionProgressFillIntensity,
                defaultValue = 8f,
                valueRange = 2f..25f,
                valueSuffix = "%",
                onCommit = { newVal -> syncClient.updateSettings { it.copy(sectionProgressFillIntensity = newVal) } },
            )
        }
    }
}

@Composable
private fun LiveSyncAndPartsTab(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    theme: StageTheme,
) {
    val s = uiState.settings
    var isPreferredPartDialogOpen by remember { mutableStateOf(false) }

    SettingsCard(title = "Live Sync & Instrument Parts", theme = theme) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Skip Songs Without Charts", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = s.skipSongsWithoutCharts,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(skipSongsWithoutCharts = checked) } },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Auto-Save Synced Charts", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = s.autoSaveSyncedChartsToLibrary,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(autoSaveSyncedChartsToLibrary = checked) } },
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isPreferredPartDialogOpen = true }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Preferred Part", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = s.preferredPartName ?: "Chord Chart (Default)",
                    color = JellyTheme.pbBlue,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = JellyTheme.pbBlue)
            }
        }
        if (isPreferredPartDialogOpen) {
            PreferredPartPickerDialog(
                darkTheme = theme.isDark,
                currentPartName = s.preferredPartName,
                setlistParts = syncClient.availableSetlistPartNames(uiState),
                onSelect = { part ->
                    syncClient.setPreferredPart(part)
                    isPreferredPartDialogOpen = false
                },
                onDismiss = { isPreferredPartDialogOpen = false },
            )
        }

        InlineDropdownRow(
            label = "Auto-Link Flip",
            options = listOf(
                0 to "On Beat 1",
                1 to "1 Beat Early",
                2 to "2 Beats Early",
            ),
            selected = s.autoLinkLookaheadBeats,
            theme = theme,
            menuBackground = JellyTheme.modalBackground(theme),
            onSelect = { beats -> syncClient.updateSettings { it.copy(autoLinkLookaheadBeats = beats) } },
        )
    }
}

@Composable
private fun StorageAndAboutTab(
    syncClient: JellySyncClient,
    theme: StageTheme,
    onRequestClearCache: () -> Unit,
) {
    val context = LocalContext.current
    val packageInfo = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val versionName = packageInfo?.versionName ?: "1.0.0"
    val versionCode = packageInfo?.let { PackageInfoCompat.getLongVersionCode(it).toInt() } ?: 1
    val updateState by syncClient.updateManager.state.collectAsState()
    val uiState by syncClient.uiState.collectAsState()
    val practiceSetIds by syncClient.practiceStore.availableSetlistIds.collectAsState()
    val practiceUsage = remember(practiceSetIds) { syncClient.practiceStore.formattedTotalDiskUsage() }
    var isDeleteAllPracticeConfirmOpen by remember { mutableStateOf(false) }

    SettingsCard(title = "Practice Audio", theme = theme) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Downloaded Stems", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "${practiceSetIds.size} ${if (practiceSetIds.size == 1) "set" else "sets"} • $practiceUsage",
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = JellyTheme.mutedText(theme),
            )
        }

        InlineDropdownRow(
            label = "Auto-Purge Past Practice Audio",
            options = listOf(
                0 to "Never",
                3 to "After 3 Days",
                7 to "After 7 Days",
                14 to "After 14 Days",
                30 to "After 30 Days",
            ),
            selected = uiState.settings.autoPurgePracticeDays,
            theme = theme,
            menuBackground = JellyTheme.modalBackground(theme),
            onSelect = { days ->
                syncClient.updateSettings { it.copy(autoPurgePracticeDays = days) }
                syncClient.purgeExpiredPracticeAudio()
            },
        )

        Text(
            text = "Only deletes practice audio stems for past sets. Setlists, charts, Library songs, and Ink notes are kept, and stems can be re-downloaded anytime.",
            fontSize = 12.sp,
            color = JellyTheme.mutedText(theme),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { syncClient.purgeExpiredPracticeAudio(includeAllPast = true) },
                enabled = practiceSetIds.isNotEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = JellyTheme.pbRed, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Delete Past Audio",
                    color = JellyTheme.pbRed,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Button(
                onClick = { isDeleteAllPracticeConfirmOpen = true },
                enabled = practiceSetIds.isNotEmpty(),
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JellyTheme.pbRed,
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Delete All Audio",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (isDeleteAllPracticeConfirmOpen) {
        AlertDialog(
            onDismissRequest = { isDeleteAllPracticeConfirmOpen = false },
            title = { Text("Delete All Practice Audio?") },
            text = {
                ConfigureDialogSystemBars(theme.isDark)
                Text(
                    "This removes all downloaded practice stems ($practiceUsage across ${practiceSetIds.size} ${if (practiceSetIds.size == 1) "set" else "sets"}) from this device. Your setlists, charts, Library songs, and Ink notes will be kept, and stems can be re-downloaded anytime."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        syncClient.exitPracticeMode()
                        syncClient.practiceStore.deleteAllPracticeAudio()
                        isDeleteAllPracticeConfirmOpen = false
                    }
                ) {
                    Text("Delete All Audio", color = JellyTheme.pbRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { isDeleteAllPracticeConfirmOpen = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    SettingsCard(title = "Offline Cache", theme = theme) {
        Text(
            text = "Your Library, Custom Sets, and Ink notes are always preserved when clearing cached live charts.",
            fontSize = 12.sp,
            color = JellyTheme.mutedText(theme),
        )
        OutlinedButton(onClick = onRequestClearCache) {
            Icon(Icons.Default.Delete, contentDescription = null, tint = JellyTheme.pbRed, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Clear Cached Live Charts", color = JellyTheme.pbRed, fontWeight = FontWeight.SemiBold)
        }
    }

    SettingsCard(title = "About", theme = theme) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Jelly Charts", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "v$versionName ($versionCode)",
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = JellyTheme.mutedText(theme),
            )
        }

        when (val st = updateState) {
            is AppUpdateState.Checking -> {
                Text("Checking GitHub Releases...", fontSize = 12.sp, color = JellyTheme.mutedText(theme))
            }
            is AppUpdateState.UpToDate -> {
                Text("You're up to date.", fontSize = 12.sp, color = JellyTheme.pbGreen)
            }
            is AppUpdateState.Available -> {
                Text("Update available: ${st.release.tagName}", fontSize = 12.sp, color = JellyTheme.pbBlue, fontWeight = FontWeight.SemiBold)
                Button(onClick = { syncClient.updateManager.downloadAndInstall(context, st.release) }) {
                    Text("Update Now (${st.release.tagName})")
                }
            }
            is AppUpdateState.Downloading -> {
                Text("Downloading ${st.release.tagName}...", fontSize = 12.sp, color = JellyTheme.pbBlue)
                LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
            }
            is AppUpdateState.ReadyToInstall -> {
                Button(onClick = { syncClient.updateManager.launchInstaller(context, st.apkFile) }) {
                    Text("Install ${st.release.tagName}")
                }
            }
            is AppUpdateState.Error -> {
                Text(st.message, fontSize = 12.sp, color = JellyTheme.pbRed)
                OutlinedButton(onClick = { syncClient.updateManager.checkForUpdates(silent = false) }) {
                    Text("Check for Updates")
                }
            }
            AppUpdateState.Idle -> {
                OutlinedButton(onClick = { syncClient.updateManager.checkForUpdates(silent = false) }) {
                    Text("Check for Updates")
                }
            }
        }
        if (updateState is AppUpdateState.UpToDate) {
            OutlinedButton(onClick = { syncClient.updateManager.checkForUpdates(silent = false) }) {
                Text("Check Again")
            }
        }
    }
}

@Composable
private fun PreferredPartPickerDialog(
    darkTheme: Boolean,
    currentPartName: String?,
    setlistParts: List<String>,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val groups = listOf(
        "Strings" to listOf("Violin 1", "Violin 2", "Viola", "Cello", "Upright Bass", "Strings"),
        "Brass" to listOf("Trumpet 1", "Trumpet 2", "Trombone", "French Horn", "Tuba", "Brass"),
        "Woodwinds" to listOf("Flute", "Clarinet", "Oboe", "Alto Sax", "Tenor Sax", "Bari Sax", "Woodwinds"),
        "Rhythm & Vocals" to listOf("Lead Sheet", "Piano", "Keys", "Vocals", "Acoustic Guitar", "Electric Guitar", "Bass", "Drums"),
    )
    var expandedGroup by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preferred Part") },
        text = {
            ConfigureDialogSystemBars(darkTheme)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(null) }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Chord Chart (Default)", fontWeight = FontWeight.SemiBold)
                    if (currentPartName == null) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF29B6F6))
                    }
                }

                if (setlistParts.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        "In This Setlist",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                    for (part in setlistParts) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(part) }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(part)
                            if (currentPartName.equals(part, ignoreCase = true)) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF29B6F6))
                            }
                        }
                    }
                }

                HorizontalDivider()
                for ((groupName, items) in groups) {
                    val isExpanded = expandedGroup == groupName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedGroup = if (isExpanded) null else groupName }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(groupName, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    if (isExpanded) {
                        for (item in items) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(item) }
                                    .padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(item)
                                if (currentPartName.equals(item, ignoreCase = true)) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF29B6F6))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun EmptyStageView(
    songTitle: String?,
    onOpenConnect: () -> Unit,
    onLoadDemo: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (songTitle == null) "Connect to PeanutButter or import a chart" else "No chart attached to \"$songTitle\"",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onOpenConnect) {
            Text("Connect to PeanutButter")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onLoadDemo) {
            Text("Load Demo Chart")
        }
    }
}

private fun parseHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        when (cleaned.length) {
            6 -> Color(("FF$cleaned").toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> null
        }
    }.getOrNull()
}
