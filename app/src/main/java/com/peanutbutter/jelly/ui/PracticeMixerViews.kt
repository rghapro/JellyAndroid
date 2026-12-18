package com.peanutbutter.jelly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peanutbutter.jelly.chartkit.ArrangementSectionRef
import com.peanutbutter.jelly.practice.PracticeAutoMixPreset
import com.peanutbutter.jelly.practice.PracticePlayheadClock
import com.peanutbutter.jelly.practice.PracticeStemMixState
import com.peanutbutter.jelly.practice.PracticeStereoMeter
import com.peanutbutter.jelly.sync.JellySyncClient
import com.peanutbutter.jelly.sync.JellyUiState
import kotlin.math.abs
import kotlin.math.roundToInt

private val PracticeBarBg = Color(0xFF101218)
private val PracticeHeaderBg = Color(0xFF1A1A1A)
private val PracticeRackBg = Color(0xFF121212)
private val PracticeStripBg = Color(0xFF1C1C1C)
private val PracticeMasterBg = Color(0xFF17191C)
private val PracticeBtnBg = Color(0xFF242424)
private val PracticeBtnBorder = Color(0xFF383838)
private val PracticeCyan = Color(0xFF33CCF2)
private val PracticeClickLine = Color(0xFF40BFF2)
private val PracticeAmberSolo = Color(0xFFFAB81F)

@Composable
fun PracticeTransportBar(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
) {
    val engine = syncClient.practiceEngine
    val isPlaying by engine.isPlaying.collectAsState()
    val isLoadingAudio by engine.isLoadingAudio.collectAsState()
    val isLooping by engine.isLoopingSection.collectAsState()
    val duration by engine.duration.collectAsState()
    val songs = uiState.setlist?.songs.orEmpty()
    val hasPrev = uiState.viewedSongIndex > 0
    val hasNext = uiState.viewedSongIndex + 1 < songs.size
    val sections = uiState.currentViewedSong?.sections.orEmpty()

    val isCompactPhone = LocalConfiguration.current.screenWidthDp < 600

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PracticeBarBg),
    ) {
        HorizontalDivider(color = Color(0xFF2E2E2E))
        if (isCompactPhone) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PracticePrevButton(enabled = hasPrev) { syncClient.selectSong(uiState.viewedSongIndex - 1) }
                PracticePlayButton(isPlaying = isPlaying, isLoadingAudio = isLoadingAudio) { engine.togglePlayPause() }
                PracticeNextButton(enabled = hasNext) { syncClient.selectSong(uiState.viewedSongIndex + 1) }
                PracticeLoopButton(isLooping = isLooping) { engine.toggleLoopSection() }
                Spacer(modifier = Modifier.weight(1f))
                PracticeMixerToggleButton(isOpen = uiState.isPracticeMixerOpen) { syncClient.togglePracticeMixer() }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
            ) {
                PracticeTimelineScrubBar(
                    playhead = engine.playhead,
                    duration = duration,
                    sections = sections,
                    onSeek = { engine.seek(it) },
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PracticePrevButton(enabled = hasPrev) { syncClient.selectSong(uiState.viewedSongIndex - 1) }
                PracticePlayButton(isPlaying = isPlaying, isLoadingAudio = isLoadingAudio) { engine.togglePlayPause() }
                PracticeNextButton(enabled = hasNext) { syncClient.selectSong(uiState.viewedSongIndex + 1) }
                PracticeLoopButton(isLooping = isLooping) { engine.toggleLoopSection() }

                Box(modifier = Modifier.weight(1f)) {
                    PracticeTimelineScrubBar(
                        playhead = engine.playhead,
                        duration = duration,
                        sections = sections,
                        onSeek = { engine.seek(it) },
                    )
                }

                PracticeMixerToggleButton(isOpen = uiState.isPracticeMixerOpen) { syncClient.togglePracticeMixer() }
            }
        }
    }
}

