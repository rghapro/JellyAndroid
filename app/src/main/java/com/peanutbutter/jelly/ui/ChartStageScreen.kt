package com.peanutbutter.jelly.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.peanutbutter.jelly.sync.InkPoint
import com.peanutbutter.jelly.sync.InkStroke
import com.peanutbutter.jelly.sync.JellySyncClient
import com.peanutbutter.jelly.sync.JellyUiState
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartStageScreen(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    onOpenConnect: () -> Unit,
    onToggleSidebar: () -> Unit,
) {
    var isSettingsSheetOpen by remember { mutableStateOf(false) }
    var isEditingInk by remember { mutableStateOf(false) }
    var manualScrollSectionId by remember { mutableStateOf<String?>(null) }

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
            .background(MaterialTheme.colorScheme.background),
    ) {
        StageHeaderBar(
            syncClient = syncClient,
            uiState = uiState,
            effectiveLiveKey = effectiveLiveKey,
            isEditingInk = isEditingInk,
            onToggleSidebar = onToggleSidebar,
            onToggleInk = { isEditingInk = !isEditingInk },
            onOpenSettings = { isSettingsSheetOpen = true },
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
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { pageIndex ->
                val (songIdx, pageSong) = visibleSongEntries[pageIndex]
                val isViewedPage = songIdx == uiState.viewedSongIndex
                val isLiveFollowedPage = uiState.isFollowingLive && songIdx == uiState.liveSongIndex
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
                        SectionPillsStrip(
                            resolvedSections = resolvedSections,
                            activeSectionId = if (isLiveFollowedPage) uiState.activeSectionId else null,
                            enqueuedSectionId = if (isLiveFollowedPage) uiState.enqueuedSectionId else null,
                            nextSectionId = if (isLiveFollowedPage) uiState.nextSectionId else null,
                            darkTheme = uiState.settings.darkStageTheme,
                            onSelectSection = { manualScrollSectionId = it },
                        )

                        if (isLiveFollowedPage) {
                            uiState.enqueuedSectionName?.let { enqueuedName ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFFF9800))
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
                                    songId = pageSong.songId,
                                    pdfFile = pdfFile,
                                    chart = pageChart,
                                    resolvedSections = resolvedSections,
                                    activeSectionId = if (isLiveFollowedPage) uiState.activeSectionId else null,
                                    manualScrollSectionId = if (isViewedPage) manualScrollSectionId else null,
                                    onClearManualScroll = { manualScrollSectionId = null },
                                )
                            } else if (pageChart.sourceFormat == ChartSourceFormat.MUSIC_XML && xmlBytes != null) {
                                val rawDelta = pageBaseKey.root.semitonesTo(pageLiveKey.root) - uiState.settings.capo
                                val normalizedDelta = ((rawDelta % 12) + 12) % 12
                                val signedDelta = if (normalizedDelta > 6) normalizedDelta - 12 else normalizedDelta
                                val zoom = (uiState.settings.fontSizeSp / 18f).coerceIn(0.65f, 1.6f).toDouble()
                                MusicXmlChartView(
                                    syncClient = syncClient,
                                    chartKey = pageDrawingKey,
                                    musicXmlBytes = xmlBytes,
                                    chart = pageChart,
                                    resolvedSections = resolvedSections,
                                    transposeSemitones = signedDelta,
                                    darkTheme = uiState.settings.darkStageTheme,
                                    zoomScale = zoom,
                                    activeSectionId = if (isLiveFollowedPage) uiState.activeSectionId else null,
                                    manualScrollSectionId = if (isViewedPage) manualScrollSectionId else null,
                                    onClearManualScroll = { manualScrollSectionId = null },
                                )
                            } else {
                                key(pageDrawingKey) {
                                    StructuredChartScrollView(
                                        syncClient = syncClient,
                                        uiState = uiState,
                                        songId = pageSong.songId,
                                        groupedSections = groupedSections,
                                        chartBaseKey = pageBaseKey,
                                        effectiveLiveKey = pageLiveKey,
                                        isLiveActive = isLiveFollowedPage,
                                        isViewedPage = isViewedPage,
                                        manualScrollSectionId = if (isViewedPage) manualScrollSectionId else null,
                                        onClearManualScroll = { manualScrollSectionId = null },
                                    )
                                }
                            }

                            if (uiState.settings.showAnnotations) {
                                InkAnnotationCanvas(
                                    syncClient = syncClient,
                                    drawingKey = pageDrawingKey,
                                    legacyFallbackSongId = pageSong.songId,
                                    isEditing = isEditingInk && isViewedPage,
                                )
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
    }

    if (isSettingsSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { isSettingsSheetOpen = false },
            sheetState = sheetState,
        ) {
            ConfigureDialogSystemBars(uiState.settings.darkStageTheme)
            MusicianSettingsSheet(
                syncClient = syncClient,
                uiState = uiState,
                currentSongId = song?.songId,
                onClose = { isSettingsSheetOpen = false },
            )
        }
    }
}

