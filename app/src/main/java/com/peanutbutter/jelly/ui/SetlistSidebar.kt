package com.peanutbutter.jelly.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peanutbutter.jelly.sync.CloudFolderSyncManager
import com.peanutbutter.jelly.sync.JellyCloudSetlistIndexEntry
import com.peanutbutter.jelly.sync.JellyConnectionState
import com.peanutbutter.jelly.practice.PracticeDownloadState
import com.peanutbutter.jelly.sync.JellySyncClient
import com.peanutbutter.jelly.sync.JellyUiState
import com.peanutbutter.jelly.sync.LibrarySongEntry
import com.peanutbutter.jelly.sync.LocalSetlist
import com.peanutbutter.jelly.sync.LocalSetlistItem
import com.peanutbutter.jelly.sync.StageSource
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SidebarTab(val label: String) {
    LIVE("Live"),
    SETS("Sets"),
    LIBRARY("Library"),
}

private enum class SetlistTimeFilter {
    UPCOMING,
    PAST,
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SetlistSidebar(
    syncClient: JellySyncClient,
    uiState: JellyUiState,
    onOpenConnect: () -> Unit,
    onImportOffline: () -> Unit,
    onLinkCloudFolder: () -> Unit = {},
    onSongSelected: () -> Unit = {},
) {
    var selectedTab by remember { mutableStateOf(SidebarTab.LIVE) }
    var setlistTimeFilter by remember { mutableStateOf(SetlistTimeFilter.UPCOMING) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var isCreatingNewSet by remember { mutableStateOf(false) }
    var pendingSongForNewSet by remember { mutableStateOf<LibrarySongEntry?>(null) }
    var editingSetlist by remember { mutableStateOf<LocalSetlist?>(null) }
    var isClearCacheConfirmOpen by remember { mutableStateOf(false) }
    var isGDriveLinkDialogOpen by remember { mutableStateOf(false) }
    var gdriveLinkInput by remember { mutableStateOf("") }
    var gdriveLinkError by remember { mutableStateOf<String?>(null) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val librarySongs by syncClient.libraryStore.songs.collectAsState()
    val customSetlists by syncClient.libraryStore.setlists.collectAsState()
    val practiceSetIds by syncClient.practiceStore.availableSetlistIds.collectAsState()
    val cloudLinked by syncClient.cloudSync.isLinked.collectAsState()
    val cloudFolderName by syncClient.cloudSync.folderName.collectAsState()
    val isGoogleDriveLinked by syncClient.cloudSync.isGoogleDriveLinked.collectAsState()
    val googleDriveJoinUrl by syncClient.cloudSync.googleDriveJoinUrl.collectAsState()
    val cloudSetlists by syncClient.cloudSync.cloudSetlists.collectAsState()
    val cloudPracticeBundles by syncClient.cloudSync.cloudPracticeBundles.collectAsState()
    val downloadingPracticeId by syncClient.cloudSync.downloadingPracticeId.collectAsState()
    val practiceDownloadProgress by syncClient.cloudSync.practiceDownloadProgress.collectAsState()
    val cloudSyncing by syncClient.cloudSync.isSyncing.collectAsState()
    val cloudError by syncClient.cloudSync.lastError.collectAsState()
    val scope = rememberCoroutineScope()

    val theme = uiState.settings.stageTheme
    val statusColor = when (uiState.connectionState) {
        is JellyConnectionState.Connected -> JellyTheme.pbGreen
        is JellyConnectionState.Connecting -> JellyTheme.pbAmber
        is JellyConnectionState.AuthRequired -> Color(0xFFFFEB3B)
        is JellyConnectionState.Error -> JellyTheme.pbRed
        is JellyConnectionState.Disconnected -> Color.Gray
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JellyTheme.sidebarBackground(theme))
            .padding(12.dp),
    ) {
        Text(
            text = "Jelly",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            SidebarTab.entries.forEachIndexed { idx, tab ->
                SegmentedButton(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(idx, SidebarTab.entries.size),
                ) {
                    Text(tab.label, maxLines = 1, fontSize = 12.sp)
                }
            }
        }

        statusBanner?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(JellyTheme.pbBlue.copy(alpha = 0.2f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(msg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    "OK",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = JellyTheme.pbBlue,
                    modifier = Modifier.clickable { statusBanner = null },
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        when (selectedTab) {
            SidebarTab.LIVE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenConnect)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.connectionState.statusLabel,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Tap to connect or switch host",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = "Connect",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }

                if (uiState.connectionState.isConnecting) {
                    TextButton(
                        onClick = { syncClient.disconnect(clearReconnect = true) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, tint = Color(0xFFF44336))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Reconnecting", color = Color(0xFFF44336), fontWeight = FontWeight.SemiBold)
                    }
                } else if (!uiState.connectionState.isConnected && syncClient.canReconnectLastHost) {
                    TextButton(
                        onClick = { syncClient.reconnectLastHost() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF29B6F6))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Reconnect to ${syncClient.lastKnownHostLabel}",
                            color = Color(0xFF29B6F6),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (uiState.connectionState.isConnected) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Follow Live", fontSize = 14.sp)
                        Switch(
                            checked = uiState.isFollowingLive,
                            onCheckedChange = { syncClient.setFollowingLive(it) },
                        )
                    }
                    if (!uiState.isFollowingLive || uiState.stageSource != StageSource.Live) {
                        TextButton(
                            onClick = { syncClient.returnToLive() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFF29B6F6))
                            Spacer(Modifier.width(6.dp))
                            Text("Return to Live Song", color = Color(0xFF29B6F6))
                        }
                    }
                }

                val liveSet = uiState.liveSessionSetlist ?: uiState.setlist
                if (liveSet != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Skip Songs Without Charts", fontSize = 13.sp)
                        Switch(
                            checked = uiState.settings.skipSongsWithoutCharts,
                            onCheckedChange = { checked ->
                                syncClient.updateSettings { it.copy(skipSongsWithoutCharts = checked) }
                            },
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                val displayedSet = uiState.liveSessionSetlist ?: uiState.setlist
                if (displayedSet != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = displayedSet.setlistName.uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (uiState.stageSource == StageSource.Live) {
                            IconButton(
                                onClick = {
                                    val saved = syncClient.saveCurrentLiveSetToLibrary()
                                    statusBanner = if (saved != null) "Saved \"${saved.name}\" to Sets" else "Nothing to save"
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = "Save Set to Library", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    val visibleEntries = displayedSet.songs.withIndex().filter { !it.value.skipInCharts }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(visibleEntries, key = { _, entry -> "${entry.index}_${entry.value.songId}" }) { displayIdx, entry ->
                            val idx = entry.index
                            val song = entry.value
                            val isViewed = uiState.stageSource == StageSource.Live && idx == uiState.viewedSongIndex
                            val isSkipped = syncClient.isSongSkipped(song, uiState)
                            val isLocallySkipped = song.songId in uiState.settings.locallySkippedSongIds
                            var menuExpanded by remember { mutableStateOf(false) }

                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isViewed) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                            else Color.Transparent
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (uiState.stageSource != StageSource.Live) {
                                                    syncClient.returnToLive()
                                                }
                                                syncClient.selectSong(idx)
                                                onSongSelected()
                                            },
                                            onLongClick = { menuExpanded = true },
                                        )
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${displayIdx + 1}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        modifier = Modifier.width(22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            fontWeight = if (isViewed) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSkipped) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                "Key ${song.effectiveKey}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            )
                                            Text(
                                                "•",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            )
                                            Text(
                                                "${JellySyncClient.formatBPM(song.bpm)} BPM",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            )
                                            if (!syncClient.songHasChart(song, uiState)) {
                                                Text(
                                                    "• No Chart",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFFFF9800),
                                                )
                                            }
                                        }
                                    }
                                    if (uiState.connectionState.isConnected && uiState.stageSource == StageSource.Live && idx == uiState.liveSongIndex) {
                                        Icon(
                                            imageVector = Icons.Default.PlayCircle,
                                            contentDescription = "Live",
                                            tint = Color(0xFF29B6F6),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (isLocallySkipped) "Include in Auto-Follow" else "Skip in Auto-Follow")
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            syncClient.toggleLocalSkip(song.songId)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save Song to Library") },
                                        onClick = {
                                            menuExpanded = false
                                            val saved = syncClient.saveSongToLibrary(song)
                                            statusBanner = if (saved != null) "Saved \"${saved.title}\"" else "No chart to save"
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.connectionState.isConnected && uiState.stageSource == StageSource.Live) {
                        Spacer(Modifier.height(4.dp))
                        val dlState = uiState.practiceDownloadState
                        OutlinedButton(
                            onClick = { syncClient.downloadCurrentLiveSetForPractice() },
                            enabled = !dlState.isActive,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (dlState.isActive) "Preparing Practice…" else "Download Set for Practice", fontSize = 12.sp)
                        }
                        when (dlState) {
                            is PracticeDownloadState.Preparing -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                Text(dlState.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                            is PracticeDownloadState.Downloading -> {
                                LinearProgressIndicator(progress = { dlState.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                Text(dlState.detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                            is PracticeDownloadState.Completed -> {
                                Text(dlState.message, fontSize = 11.sp, color = JellyTheme.pbGreen)
                            }
                            is PracticeDownloadState.Failed -> {
                                Text(dlState.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                            }
                            PracticeDownloadState.Idle -> {}
                        }
                    }

                    if (uiState.liveSessionSetlist != null) {
                        TextButton(
                            onClick = { isClearCacheConfirmOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Clear Cached Live Charts", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "No setlist loaded yet. Connect to PeanutButter or import a .jellyset / ChordPro file.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        )
                        OutlinedButton(
                            onClick = onImportOffline,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Import Charts / .jellyset")
                        }
                        OutlinedButton(
                            onClick = { syncClient.loadDemoChart() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Load Demo Chart")
                        }
                    }
                }
            }

            SidebarTab.SETS -> {
                val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
                val cloudEffectiveMillis = remember(cloudSetlists) {
                    cloudSetlists.associate { entry ->
                        entry.setlistId to CloudFolderSyncManager.effectiveSetlistDateMillis(
                            scheduledDateIso = entry.scheduledDate,
                            setlistName = entry.setlistName,
                            fallbackMillis = CloudFolderSyncManager.parseIsoDateMillis(entry.updatedAt) ?: System.currentTimeMillis(),
                        )
                    }
                }
                val localEffectiveMillis = remember(customSetlists) {
                    customSetlists.associate { setlist ->
                        setlist.id to (setlist.scheduledDateMs ?: CloudFolderSyncManager.effectiveSetlistDateMillis(
                            scheduledDateIso = null,
                            setlistName = setlist.name,
                            fallbackMillis = setlist.updatedAtMs,
                        ))
                    }
                }
                val upcomingCloud = remember(cloudSetlists, cloudEffectiveMillis) {
                    cloudSetlists.filter { CloudFolderSyncManager.isUpcoming(cloudEffectiveMillis[it.setlistId] ?: 0L) }
                        .sortedBy { cloudEffectiveMillis[it.setlistId] ?: 0L }
                }
                val pastCloud = remember(cloudSetlists, cloudEffectiveMillis) {
                    cloudSetlists.filter { !CloudFolderSyncManager.isUpcoming(cloudEffectiveMillis[it.setlistId] ?: 0L) }
                        .sortedByDescending { cloudEffectiveMillis[it.setlistId] ?: 0L }
                }
                val upcomingLocal = remember(customSetlists, localEffectiveMillis) {
                    customSetlists.filter { CloudFolderSyncManager.isUpcoming(localEffectiveMillis[it.id] ?: 0L) }
                        .sortedBy { localEffectiveMillis[it.id] ?: 0L }
                }
                val pastLocal = remember(customSetlists, localEffectiveMillis) {
                    customSetlists.filter { !CloudFolderSyncManager.isUpcoming(localEffectiveMillis[it.id] ?: 0L) }
                        .sortedByDescending { localEffectiveMillis[it.id] ?: 0L }
                }
                val upcomingTotal = upcomingCloud.size + upcomingLocal.size
                val pastTotal = pastCloud.size + pastLocal.size
                val displayedCloud = if (setlistTimeFilter == SetlistTimeFilter.UPCOMING) upcomingCloud else pastCloud
                val displayedLocal = if (setlistTimeFilter == SetlistTimeFilter.UPCOMING) upcomingLocal else pastLocal

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                        ) {
                            SegmentedButton(
                                selected = setlistTimeFilter == SetlistTimeFilter.UPCOMING,
                                onClick = { setlistTimeFilter = SetlistTimeFilter.UPCOMING },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            ) {
                                Text("Upcoming ($upcomingTotal)", fontSize = 12.sp, maxLines = 1)
                            }
                            SegmentedButton(
                                selected = setlistTimeFilter == SetlistTimeFilter.PAST,
                                onClick = { setlistTimeFilter = SetlistTimeFilter.PAST },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            ) {
                                Text("Past ($pastTotal)", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                    item {
                        Text(
                            "CLOUD SETS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    }
                    item {
                        if (!cloudLinked) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        gdriveLinkError = null
                                        isGDriveLinkDialogOpen = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.Link, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Link Google Drive Folder")
                                }
                                OutlinedButton(
                                    onClick = onLinkCloudFolder,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Link Cloud / Local Folder")
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                    .padding(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.Cloud, contentDescription = null, tint = Color(0xFF29B6F6), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = cloudFolderName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isGoogleDriveLinked && googleDriveJoinUrl != null) {
                                        IconButton(
                                            onClick = {
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, googleDriveJoinUrl)
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, "Share Jelly Join Link"))
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = "Share Join Link", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = { scope.launch { syncClient.cloudSync.syncNow(forceRefresh = true) } },
                                        enabled = !cloudSyncing,
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Sync", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { syncClient.cloudSync.unlinkFolder() },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Default.CloudOff, contentDescription = "Unlink", modifier = Modifier.size(16.dp))
                                    }
                                }
                                cloudError?.let { err ->
                                    Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    if (cloudLinked && displayedCloud.isNotEmpty()) {
                        items(displayedCloud, key = { "cloud_${it.setlistId}" }) { entry ->
                            val matchingPractice = remember(entry, cloudPracticeBundles) {
                                syncClient.cloudSync.matchingPracticeBundle(entry)
                            }
                            val hasPractice = entry.setlistId in practiceSetIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        syncClient.openCloudSetlist(entry)
                                        onSongSelected()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Cloud, contentDescription = null, tint = Color(0xFF29B6F6), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            entry.setlistName,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (hasPractice) {
                                            Text(
                                                "PRACTICE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF40D9FF),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(Color(0xFF40D9FF).copy(alpha = 0.16f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    val effDateStr = dateFmt.format(Date(cloudEffectiveMillis[entry.setlistId] ?: System.currentTimeMillis()))
                                    val sub = if (entry.songCount > 0) "$effDateStr • ${entry.songCount} songs" else effDateStr
                                    Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                }
                                if (matchingPractice != null && !hasPractice) {
                                    Spacer(Modifier.width(6.dp))
                                    if (downloadingPracticeId == matchingPractice.id) {
                                        val pct = ((practiceDownloadProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                                        Text(
                                            "$pct%",
                                            fontSize = 11.sp,
                                            color = Color(0xFF40D9FF),
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    } else {
                                        val sizeLabel = matchingPractice.sizeBytes?.takeIf { it > 0L }?.let {
                                            "${(it / (1024.0 * 1024.0)).toInt().coerceAtLeast(1)} MB"
                                        } ?: "Stems"
                                        TextButton(
                                            enabled = downloadingPracticeId == null,
                                            onClick = {
                                                scope.launch {
                                                    runCatching {
                                                        syncClient.cloudSync.downloadCloudPracticeBundle(matchingPractice) { stream ->
                                                            syncClient.importPracticeArchiveStream(stream)
                                                        }
                                                    }.onSuccess {
                                                        statusBanner = "Downloaded \"${matchingPractice.displayName}\" stems"
                                                    }.onFailure { err ->
                                                        statusBanner = err.localizedMessage ?: "Practice download failed"
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = "Download Stems", modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(sizeLabel, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (cloudLinked && cloudPracticeBundles.isNotEmpty()) {
                        val matchedIds = cloudSetlists.mapNotNull { syncClient.cloudSync.matchingPracticeBundle(it)?.id }.toSet()
                        val unmatched = cloudPracticeBundles.filter { it.id !in matchedIds }
                        if (unmatched.isNotEmpty()) {
                            items(unmatched, key = { "practice_${it.id}" }) { bundle ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF40D9FF), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bundle.displayName, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val sizeLabel = bundle.sizeBytes?.takeIf { it > 0L }?.let {
                                            "Practice Stems • ${(it / (1024.0 * 1024.0)).toInt().coerceAtLeast(1)} MB"
                                        } ?: "Practice Stems"
                                        Text(sizeLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                    }
                                    if (downloadingPracticeId == bundle.id) {
                                        val pct = ((practiceDownloadProgress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                                        Text("$pct%", fontSize = 11.sp, color = Color(0xFF40D9FF), fontWeight = FontWeight.SemiBold)
                                    } else {
                                        TextButton(
                                            enabled = downloadingPracticeId == null,
                                            onClick = {
                                                scope.launch {
                                                    runCatching {
                                                        syncClient.cloudSync.downloadCloudPracticeBundle(bundle) { stream ->
                                                            syncClient.importPracticeArchiveStream(stream)
                                                        }
                                                    }.onSuccess {
                                                        statusBanner = "Downloaded \"${bundle.displayName}\" stems"
                                                    }.onFailure { err ->
                                                        statusBanner = err.localizedMessage ?: "Practice download failed"
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = "Download Stems", modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Stems", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            "LOCAL SETS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    }

                    if (displayedLocal.isEmpty()) {
                        item {
                            Text(
                                text = if (customSetlists.isEmpty()) {
                                    "No local sets yet. Tap New Set or import a .jellyset."
                                } else {
                                    "No ${if (setlistTimeFilter == SetlistTimeFilter.UPCOMING) "upcoming" else "past"} local sets."
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                    } else {
                        items(displayedLocal, key = { it.id }) { setlist ->
                            val isActive = (uiState.stageSource as? StageSource.LocalSet)?.id == setlist.id
                            val hasPractice = setlist.id in practiceSetIds
                            val practiceManifest = remember(setlist.id, hasPractice) {
                                if (hasPractice) syncClient.practiceStore.manifest(setlist.id) else null
                            }
                            val diskLabel = remember(setlist.id, hasPractice) {
                                if (hasPractice) syncClient.practiceStore.formattedDiskUsage(setlist.id) else null
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                                        .clickable {
                                            syncClient.openLocalSetlist(setlist)
                                            onSongSelected()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = setlist.name,
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (hasPractice) {
                                                Text(
                                                    text = "PRACTICE",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = Color(0xFF32C5FF),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0xFF32C5FF).copy(alpha = 0.16f))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (diskLabel != null) "${setlist.items.size} songs • $diskLabel" else "${setlist.items.size} songs",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        )
                                    }
                                    IconButton(
                                        onClick = { editingSetlist = setlist },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Set", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (uiState.activePracticeSetlistId == setlist.id) {
                                                syncClient.exitPracticeMode()
                                            }
                                            syncClient.practiceStore.deletePracticeAudio(setlist.id)
                                            syncClient.libraryStore.deleteSetlist(setlist.id)
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Set", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    }
                                }

                                if (isActive) {
                                    val songMap = remember(librarySongs) { librarySongs.associateBy { it.id } }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 2.dp, bottom = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        setlist.items.forEachIndexed { idx, item ->
                                            val entry = songMap[item.librarySongId]
                                            if (entry != null) {
                                                val isSongSelected = uiState.viewedSongIndex == idx
                                                val pSong = practiceManifest?.songManifest(entry.id, entry.title)
                                                val itemKey = item.keyOverride?.trim()?.takeIf { it.isNotEmpty() }
                                                val manKey = pSong?.effectiveKey?.trim()?.takeIf { it.isNotEmpty() }
                                                val displayKey = itemKey ?: manKey ?: entry.baseKey
                                                val displayBpm = item.bpmOverride?.takeIf { it > 0.0 }
                                                    ?: pSong?.bpm?.takeIf { it > 0.0 }
                                                    ?: entry.bpm
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            if (isSongSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                                            else Color.Transparent
                                                        )
                                                        .clickable {
                                                            syncClient.openLocalSetlist(setlist, initialIndex = idx)
                                                            onSongSelected()
                                                        }
                                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        text = "${idx + 1}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                                        modifier = Modifier.width(16.dp),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = entry.title,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isSongSelected) FontWeight.Bold else FontWeight.Normal,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = "Key $displayKey • ${JellySyncClient.formatBPM(displayBpm)} BPM",
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                pendingSongForNewSet = null
                                isCreatingNewSet = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("New Set")
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onImportOffline,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Import .jellypractice / .jellyset")
                        }
                    }
                }
            }

            SidebarTab.LIBRARY -> {
                var search by remember { mutableStateOf("") }
                val filteredSongs = remember(librarySongs, search) {
                    val q = search.trim().lowercase()
                    if (q.isEmpty()) librarySongs
                    else librarySongs.filter {
                        it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search Library...", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                )

                OutlinedButton(
                    onClick = onImportOffline,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import Songs / PDFs / MusicXML")
                }

                Spacer(Modifier.height(6.dp))

                if (filteredSongs.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (librarySongs.isEmpty()) "Library is empty. Sync live or import files." else "No matching songs.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(filteredSongs, key = { it.id }) { song ->
                            val isActive = (uiState.stageSource as? StageSource.LibrarySong)?.id == song.id
                            var menuExpanded by remember { mutableStateOf(false) }
                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                                        .combinedClickable(
                                            onClick = {
                                                syncClient.openLibrarySong(song)
                                                onSongSelected()
                                            },
                                            onLongClick = { menuExpanded = true },
                                        )
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Key ${song.baseKey} • ${JellySyncClient.formatBPM(song.bpm)} BPM",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Add to New Set") },
                                        onClick = {
                                            menuExpanded = false
                                            pendingSongForNewSet = song
                                            isCreatingNewSet = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete from Library", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuExpanded = false
                                            syncClient.libraryStore.deleteSong(song.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCreatingNewSet) {
        val initialSet = pendingSongForNewSet?.let { song ->
            LocalSetlist(name = "", items = listOf(LocalSetlistItem(librarySongId = song.id)))
        }
        SetlistEditorDialog(
            libraryStore = syncClient.libraryStore,
            existingSetlist = initialSet,
            darkTheme = uiState.settings.darkStageTheme,
            onSave = { created ->
                val saved = syncClient.libraryStore.createSetlist(created.name, created.items)
                pendingSongForNewSet = null
                isCreatingNewSet = false
                statusBanner = "Created \"${saved.name}\""
            },
            onDismiss = {
                pendingSongForNewSet = null
                isCreatingNewSet = false
            },
        )
    }

    editingSetlist?.let { target ->
        SetlistEditorDialog(
            libraryStore = syncClient.libraryStore,
            existingSetlist = target,
            darkTheme = uiState.settings.darkStageTheme,
            onSave = { updated ->
                syncClient.libraryStore.updateSetlist(updated)
                if ((uiState.stageSource as? StageSource.LocalSet)?.id == updated.id) {
                    syncClient.openLocalSetlist(updated, uiState.viewedSongIndex)
                }
                editingSetlist = null
                statusBanner = "Saved \"${updated.name}\""
            },
            onDismiss = { editingSetlist = null },
        )
    }

    if (isClearCacheConfirmOpen) {
        AlertDialog(
            onDismissRequest = { isClearCacheConfirmOpen = false },
            title = { Text("Clear Cached Live Charts?") },
            text = {
                ConfigureDialogSystemBars(uiState.settings.darkStageTheme)
                Text("This removes the last synced live setlist from this tablet. Your Library, Custom Sets, and Ink notes are kept.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        syncClient.clearLiveCache()
                        isClearCacheConfirmOpen = false
                        statusBanner = "Cleared live cache"
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { isClearCacheConfirmOpen = false }) { Text("Cancel") }
            },
        )
    }

    if (isGDriveLinkDialogOpen) {
        AlertDialog(
            onDismissRequest = { isGDriveLinkDialogOpen = false },
            title = { Text("Link Google Drive") },
            text = {
                ConfigureDialogSystemBars(uiState.settings.darkStageTheme)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Share your Jelly folder in Google Drive as \"Anyone with the link → Viewer\", then paste the folder URL or Join Link below.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    )
                    OutlinedTextField(
                        value = gdriveLinkInput,
                        onValueChange = {
                            gdriveLinkInput = it
                            gdriveLinkError = null
                        },
                        placeholder = { Text("https://drive.google.com/drive/folders/...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    gdriveLinkError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = gdriveLinkInput.isNotBlank(),
                    onClick = {
                        if (syncClient.cloudSync.linkGoogleDriveFolder(gdriveLinkInput)) {
                            gdriveLinkInput = ""
                            gdriveLinkError = null
                            isGDriveLinkDialogOpen = false
                            scope.launch { syncClient.cloudSync.syncNow(forceRefresh = true) }
                        } else {
                            gdriveLinkError = syncClient.cloudSync.lastError.value ?: "Invalid Google Drive folder link."
                        }
                    },
                ) {
                    Text("Link")
                }
            },
            dismissButton = {
                TextButton(onClick = { isGDriveLinkDialogOpen = false }) { Text("Cancel") }
            },
        )
    }
}