@Composable
private fun PracticePrevButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(PracticeBtnBg)
            .border(1.dp, PracticeBtnBorder, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.SkipPrevious,
            contentDescription = "Previous Song",
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PracticePlayButton(isPlaying: Boolean, isLoadingAudio: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isPlaying) JellyTheme.pbGreen else JellyTheme.pbBlue)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoadingAudio) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun PracticeNextButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(PracticeBtnBg)
            .border(1.dp, PracticeBtnBorder, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.SkipNext,
            contentDescription = "Next Song",
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PracticeLoopButton(isLooping: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isLooping) JellyTheme.pbAmber.copy(alpha = 0.20f) else PracticeBtnBg)
            .border(
                1.dp,
                if (isLooping) JellyTheme.pbAmber.copy(alpha = 0.65f) else PracticeBtnBorder,
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            Icons.Default.Repeat,
            contentDescription = "Loop",
            tint = if (isLooping) JellyTheme.pbAmberText else Color.White,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "Loop",
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            color = if (isLooping) JellyTheme.pbAmberText else Color.White,
        )
    }
}

@Composable
private fun PracticeMixerToggleButton(isOpen: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isOpen) JellyTheme.pbBlue.copy(alpha = 0.22f) else PracticeBtnBg)
            .border(
                1.dp,
                if (isOpen) JellyTheme.pbBlue.copy(alpha = 0.70f) else PracticeBtnBorder,
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Default.Tune,
            contentDescription = "Mixer",
            tint = if (isOpen) JellyTheme.pbBlue else Color.White,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "Mixer",
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            color = if (isOpen) JellyTheme.pbBlue else Color.White,
        )
        Icon(
            imageVector = if (isOpen) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
            contentDescription = null,
            tint = if (isOpen) JellyTheme.pbBlue else Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun PracticeTimelineScrubBar(
    playhead: PracticePlayheadClock,
    duration: Double,
    sections: List<ArrangementSectionRef>,
    onSeek: (Double) -> Unit,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val safeDuration = duration.coerceAtLeast(1.0)
    val displayedTime = dragFraction?.let { it * safeDuration } ?: playhead.currentTime.coerceIn(0.0, safeDuration)
    val fraction = (displayedTime / safeDuration).toFloat().coerceIn(0f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = formatTimeMmSs(displayedTime),
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.65f),
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        if (size.width <= 0) return@detectTapGestures
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek(frac * safeDuration)
                    }
                }
                .pointerInput(safeDuration) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (size.width <= 0) return@detectDragGestures
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDrag = { change, _ ->
                            if (size.width <= 0) return@detectDragGestures
                            change.consume()
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            dragFraction?.let { onSeek(it * safeDuration) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.width <= 1f) return@Canvas
                val trackH = 6.dp.toPx()
                val cy = size.height / 2f
                drawRoundRect(
                    color = Color(0xFF292929),
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
                for (i in 1 until sections.size) {
                    val st = sections[i].startTime ?: continue
                    val x = ((st / safeDuration).toFloat().coerceIn(0f, 1f)) * size.width
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(x, cy - 4.dp.toPx()),
                        end = Offset(x, cy + 4.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
                val fillW = size.width * fraction
                drawRoundRect(
                    color = JellyTheme.pbBlue,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
                val thumbR = minOf(7.dp.toPx(), size.width / 2f)
                val maxThumbX = maxOf(thumbR, size.width - thumbR)
                drawCircle(
                    color = Color.White,
                    radius = thumbR,
                    center = Offset(fillW.coerceIn(thumbR, maxThumbX), cy),
                )
            }
        }

        Text(
            text = formatTimeMmSs(safeDuration),
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.65f),
        )
    }
}