@Composable
private fun StageHeaderBar(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    effectiveLiveKey: MusicalKey,
    isEditingInk: Boolean,
    onToggleSidebar: () -> Unit,
    onToggleInk: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val song = uiState.currentViewedSong
    val activeVariant = song?.let { syncClient.activeVariant(it, uiState) }
    var isVariantMenuOpen by remember { mutableStateOf(false) }
    val keyBadge = when {
        uiState.settings.notationMode == ChordNotationMode.NASHVILLE_NUMBERS ->
            "Key: ${effectiveLiveKey.displayName} (NNS)"
        uiState.settings.capo > 0 -> {
            val shapeKey = effectiveLiveKey.transposed(bySemitones = -uiState.settings.capo)
            "Key: ${effectiveLiveKey.displayName} (Capo ${uiState.settings.capo} -> ${shapeKey.displayName})"
        }
        else -> "Key: ${effectiveLiveKey.displayName}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        // Row 1: Fixed 36.dp height (Menu + Title + Actions)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleSidebar, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Menu, contentDescription = "Setlist")
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = song?.title ?: "Jelly Charts",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (song != null && song.chartVariants.size > 1) {
                Box {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 175.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            .clickable { isVariantMenuOpen = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = variantFormatIcon(activeVariant?.sourceFormat ?: ChartSourceFormat.STRUCTURED),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = activeVariant?.name ?: "Chart",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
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
                                    leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFB300)) },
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
                Spacer(Modifier.width(4.dp))
            }
            if (song != null) {
                IconButton(onClick = onToggleInk, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Draw,
                        contentDescription = "Ink Notes",
                        tint = if (isEditingInk) Color(0xFFFF9800) else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Tune, contentDescription = "Settings")
            }
        }

        // Row 2: Fixed 28.dp height (Metadata + Beat/Bar pills)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .padding(start = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = keyBadge,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color(0xFF29B6F6),
                maxLines = 1,
                softWrap = false,
            )
            if (uiState.liveBPM > 0.0) {
                Text(
                    text = "${JellySyncClient.formatBPM(uiState.liveBPM)} BPM • ${uiState.liveTimeSignature}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (!syncClient.isShowingLookaheadForSkippedSong(uiState)) {
                TransportBeatBadge(syncClient = syncClient)
            }
            if (uiState.isLoopActive) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Repeat, contentDescription = null, tint = Color(0xFFFF9800), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (uiState.loopMode == "infinite") "Loop" else "1x Loop",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFF9800),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

private fun variantFormatIcon(format: ChartSourceFormat) = when (format) {
    ChartSourceFormat.STRUCTURED -> Icons.Default.Description
    ChartSourceFormat.PDF -> Icons.Default.PictureAsPdf
    ChartSourceFormat.MUSIC_XML -> Icons.Default.MusicNote
}