@Composable
fun PracticeMixerDrawer(
    syncClient: JellySyncClient,
    onClose: () -> Unit,
) {
    val engine = syncClient.practiceEngine
    val stems by engine.stems.collectAsState()
    val mixState by engine.mixState.collectAsState()
    val cfg = LocalConfiguration.current
    // 20% smaller than previous ~560dp/480dp sizing while staying spacious for fader travel
    val drawerHeight = if (cfg.screenWidthDp >= 720) {
        minOf(448, (cfg.screenHeightDp * 0.46f).roundToInt()).coerceAtLeast(368).dp
    } else {
        (cfg.screenHeightDp * 0.44f).roundToInt().coerceIn(288, 384).dp
    }

    var showAutoMixMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    val speedOptions = remember { listOf(0.5, 0.65, 0.75, 0.85, 0.9, 1.0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(drawerHeight)
            .background(Color(0xFF141414)),
    ) {
        HorizontalDivider(color = Color(0xFF333333))

        // Drawer Header (matches iPad: handle pill + stem count on left; Speed, Auto-Mix, Hide on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(PracticeHeaderBg)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF5C5C5C)),
                )
                Text(
                    text = "PRACTICE MIXER — ${stems.size} STEMS",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    color = Color(0xFF999999),
                )
            }

            Spacer(Modifier.weight(1f))

            // Playback Speed Selector (0.5x – 1.0x)
            val isModifiedSpeed = abs(mixState.playbackSpeed - 1.0) > 0.01
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (isModifiedSpeed) JellyTheme.pbAmber.copy(alpha = 0.16f) else Color(0xFF292929))
                        .border(
                            1.dp,
                            if (isModifiedSpeed) JellyTheme.pbAmber.copy(alpha = 0.65f) else Color(0xFF3D3D3D),
                            RoundedCornerShape(5.dp),
                        )
                        .clickable { showSpeedMenu = true }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Speed: ${formatSpeedLabel(mixState.playbackSpeed)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isModifiedSpeed) JellyTheme.pbAmberText else Color(0xFFD9D9D9),
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = if (isModifiedSpeed) JellyTheme.pbAmberText else Color(0xFFD9D9D9),
                        modifier = Modifier.size(16.dp),
                    )
                }
                DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                    for (sp in speedOptions) {
                        DropdownMenuItem(
                            text = { Text(formatSpeedLabel(sp)) },
                            trailingIcon = {
                                if (abs(mixState.playbackSpeed - sp) < 0.01) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            },
                            onClick = {
                                showSpeedMenu = false
                                engine.setPlaybackSpeed(sp)
                            },
                        )
                    }
                }
            }

            // Auto-Mix Preset Selector
            val isCustom = mixState.autoMixPreset == PracticeAutoMixPreset.CUSTOM
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF292929))
                        .border(
                            1.dp,
                            if (isCustom) Color(0xFF3D3D3D) else JellyTheme.pbBlue.copy(alpha = 0.70f),
                            RoundedCornerShape(5.dp),
                        )
                        .clickable { showAutoMixMenu = true }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Auto-Mix: ${mixState.autoMixPreset.displayName}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isCustom) Color(0xFFD9D9D9) else Color(0xFF94C4FC),
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = if (isCustom) Color(0xFFD9D9D9) else Color(0xFF94C4FC),
                        modifier = Modifier.size(16.dp),
                    )
                }
                DropdownMenu(expanded = showAutoMixMenu, onDismissRequest = { showAutoMixMenu = false }) {
                    for (preset in PracticeAutoMixPreset.selectablePresets) {
                        DropdownMenuItem(
                            text = { Text(preset.displayName) },
                            trailingIcon = {
                                if (mixState.autoMixPreset == preset) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            },
                            onClick = {
                                showAutoMixMenu = false
                                engine.applyAutoMix(preset)
                            },
                        )
                    }
                }
            }

            // Hide button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF292929))
                    .border(1.dp, Color(0xFF3D3D3D), RoundedCornerShape(5.dp))
                    .clickable { onClose() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "Hide",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD1D1D1),
                )
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Hide Mixer", tint = Color(0xFFD1D1D1), modifier = Modifier.size(15.dp))
            }
        }

        HorizontalDivider(color = Color(0xFF292929))

        // Mixer Rack: Scrollable Stems + Pinned Master Right
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(PracticeRackBg)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (stem in stems) {
                    val stemState = mixState.stemsById[stem.id] ?: PracticeStemMixState(
                        volume = stem.descriptor.defaultVolume,
                        pan = stem.descriptor.defaultPan,
                    )
                    val dimmed = engine.isStemEffectivelyDimmed(stem.id)
                    PracticeChannelStrip(
                        name = stem.descriptor.displayName,
                        isClick = stem.descriptor.isClick,
                        isSoloSafe = stem.descriptor.isClick || stem.descriptor.isGuide,
                        defaultVolume = stem.descriptor.defaultVolume,
                        state = stemState,
                        isDimmed = dimmed,
                        meter = stem.meter,
                        onToggleSolo = { engine.toggleStemSolo(stem.id) },
                        onToggleMute = { engine.toggleStemMute(stem.id) },
                        onPanChange = { pan, commit -> engine.setStemPan(stem.id, pan, commit) },
                        onVolumeChange = { vol, commit -> engine.setStemVolume(stem.id, vol, commit) },
                    )
                }
            }

            VerticalDivider(color = Color(0xFF2E2E2E))

            PracticeMasterStrip(
                masterVolume = mixState.masterVolume,
                meter = engine.masterMeter,
                onVolumeChange = { vol -> engine.setMasterVolume(vol) },
            )
        }
    }
}

@Composable
private fun PracticeChannelStrip(
    name: String,
    isClick: Boolean,
    isSoloSafe: Boolean,
    defaultVolume: Float,
    state: PracticeStemMixState,
    isDimmed: Boolean,
    meter: PracticeStereoMeter,
    onToggleSolo: () -> Unit,
    onToggleMute: () -> Unit,
    onPanChange: (Float, Boolean) -> Unit,
    onVolumeChange: (Float, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(74.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(PracticeStripBg)
            .border(1.dp, Color(0xFF2B2B2B), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Circular 'S' Solo Button (amber solo-safe ring on Click & Guide; tap track name at bottom to Mute)
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (state.isSoloed) PracticeAmberSolo else Color(0xFF2E2E2E))
                .then(
                    if (isSoloSafe) {
                        Modifier.border(2.dp, PracticeAmberSolo, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .clickable { onToggleSolo() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "S",
                style = TextStyle(
                    fontSize = 11.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Black,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    ),
                ),
                color = when {
                    state.isSoloed -> Color.Black
                    isSoloSafe -> PracticeAmberSolo
                    else -> Color(0xFF999999)
                },
            )
        }

        // 2. Horizontal Pan Balance Bar (matches iPad)
        PracticePanBalanceBar(
            pan = state.pan,
            onPanChange = onPanChange,
        )

        // 3. Fader Slot with 6 Console dB Ticks, Flanking Stereo VU Meters & Sculpted Cap
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            PracticeFaderWithMeters(
                value = state.volume,
                defaultValue = defaultVolume,
                meter = meter,
                isDimmed = isDimmed,
                isClick = isClick,
                isMaster = false,
                onValueChange = onVolumeChange,
            )
        }

        // 4. Track Name at Bottom (Tap to Mute / Unmute — grayed out when muted, NO strikethrough)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .clickable { onToggleMute() }
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDimmed) Color(0xFF616161) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PracticeMasterStrip(
    masterVolume: Float,
    meter: PracticeStereoMeter,
    onVolumeChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(4.dp))
            .background(PracticeMasterBg)
            .padding(top = 8.dp, bottom = 14.dp, start = 4.dp, end = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            PracticeFaderWithMeters(
                value = masterVolume,
                defaultValue = 0.80f,
                meter = meter,
                isDimmed = false,
                isClick = false,
                isMaster = true,
                onValueChange = { v, _ -> onVolumeChange(v) },
            )
        }

        Text(
            text = "Master",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFD9D9D9),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PracticePanBalanceBar(
    pan: Float,
    onPanChange: (Float, Boolean) -> Unit,
) {
    val controlWidthDp = 54.dp
    val controlHeightDp = 16.dp
    val density = LocalDensity.current
    val controlWidthPx = with(density) { controlWidthDp.toPx() }
    val clamped = pan.coerceIn(-1f, 1f)
    val isCentered = abs(clamped) < 0.05f
    val panText = when {
        isCentered -> "C"
        clamped < 0f -> "L${(abs(clamped) * 100f).toInt()}"
        else -> "R${(clamped * 100f).toInt()}"
    }

    var dragStartPan by remember { mutableFloatStateOf(clamped) }
    var totalDragX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .width(controlWidthDp)
            .height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onPanChange(0f, true) },
                )
            }
            .pointerInput(controlWidthPx) {
                detectDragGestures(
                    onDragStart = {
                        dragStartPan = pan.coerceIn(-1f, 1f)
                        totalDragX = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        totalDragX += dragAmount.x
                        var next = dragStartPan + (totalDragX / (controlWidthPx * 0.65f))
                        if (abs(next) < 0.06f) next = 0f
                        onPanChange(next.coerceIn(-1f, 1f), false)
                    },
                    onDragEnd = {
                        var next = dragStartPan + (totalDragX / (controlWidthPx * 0.65f))
                        if (abs(next) < 0.06f) next = 0f
                        onPanChange(next.coerceIn(-1f, 1f), true)
                    },
                    onDragCancel = {
                        var next = dragStartPan + (totalDragX / (controlWidthPx * 0.65f))
                        if (abs(next) < 0.06f) next = 0f
                        onPanChange(next.coerceIn(-1f, 1f), true)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = controlWidthDp, height = controlHeightDp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF1F1F1F))
                .border(
                    width = if (isCentered) 0.8.dp else 1.dp,
                    color = if (isCentered) Color(0xFF383838) else PracticeCyan.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(3.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Center tick
                drawLine(
                    color = Color(0xFF595959),
                    start = Offset(size.width / 2f, 1.dp.toPx()),
                    end = Offset(size.width / 2f, size.height - 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
                // Thumb
                val thumbW = 6.dp.toPx()
                val thumbX = ((clamped + 1f) / 2f) * (size.width - thumbW)
                drawRoundRect(
                    color = if (isCentered) Color(0xFFD9D9D9) else PracticeCyan,
                    topLeft = Offset(thumbX, 1.dp.toPx()),
                    size = Size(thumbW, size.height - 2.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                )
            }
            Text(
                text = panText,
                style = TextStyle(
                    fontSize = 8.sp,
                    lineHeight = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    ),
                ),
                color = Color.White.copy(alpha = 0.88f),
            )
        }
    }
}

@Composable
private fun PracticeFaderWithMeters(
    value: Float,
    defaultValue: Float,
    meter: PracticeStereoMeter,
    isDimmed: Boolean,
    isClick: Boolean,
    isMaster: Boolean,
    onValueChange: (Float, Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val capHeightDp = 34.dp
    val capWidthDp = 42.dp
    val capHeightPx = with(density) { capHeightDp.toPx() }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val totalHeightPx = with(density) { maxHeight.toPx() }
        val usableTravelPx = (totalHeightPx - capHeightPx).coerceAtLeast(1f)
        val clampedVal = value.coerceIn(0f, 1f)
        val capTopPx = usableTravelPx * (1f - clampedVal)

        var isDraggingCap by remember { mutableStateOf(false) }
        var dragValue by remember(clampedVal) { mutableFloatStateOf(clampedVal) }

        Box(
            modifier = Modifier
                .width(capWidthDp + 18.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Center groove + 6 console dB tick marks (0 dB at 0.80, idx == 1)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                drawRect(
                    color = Color(0xFF0F0F0F),
                    topLeft = Offset(cx - 1.5.dp.toPx(), 0f),
                    size = Size(3.dp.toPx(), size.height),
                )

                val topPad = capHeightPx / 2f
                val botPad = size.height - capHeightPx / 2f
                val span = (botPad - topPad).coerceAtLeast(1f)
                for (idx in 0 until 6) {
                    val y = topPad + span * (idx / 5f)
                    val isUnity = idx == 1
                    val tickW = if (isUnity) 9.dp.toPx() else 6.dp.toPx()
                    val strokeW = if (isUnity) 1.5.dp.toPx() else 1.dp.toPx()
                    val alpha = if (isUnity) 0.45f else 0.16f
                    drawLine(
                        color = Color.White.copy(alpha = alpha),
                        start = Offset(4.dp.toPx(), y),
                        end = Offset(4.dp.toPx() + tickW, y),
                        strokeWidth = strokeW,
                    )
                    drawLine(
                        color = Color.White.copy(alpha = alpha),
                        start = Offset(size.width - 4.dp.toPx() - tickW, y),
                        end = Offset(size.width - 4.dp.toPx(), y),
                        strokeWidth = strokeW,
                    )
                }
            }

            // Flanking Stereo VU Meters
            Row(
                modifier = Modifier
                    .width(capWidthDp + 10.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PracticeVuMeterBar(
                    levelProvider = { if (isDimmed) 0f else meter.left },
                    modifier = Modifier
                        .width(3.5.dp)
                        .fillMaxHeight(),
                )
                PracticeVuMeterBar(
                    levelProvider = { if (isDimmed) 0f else meter.right },
                    modifier = Modifier
                        .width(3.5.dp)
                        .fillMaxHeight(),
                )
            }

            // Sculpted Fader Cap (42x34dp) — ONLY draggable by the cap, double-tap resets to default
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, (capTopPx - 4.dp.toPx()).roundToInt()) }
                    .size(width = capWidthDp + 8.dp, height = capHeightDp + 8.dp)
                    .pointerInput(defaultValue) {
                        detectTapGestures(
                            onDoubleTap = { onValueChange(defaultValue, true) },
                        )
                    }
                    .pointerInput(usableTravelPx) {
                        detectDragGestures(
                            onDragStart = {
                                isDraggingCap = true
                                dragValue = clampedVal
                            },
                            onDrag = { change, dragAmount ->
                                if (!isDraggingCap) return@detectDragGestures
                                change.consume()
                                val delta = -dragAmount.y / usableTravelPx
                                dragValue = (dragValue + delta).coerceIn(0f, 1f)
                                onValueChange(dragValue, false)
                            },
                            onDragEnd = {
                                if (isDraggingCap) {
                                    onValueChange(dragValue, true)
                                    isDraggingCap = false
                                }
                            },
                            onDragCancel = {
                                if (isDraggingCap) {
                                    onValueChange(dragValue, true)
                                    isDraggingCap = false
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = capWidthDp, height = capHeightDp)
                        .shadow(4.dp, RoundedCornerShape(3.dp))
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.verticalGradient(
                                if (isMaster) {
                                    listOf(Color(0xFF5C5C5C), Color(0xFF383838), Color(0xFF262626))
                                } else {
                                    listOf(Color(0xFF525252), Color(0xFF333333), Color(0xFF242424))
                                }
                            )
                        )
                        .border(
                            0.7.dp,
                            if (isMaster) Color(0xFF6B6B6B) else Color(0xFF616161),
                            RoundedCornerShape(3.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 3.dp)
                            .height(2.dp)
                            .background(
                                (if (isClick && !isMaster) PracticeClickLine else Color.White)
                                    .copy(alpha = if (isDimmed) 0.35f else 1.0f)
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun PracticeVuMeterBar(
    levelProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(1.5.dp))
            .background(Color(0xFF141414)),
    ) {
        val level = levelProvider().coerceIn(0f, 1f)
        if (level <= 0.002f) return@Canvas
        val fillH = size.height * level
        val topY = size.height - fillH
        val brush = Brush.verticalGradient(
            0.0f to Color(0xFFF24026),
            0.25f to Color(0xFFF2D926),
            1.0f to Color(0xFF26D959),
        )
        drawRect(
            brush = brush,
            topLeft = Offset(0f, topY),
            size = Size(size.width, fillH),
        )
    }
}

private fun formatSpeedLabel(speed: Double): String {
    if (abs(speed - 1.0) < 0.01) return "1.0x"
    val tenths = (speed * 10.0).roundToInt()
    return if (abs(tenths - speed * 10.0) < 0.01) {
        String.format("%.1fx", speed)
    } else {
        String.format("%.2fx", speed)
    }
}

private fun formatTimeMmSs(seconds: Double): String {
    val total = seconds.coerceAtLeast(0.0).toInt()
    val m = total / 60
    val s = total % 60
    return "$m:${s.toString().padStart(2, '0')}"
}