@Composable
private fun TransportBeatBadge(syncClient: JellySyncClient) {
    val clock by syncClient.transportClock.collectAsState()
    if (clock.isPlaying) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = String.format("%03d.%d", clock.bar, clock.beat),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF29B6F6).copy(alpha = 0.2f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            if (clock.sectionBar > 0 && clock.sectionTotalBars > 0) {
                val isLastBar = clock.sectionBar >= clock.sectionTotalBars
                val barColor = if (isLastBar) Color(0xFFFF9800) else Color(0xFF29B6F6)
                val barBgAlpha = if (isLastBar) 0.28f else 0.18f
                Text(
                    text = "Bar ${clock.sectionBar}/${clock.sectionTotalBars}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = barColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(barColor.copy(alpha = barBgAlpha))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionPillsStrip(
    resolvedSections: List<ResolvedChartSection>,
    activeSectionId: String?,
    enqueuedSectionId: String?,
    nextSectionId: String?,
    darkTheme: Boolean,
    onSelectSection: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = if (darkTheme) 0.35f else 0.05f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (item in resolvedSections) {
            val secId = item.arrangementSection.id
            val isActive = activeSectionId == secId
            val isEnqueued = enqueuedSectionId == secId
            val isNext = nextSectionId == secId
            val pillColor = parseHexColor(item.arrangementSection.colorHex) ?: Color.Gray
            val borderColor = when {
                isEnqueued -> Color(0xFFFF9800)
                isActive -> Color.White
                isNext -> Color(0xFF29B6F6)
                else -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(pillColor.copy(alpha = if (isActive) 1f else 0.45f))
                    .border(
                        width = if (isEnqueued || isActive) 2.5.dp else 1.5.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(6.dp),
                    )
                    .clickable { onSelectSection(secId) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = item.arrangementSection.abbreviation,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun StructuredChartScrollView(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    songId: String,
    groupedSections: List<GroupedChartSection>,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
    isLiveActive: Boolean,
    isViewedPage: Boolean,
    manualScrollSectionId: String?,
    onClearManualScroll: () -> Unit,
) {
    val twoColumn = uiState.settings.twoColumnLayout
    val scrollState = rememberScrollState()
    val lazyListState = rememberLazyListState()
    val cardPositions = remember(songId) { mutableMapOf<String, Int>() }
    val scope = rememberCoroutineScope()

    fun scrollToArrangementSection(sectionId: String) {
        if (twoColumn) {
            val targetGroupId = groupedSections.firstOrNull { it.contains(sectionId) }?.id ?: sectionId
            val targetY = cardPositions[targetGroupId] ?: return
            scope.launch {
                scrollState.animateScrollTo(
                    value = (targetY - 18).coerceAtLeast(0),
                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                )
            }
        } else {
            val targetIdx = groupedSections.indexOfFirst { it.contains(sectionId) }
            if (targetIdx >= 0) {
                scope.launch {
                    lazyListState.animateScrollToItem(targetIdx)
                }
            }
        }
    }

    LaunchedEffect(songId, twoColumn) {
        if (twoColumn) {
            scrollState.scrollTo(0)
        } else {
            lazyListState.scrollToItem(0)
        }
    }

    LaunchedEffect(uiState.activeSectionId, uiState.isFollowingLive, songId, isLiveActive) {
        if (isLiveActive && uiState.isFollowingLive) {
            uiState.activeSectionId?.let { scrollToArrangementSection(it) }
        }
    }

    LaunchedEffect(manualScrollSectionId, isViewedPage) {
        if (!isViewedPage) return@LaunchedEffect
        manualScrollSectionId?.let {
            scrollToArrangementSection(it)
            onClearManualScroll()
        }
    }

    if (twoColumn) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            val (leftColumn, rightColumn) = splitIntoTwoColumns(
                groups = groupedSections,
                overrides = uiState.settings.columnOverridesBySongId[songId].orEmpty(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    for (group in leftColumn) {
                        SectionCard(
                            group = group,
                            isActive = isLiveActive && group.contains(uiState.activeSectionId),
                            isEnqueued = isLiveActive && group.contains(uiState.enqueuedSectionId),
                            activePartIndex = if (isLiveActive) group.activePartIndex(uiState.activeSectionId) else null,
                            settings = uiState.settings,
                            chartBaseKey = chartBaseKey,
                            effectiveLiveKey = effectiveLiveKey,
                            allowColumnMove = true,
                            currentColumn = 0,
                            onMoveColumn = { targetCol ->
                                moveCardToColumn(syncClient, uiState, songId, groupedSections, group.id, targetCol)
                            },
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
                        SectionCard(
                            group = group,
                            isActive = isLiveActive && group.contains(uiState.activeSectionId),
                            isEnqueued = isLiveActive && group.contains(uiState.enqueuedSectionId),
                            activePartIndex = if (isLiveActive) group.activePartIndex(uiState.activeSectionId) else null,
                            settings = uiState.settings,
                            chartBaseKey = chartBaseKey,
                            effectiveLiveKey = effectiveLiveKey,
                            allowColumnMove = true,
                            currentColumn = 1,
                            onMoveColumn = { targetCol ->
                                moveCardToColumn(syncClient, uiState, songId, groupedSections, group.id, targetCol)
                            },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                cardPositions[group.id] = coords.positionInParent().y.roundToInt()
                            },
                        )
                    }
                }
            }
        }
    } else {
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(groupedSections, key = { it.id }) { group ->
                SectionCard(
                    group = group,
                    isActive = isLiveActive && group.contains(uiState.activeSectionId),
                    isEnqueued = isLiveActive && group.contains(uiState.enqueuedSectionId),
                    activePartIndex = if (isLiveActive) group.activePartIndex(uiState.activeSectionId) else null,
                    settings = uiState.settings,
                    chartBaseKey = chartBaseKey,
                    effectiveLiveKey = effectiveLiveKey,
                    allowColumnMove = false,
                    currentColumn = 0,
                    onMoveColumn = {},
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
    group: GroupedChartSection,
    isActive: Boolean,
    isEnqueued: Boolean,
    activePartIndex: Int?,
    settings: com.peanutbutter.jelly.sync.MusicianViewSettings,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
    allowColumnMove: Boolean,
    currentColumn: Int,
    onMoveColumn: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = parseHexColor(group.primaryArrangementSection.colorHex) ?: Color(0xFF29B6F6)
    val darkTheme = settings.darkStageTheme
    val bgColor = if (darkTheme) {
        Color.White.copy(alpha = if (isActive) 0.12f else 0.07f)
    } else {
        Color.Black.copy(alpha = if (isActive) 0.06f else 0.02f)
    }
    val borderColor = when {
        isEnqueued -> Color(0xFFFF9800)
        isActive -> accent
        darkTheme -> Color.White.copy(alpha = 0.14f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .border(
                    width = if (isEnqueued || isActive) 2.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp),
                )
                .then(
                    if (allowColumnMove) {
                        Modifier.combinedClickable(
                            onClick = {},
                            onLongClick = { menuExpanded = true },
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = group.primaryArrangementSection.name.uppercase(),
                    fontSize = (settings.fontSizeSp * 0.72f).coerceAtLeast(12f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                )
                group.sliceLabel?.let { sliceLabel ->
                    Text(
                        text = sliceLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFF9800),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFFF9800).copy(alpha = 0.18f))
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
                                .clip(CircleShape)
                                .background(accent)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    } else {
                        Text(
                            text = "x${group.spanCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (isEnqueued) {
                    Text(
                        text = "QUEUED",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.Black,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFFF9800))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            val chartSection = group.chartSection
            if (chartSection != null) {
                for (line in chartSection.lines) {
                    ChartLineView(
                        line = line,
                        settings = settings,
                        chartBaseKey = chartBaseKey,
                        effectiveLiveKey = effectiveLiveKey,
                    )
                }
            } else {
                Text(
                    text = "—",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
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

@Composable
private fun ChartLineView(
    line: ChartLine,
    settings: com.peanutbutter.jelly.sync.MusicianViewSettings,
    chartBaseKey: MusicalKey,
    effectiveLiveKey: MusicalKey,
) {
    val fontSize = settings.fontSizeSp
    val chordColor = if (settings.darkStageTheme) Color(0xFFFCC747) else Color(0xFFC26105)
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
                    capo = settings.capo,
                    notationMode = settings.notationMode,
                    accidentalPreference = settings.accidentalPreference,
                )
            }
        }
    }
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
    val chordGap = (fontSize * 0.6f).coerceAtLeast(10f).dp
    val formattedChords = remember(segments, chartBaseKey, effectiveLiveKey, capo, notationMode, accidentalPreference) {
        segments.map { seg ->
            seg.chord?.takeIf { it.isNotEmpty() }?.let { raw ->
                ChordFormatter.formatToken(
                    rawChord = raw,
                    fromKey = chartBaseKey,
                    toKey = effectiveLiveKey,
                    capo = capo,
                    notation = notationMode,
                    accidentalPreference = accidentalPreference,
                )
            }
        }
    }

    if (!showLyrics) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy((fontSize * 0.8f).coerceAtLeast(14f).dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (formatted in formattedChords) {
                if (!formatted.isNullOrEmpty()) {
                    Text(
                        text = formatted,
                        fontSize = (fontSize * 0.88f).sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = chordColor,
                        maxLines = 1,
                    )
                }
            }
        }
    } else {
        val wordUnits = remember(segments, formattedChords) {
            val formattedSegments = segments.mapIndexed { idx, seg ->
                ChordLyricSegment(chord = formattedChords.getOrNull(idx), lyric = seg.lyric)
            }
            buildWordUnits(formattedSegments)
        }
        val chordSpacerHeight = with(LocalDensity.current) { (fontSize * 1.15f).sp.toDp() }
        FlowRow(
            horizontalArrangement = Arrangement.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            wordUnits.forEachIndexed { unitIdx, unit ->
                if (unit.size == 1) {
                    val seg = unit[0]
                    val isLast = unitIdx == wordUnits.lastIndex
                    ChordLyricPiece(
                        formattedChord = seg.chord,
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
                            ChordLyricPiece(
                                formattedChord = seg.chord,
                                lyric = seg.lyric,
                                fontSize = fontSize,
                                chordColor = chordColor,
                                chordSpacerHeight = chordSpacerHeight,
                                chordTrailingGap = if (isLast) 0.dp else chordGap,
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
    formattedChord: String?,
    lyric: String,
    fontSize: Float,
    chordColor: Color,
    chordSpacerHeight: Dp,
    chordTrailingGap: Dp,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.Start, modifier = modifier) {
        if (!formattedChord.isNullOrEmpty()) {
            Text(
                text = formattedChord,
                fontSize = (fontSize * 0.88f).sp,
                lineHeight = (fontSize * 1.15f).sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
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
    songId: String,
    pdfFile: File,
    chart: SongChart,
    resolvedSections: List<ResolvedChartSection>,
    activeSectionId: String?,
    manualScrollSectionId: String?,
    onClearManualScroll: () -> Unit,
) {
    val listState = rememberLazyListState()
    val bitmaps = remember(songId, pdfFile.absolutePath) {
        renderPdfPages(pdfFile)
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
        val bmpHeight = bitmaps[pageIndex].height
        val offset = ((anchor?.normalizedY ?: 0.0) * bmpHeight).roundToInt()
        listState.animateScrollToItem(index = pageIndex, scrollOffset = offset)
    }

    LaunchedEffect(activeSectionId) {
        activeSectionId?.let { scrollToArrangementSection(it) }
    }

    LaunchedEffect(manualScrollSectionId) {
        manualScrollSectionId?.let {
            scrollToArrangementSection(it)
            onClearManualScroll()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A1A)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(bitmaps) { _, bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth(),
            )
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
private fun InkAnnotationCanvas(
    syncClient: JellySyncClient,
    drawingKey: String,
    legacyFallbackSongId: String,
    isEditing: Boolean,
) {
    val strokes = remember(drawingKey, legacyFallbackSongId) {
        mutableStateListOf<InkStroke>().apply {
            addAll(syncClient.loadDrawings(drawingKey, legacyFallbackSongId))
        }
    }
    val currentPoints = remember { mutableStateListOf<InkPoint>() }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isEditing) {
                    Modifier.pointerInput(drawingKey) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentPoints.clear()
                                currentPoints.add(InkPoint(offset.x, offset.y))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                currentPoints.add(InkPoint(change.position.x, change.position.y))
                            },
                            onDragEnd = {
                                if (currentPoints.isNotEmpty()) {
                                    strokes.add(InkStroke(points = currentPoints.toList()))
                                    currentPoints.clear()
                                    syncClient.saveDrawings(drawingKey, strokes.toList())
                                }
                            },
                            onDragCancel = { currentPoints.clear() },
                        )
                    }
                } else {
                    Modifier
                }
            ),
    ) {
        fun drawStroke(pts: List<InkPoint>, colorArgb: Long, width: Float) {
            if (pts.size < 2) return
            val path = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (p in pts.drop(1)) lineTo(p.x, p.y)
            }
            drawPath(
                path = path,
                color = Color(colorArgb),
                style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        for (s in strokes) drawStroke(s.points, s.colorArgb, s.strokeWidth)
        if (currentPoints.isNotEmpty()) drawStroke(currentPoints, 0xFFFFB300, 5f)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicianSettingsSheet(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    currentSongId: String?,
    onClose: () -> Unit,
) {
    val s = uiState.settings
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Musician Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        Text("Notation", style = MaterialTheme.typography.labelMedium)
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
            ) { Text("Nashville Numbers") }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Capo: ${s.capo}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { syncClient.updateSettings { it.copy(capo = (it.capo - 1).coerceIn(0, 7)) } },
                    enabled = s.capo > 0,
                ) { Text("-") }
                OutlinedButton(
                    onClick = { syncClient.updateSettings { it.copy(capo = (it.capo + 1).coerceIn(0, 7)) } },
                    enabled = s.capo < 7,
                ) { Text("+") }
            }
        }

        Text("Accidentals", style = MaterialTheme.typography.labelMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val prefs = listOf(
                AccidentalPreference.AUTO to "Auto",
                AccidentalPreference.FLATS to "Flats (b)",
                AccidentalPreference.SHARPS to "Sharps (#)",
            )
            prefs.forEachIndexed { idx, (pref, label) ->
                SegmentedButton(
                    selected = s.accidentalPreference == pref,
                    onClick = { syncClient.updateSettings { it.copy(accidentalPreference = pref) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, prefs.size),
                ) { Text(label) }
            }
        }

        HorizontalDivider()
        Text("Display", style = MaterialTheme.typography.labelMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
                ChartDisplayMode.CHORDS_AND_LYRICS to "Chords + Lyrics",
                ChartDisplayMode.CHORDS_ONLY to "Chords",
                ChartDisplayMode.LYRICS_ONLY to "Lyrics",
            )
            modes.forEachIndexed { idx, (mode, label) ->
                SegmentedButton(
                    selected = s.displayMode == mode,
                    onClick = { syncClient.updateSettings { it.copy(displayMode = mode) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                ) { Text(label, maxLines = 1) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            syncClient.updateSettings { it.copy(fontSizeSp = 18f) }
                        }
                    )
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Text Size (double-tap to reset)")
                Text("${s.fontSizeSp.roundToInt()} sp")
            }
            Slider(
                value = s.fontSizeSp,
                onValueChange = { newVal ->
                    val snapped = newVal.roundToInt().toFloat()
                    syncClient.updateSettings { it.copy(fontSizeSp = snapped) }
                },
                valueRange = 13f..30f,
                steps = 16,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("2-Column Layout")
            Switch(
                checked = s.twoColumnLayout,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(twoColumnLayout = checked) } },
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
                Text("Reset Column Layout", color = MaterialTheme.colorScheme.error)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Dark Stage Theme")
            Switch(
                checked = s.darkStageTheme,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(darkStageTheme = checked) } },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Show Ink Notes")
            Switch(
                checked = s.showAnnotations,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(showAnnotations = checked) } },
            )
        }

        HorizontalDivider()
        Text("Live Sync", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Skip Songs Without Charts")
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
            Text("Auto-Save Synced Charts")
            Switch(
                checked = s.autoSaveSyncedChartsToLibrary,
                onCheckedChange = { checked -> syncClient.updateSettings { it.copy(autoSaveSyncedChartsToLibrary = checked) } },
            )
        }

        var isPreferredPartDialogOpen by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { isPreferredPartDialogOpen = true }
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Preferred Part")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = s.preferredPartName ?: "Chord Chart (Default)",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        if (isPreferredPartDialogOpen) {
            PreferredPartPickerDialog(
                darkTheme = s.darkStageTheme,
                currentPartName = s.preferredPartName,
                setlistParts = syncClient.availableSetlistPartNames(uiState),
                onSelect = { part ->
                    syncClient.setPreferredPart(part)
                    isPreferredPartDialogOpen = false
                },
                onDismiss = { isPreferredPartDialogOpen = false },
            )
        }

        Text("Auto-Link Flip", style = MaterialTheme.typography.labelMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val leads = listOf(0 to "On Beat 1", 1 to "1 Beat Early", 2 to "2 Beats Early")
            leads.forEachIndexed { idx, (beats, label) ->
                SegmentedButton(
                    selected = s.autoLinkLookaheadBeats == beats,
                    onClick = { syncClient.updateSettings { it.copy(autoLinkLookaheadBeats = beats) } },
                    shape = SegmentedButtonDefaults.itemShape(idx, leads.size),
                ) { Text(label) }
            }
        }

        Button(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text("Done")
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
