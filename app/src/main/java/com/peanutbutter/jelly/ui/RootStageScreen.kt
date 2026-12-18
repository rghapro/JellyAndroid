package com.peanutbutter.jelly.ui

import android.app.Activity
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.peanutbutter.jelly.sync.AppUpdateState
import com.peanutbutter.jelly.sync.DiscoveredPeanutButterHost
import com.peanutbutter.jelly.sync.JellyConnectionState
import com.peanutbutter.jelly.sync.JellySyncClient
import com.peanutbutter.jelly.sync.NsdHostBrowser
import com.peanutbutter.jelly.sync.SectionProgressColorStyle
import com.peanutbutter.jelly.sync.StageTheme
import kotlinx.coroutines.launch

object JellyTheme {
    val pbBlue = Color(0xFF4099FF)
    val pbAmber = Color(0xFFFF9800)
    val pbAmberText = Color(0xFFFFB74D)
    val pbGreen = Color(0xFF34C759)
    val pbRed = Color(0xFFFA5966)
    val pbGoldChordDark = Color(0xFFFCC747)
    val pbGoldChordLight = Color(0xFFC26105)
    val pbQueuedCyan = Color(0xFF40D9FF)
    val pbQueuedFillFlash = Color(0xFF33BFFA)
    val pbQueuedFillRest = Color(0xFF1F99E6)
    val pbQueuedPillRest = Color(0xFF1F80B3)

    fun stageBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF141518)
        StageTheme.OLED_BLACK -> Color.Black
        StageTheme.LIGHT -> Color(0xFFF2F3F6)
    }

    fun headerBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF1F2024)
        StageTheme.OLED_BLACK -> Color(0xFF08090B)
        StageTheme.LIGHT -> Color(0xFFFAFAFC)
    }

    fun roadmapBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF1A1B1F)
        StageTheme.OLED_BLACK -> Color.Black
        StageTheme.LIGHT -> Color(0xFFECEEF1)
    }

    fun sidebarBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF1B1C20)
        StageTheme.OLED_BLACK -> Color.Black
        StageTheme.LIGHT -> Color(0xFFEFF0F3)
    }

    fun cardBackground(theme: StageTheme, isActive: Boolean): Color = when (theme) {
        StageTheme.STUDIO -> if (isActive) Color(0xFF22252C) else Color(0xFF1E2025)
        StageTheme.OLED_BLACK -> if (isActive) Color(0xFF0F1218) else Color(0xFF08090B)
        StageTheme.LIGHT -> if (isActive) Color.White else Color(0xFFF9FAFC)
    }

    fun cardHeaderBackground(theme: StageTheme, accent: Color, isActive: Boolean): Color = when (theme) {
        StageTheme.STUDIO -> if (isActive) accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.045f)
        StageTheme.OLED_BLACK -> if (isActive) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.035f)
        StageTheme.LIGHT -> if (isActive) accent.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.035f)
    }

    fun controlFill(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color.White.copy(alpha = 0.09f)
        StageTheme.OLED_BLACK -> Color.White.copy(alpha = 0.08f)
        StageTheme.LIGHT -> Color.Black.copy(alpha = 0.06f)
    }

    fun controlBorder(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color.White.copy(alpha = 0.14f)
        StageTheme.OLED_BLACK -> Color.White.copy(alpha = 0.14f)
        StageTheme.LIGHT -> Color.Black.copy(alpha = 0.12f)
    }

    fun readoutFill(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color.White.copy(alpha = 0.06f)
        StageTheme.OLED_BLACK -> Color.White.copy(alpha = 0.05f)
        StageTheme.LIGHT -> Color.Black.copy(alpha = 0.04f)
    }

    fun divider(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color.White.copy(alpha = 0.09f)
        StageTheme.OLED_BLACK -> Color.White.copy(alpha = 0.10f)
        StageTheme.LIGHT -> Color.Black.copy(alpha = 0.09f)
    }

    fun mutedText(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF9EA5B2)
        StageTheme.OLED_BLACK -> Color(0xFF8C929D)
        StageTheme.LIGHT -> Color(0xFF6B7280)
    }

    fun modalBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF1B1D22)
        StageTheme.OLED_BLACK -> Color(0xFF0D0E12)
        StageTheme.LIGHT -> Color(0xFFF2F3F6)
    }

    fun modalCardBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF262930)
        StageTheme.OLED_BLACK -> Color(0xFF16181F)
        StageTheme.LIGHT -> Color.White
    }

    fun modalHeaderBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF212329)
        StageTheme.OLED_BLACK -> Color(0xFF12141A)
        StageTheme.LIGHT -> Color(0xFFFAFAFC)
    }

    fun modalSidebarBackground(theme: StageTheme): Color = when (theme) {
        StageTheme.STUDIO -> Color(0xFF17191E)
        StageTheme.OLED_BLACK -> Color(0xFF090A0D)
        StageTheme.LIGHT -> Color(0xFFEAECEF)
    }

    fun sectionProgressFillColor(
        theme: StageTheme,
        accent: Color,
        style: SectionProgressColorStyle,
        intensityPercent: Float,
    ): Color {
        val alpha = (intensityPercent / 100f).coerceIn(0f, 1f)
        return when (style) {
            SectionProgressColorStyle.NEUTRAL -> {
                if (theme.isDark) Color.White.copy(alpha = alpha)
                else Color(0xFF0F172A).copy(alpha = alpha)
            }
            SectionProgressColorStyle.SECTION_COLOR -> accent.copy(alpha = alpha)
        }
    }
}

@Composable
fun RootStageScreen(
    syncClient: JellySyncClient,
    browser: NsdHostBrowser,
    incomingImportUri: Uri? = null,
    onClearIncomingImportUri: () -> Unit = {},
) {
    val uiState by syncClient.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config = LocalConfiguration.current
    val isTablet = config.screenWidthDp >= 720

    var isHostDialogOpen by remember { mutableStateOf(false) }
    var isInitialWarmupActive by remember { mutableStateOf(true) }
    var isSidebarVisibleOnTablet by remember { mutableStateOf(true) }
    var importError by remember { mutableStateOf<String?>(null) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(8_000L)
        isInitialWarmupActive = false
    }

    val cloudLinked by syncClient.cloudSync.isLinked.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        syncClient.purgeExpiredPracticeAudio()
        if (syncClient.cloudSync.isLinked.value) {
            syncClient.cloudSync.syncNow(forceRefresh = false, silent = true)
            syncClient.refreshOpenCloudSetIfIdle()
            syncClient.purgeExpiredPracticeAudio()
        }
        syncClient.updateManager.checkForUpdates(silent = true)
    }

    DisposableEffect(lifecycleOwner, cloudLinked) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && cloudLinked) {
                scope.launch {
                    syncClient.cloudSync.syncNow(forceRefresh = false, silent = true)
                    syncClient.refreshOpenCloudSetIfIdle()
                    syncClient.purgeExpiredPracticeAudio()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(cloudLinked) {
        if (!cloudLinked) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(180_000L)
            syncClient.cloudSync.syncNow(forceRefresh = false, silent = true)
            syncClient.refreshOpenCloudSetIfIdle()
            syncClient.purgeExpiredPracticeAudio()
        }
    }

    var dismissedUpdateTag by remember { mutableStateOf<String?>(null) }
    val updateState by syncClient.updateManager.state.collectAsState()

    LaunchedEffect(incomingImportUri) {
        val uri = incomingImportUri ?: return@LaunchedEffect
        if (uri.scheme.equals("jelly", ignoreCase = true) && uri.host.equals("gdrive", ignoreCase = true)) {
            val folderParam = uri.getQueryParameter("folder").orEmpty()
            val nameParam = uri.getQueryParameter("name")
            if (syncClient.cloudSync.linkGoogleDriveFolder(folderParam, nameParam)) {
                syncClient.cloudSync.syncNow(forceRefresh = true)
            } else {
                importError = syncClient.cloudSync.lastError.value ?: "Invalid Google Drive folder link."
            }
            onClearIncomingImportUri()
            return@LaunchedEffect
        }
        try {
            val fileName = queryFileName(context, uri) ?: "import.jellyset"
            if (fileName.endsWith(".jellypractice", ignoreCase = true)) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    syncClient.importPracticeArchiveStream(stream)
                } ?: error("Could not read file")
            } else {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read file")
                syncClient.importFilesToLibrary(listOf(fileName to bytes))
            }
        } catch (e: Exception) {
            importError = e.localizedMessage ?: "Failed to open file"
        } finally {
            onClearIncomingImportUri()
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            try {
                val regularFiles = mutableListOf<Pair<String, ByteArray>>()
                for (uri in uris) {
                    val fileName = queryFileName(context, uri) ?: "chart.cho"
                    if (fileName.endsWith(".jellypractice", ignoreCase = true)) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            syncClient.importPracticeArchiveStream(stream)
                        } ?: error("Could not read $fileName")
                    } else {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("Could not read $fileName")
                        regularFiles.add(fileName to bytes)
                    }
                }
                if (regularFiles.isNotEmpty()) {
                    syncClient.importFilesToLibrary(regularFiles)
                }
            } catch (e: Exception) {
                importError = e.localizedMessage ?: "Failed to import file"
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            syncClient.cloudSync.linkFolder(uri)
            scope.launch { syncClient.cloudSync.syncNow() }
        }
    }

    LaunchedEffect(isHostDialogOpen, isInitialWarmupActive, uiState.connectionState.isConnected) {
        if (isHostDialogOpen || (isInitialWarmupActive && !uiState.connectionState.isConnected)) {
            browser.start()
        } else {
            browser.stop()
        }
    }

    val stageTheme = uiState.settings.stageTheme
    val colorScheme = when (stageTheme) {
        StageTheme.STUDIO -> darkColorScheme(
            primary = JellyTheme.pbBlue,
            onPrimary = Color.Black,
            secondary = JellyTheme.pbBlue,
            onSecondary = Color.Black,
            secondaryContainer = Color(0xFF1E2633),
            onSecondaryContainer = Color.White,
            background = JellyTheme.stageBackground(StageTheme.STUDIO),
            onBackground = Color.White,
            surface = JellyTheme.headerBackground(StageTheme.STUDIO),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF262930),
            onSurfaceVariant = JellyTheme.mutedText(StageTheme.STUDIO),
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = Color(0xFF141518),
            surfaceContainerLow = Color(0xFF1A1B1F),
            surfaceContainer = Color(0xFF1F2024),
            surfaceContainerHigh = Color(0xFF262930),
            surfaceContainerHighest = Color(0xFF2E323A),
            outline = Color(0xFF343842),
            outlineVariant = Color(0xFF262930),
        )
        StageTheme.OLED_BLACK -> darkColorScheme(
            primary = JellyTheme.pbBlue,
            onPrimary = Color.Black,
            secondary = JellyTheme.pbBlue,
            onSecondary = Color.Black,
            secondaryContainer = Color(0xFF161D28),
            onSecondaryContainer = Color.White,
            background = Color.Black,
            onBackground = Color.White,
            surface = JellyTheme.headerBackground(StageTheme.OLED_BLACK),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF16181F),
            onSurfaceVariant = JellyTheme.mutedText(StageTheme.OLED_BLACK),
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF08090B),
            surfaceContainer = Color(0xFF0D0E12),
            surfaceContainerHigh = Color(0xFF16181F),
            surfaceContainerHighest = Color(0xFF1E212B),
            outline = Color(0xFF2C313A),
            outlineVariant = Color(0xFF1E222A),
        )
        StageTheme.LIGHT -> lightColorScheme(
            primary = Color(0xFF0284C7),
            onPrimary = Color.White,
            secondary = Color(0xFF0284C7),
            onSecondary = Color.White,
            background = JellyTheme.stageBackground(StageTheme.LIGHT),
            onBackground = Color(0xFF0F172A),
            surface = Color.White,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFEAECEF),
            onSurfaceVariant = JellyTheme.mutedText(StageTheme.LIGHT),
            surfaceTint = Color.Transparent,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val darkTheme = stageTheme.isDark
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            @Suppress("DEPRECATION")
            window.navigationBarColor = when (stageTheme) {
                StageTheme.STUDIO -> android.graphics.Color.rgb(20, 21, 24)
                StageTheme.OLED_BLACK -> android.graphics.Color.BLACK
                StageTheme.LIGHT -> android.graphics.Color.rgb(242, 243, 246)
            }
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (isTablet) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (isSidebarVisibleOnTablet) {
                                    Box(
                                        modifier = Modifier
                                            .width(300.dp)
                                            .fillMaxHeight()
                                    ) {
                                        SetlistSidebar(
                                            syncClient = syncClient,
                                            uiState = uiState,
                                            onOpenConnect = { isHostDialogOpen = true },
                                            onImportOffline = {
                                                filePicker.launch(arrayOf("*/*"))
                                            },
                                            onLinkCloudFolder = {
                                                folderPicker.launch(null)
                                            },
                                        )
                                    }
                                    VerticalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                                }
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    ChartStageScreen(
                                        syncClient = syncClient,
                                        uiState = uiState,
                                        onOpenConnect = { isHostDialogOpen = true },
                                        onToggleSidebar = { isSidebarVisibleOnTablet = !isSidebarVisibleOnTablet },
                                    )
                                }
                            }
                        } else {
                            ModalNavigationDrawer(
                                drawerState = drawerState,
                                drawerContent = {
                                    ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                                        SetlistSidebar(
                                            syncClient = syncClient,
                                            uiState = uiState,
                                            onOpenConnect = {
                                                scope.launch { drawerState.close() }
                                                isHostDialogOpen = true
                                            },
                                            onImportOffline = {
                                                scope.launch { drawerState.close() }
                                                filePicker.launch(arrayOf("*/*"))
                                            },
                                            onLinkCloudFolder = {
                                                scope.launch { drawerState.close() }
                                                folderPicker.launch(null)
                                            },
                                            onSongSelected = {
                                                scope.launch { drawerState.close() }
                                            },
                                        )
                                    }
                                },
                            ) {
                                ChartStageScreen(
                                    syncClient = syncClient,
                                    uiState = uiState,
                                    onOpenConnect = { isHostDialogOpen = true },
                                    onToggleSidebar = { scope.launch { drawerState.open() } },
                                )
                            }
                        }
                    if (uiState.isPracticeModeActive) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.isPracticeMixerOpen,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                            modifier = Modifier.align(Alignment.BottomCenter),
                        ) {
                            PracticeMixerDrawer(
                                syncClient = syncClient,
                                onClose = { syncClient.setPracticeMixerOpen(false) },
                            )
                        }
                    }
                    }

                    if (uiState.isPracticeModeActive) {
                        PracticeTransportBar(
                            syncClient = syncClient,
                            uiState = uiState,
                        )
                    }
                }
            }
        }

        if (isHostDialogOpen) {
            HostDiscoveryDialog(
                syncClient = syncClient,
                browser = browser,
                connectionState = uiState.connectionState,
                onDismiss = { isHostDialogOpen = false },
            )
        }

        importError?.let { msg ->
            AlertDialog(
                onDismissRequest = { importError = null },
                confirmButton = {
                    TextButton(onClick = { importError = null }) { Text("OK") }
                },
                title = { Text("Import Failed") },
                text = { Text(msg) },
            )
        }

        val activeUpdateRelease = when (val st = updateState) {
            is AppUpdateState.Available -> st.release
            is AppUpdateState.Downloading -> st.release
            is AppUpdateState.ReadyToInstall -> st.release
            else -> null
        }
        if (activeUpdateRelease != null && dismissedUpdateTag != activeUpdateRelease.tagName) {
            AlertDialog(
                onDismissRequest = {
                    if (updateState !is AppUpdateState.Downloading) {
                        dismissedUpdateTag = activeUpdateRelease.tagName
                    }
                },
                title = { Text("Update Available (${activeUpdateRelease.tagName})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (activeUpdateRelease.notes.isNotBlank()) {
                            Text(
                                text = activeUpdateRelease.notes,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        when (val st = updateState) {
                            is AppUpdateState.Downloading -> {
                                Text("Downloading update...", style = MaterialTheme.typography.labelMedium)
                                LinearProgressIndicator(
                                    progress = { st.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            is AppUpdateState.ReadyToInstall -> {
                                Text(
                                    text = "Download complete. Tap Install Update to finish.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = JellyTheme.pbBlue,
                                )
                            }
                            else -> Unit
                        }
                    }
                },
                confirmButton = {
                    when (val st = updateState) {
                        is AppUpdateState.Available -> {
                            Button(onClick = { syncClient.updateManager.downloadAndInstall(context, st.release) }) {
                                Text("Update Now")
                            }
                        }
                        is AppUpdateState.ReadyToInstall -> {
                            Button(onClick = { syncClient.updateManager.launchInstaller(context, st.apkFile) }) {
                                Text("Install Update")
                            }
                        }
                        is AppUpdateState.Downloading -> {
                            Button(onClick = {}, enabled = false) {
                                Text("Downloading...")
                            }
                        }
                        else -> Unit
                    }
                },
                dismissButton = {
                    if (updateState !is AppUpdateState.Downloading) {
                        TextButton(onClick = { dismissedUpdateTag = activeUpdateRelease.tagName }) {
                            Text("Later")
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun HostDiscoveryDialog(
    syncClient: JellySyncClient,
    browser: NsdHostBrowser,
    connectionState: JellyConnectionState,
    onDismiss: () -> Unit,
) {
    val hosts by browser.hosts.collectAsState()
    val isScanning by browser.isScanning.collectAsState()
    val lastError by browser.lastError.collectAsState()

    val saved = remember { syncClient.loadLastManualConnection() }
    var manualHost by remember { mutableStateOf(saved.first) }
    var manualPort by remember { mutableStateOf(saved.second.toString()) }
    var passcodeInput by remember { mutableStateOf("") }
    var pendingHost by remember { mutableStateOf<DiscoveredPeanutButterHost?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Connect to PeanutButter")
                IconButton(onClick = { browser.restart() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Rescan")
                }
            }
        },
        text = {
            ConfigureDialogSystemBars(syncClient.uiState.collectAsState().value.settings.darkStageTheme)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = connectionState.statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    if (connectionState.isConnecting) {
                        TextButton(onClick = { syncClient.disconnect(clearReconnect = true) }) {
                            Text("Stop", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                if (connectionState is JellyConnectionState.AuthRequired || pendingHost != null) {
                    val targetName = (connectionState as? JellyConnectionState.AuthRequired)?.name
                        ?: pendingHost?.name
                        ?: "PeanutButter"
                    Text("Passcode required for $targetName", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = passcodeInput,
                        onValueChange = { passcodeInput = it },
                        label = { Text("Charts Passcode") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            val host = pendingHost
                            if (host != null) {
                                pendingHost = null
                                syncClient.connect(host, passcodeInput)
                            } else {
                                syncClient.submitPasscode(passcodeInput)
                            }
                            passcodeInput = ""
                        },
                        enabled = passcodeInput.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Unlock & Connect")
                    }
                }

                HorizontalDivider()
                Text(
                    text = if (isScanning) "Nearby PeanutButter Hosts (scanning...)" else "Nearby PeanutButter Hosts",
                    style = MaterialTheme.typography.labelMedium,
                )
                lastError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                if (hosts.isEmpty()) {
                    Text(
                        if (isScanning) "Searching for Host..." else "No hosts found yet. Make sure PeanutButter is running on the same Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(140.dp)) {
                        items(hosts, key = { it.id }) { host ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (host.requiresPasscode) {
                                            pendingHost = host
                                        } else {
                                            syncClient.connect(host)
                                            onDismiss()
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(host.name, fontWeight = FontWeight.SemiBold)
                                    val addressText = when {
                                        !host.resolvedHost.isNullOrBlank() && host.resolvedPort != null ->
                                            "${host.resolvedHost}:${host.resolvedPort}"
                                        !host.resolvedHost.isNullOrBlank() ->
                                            host.resolvedHost
                                        else -> "Resolving address..."
                                    }
                                    Text(
                                        text = addressText,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    )
                                }
                                Icon(
                                    imageVector = if (host.requiresPasscode) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = null,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Manual Connection", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualHost,
                        onValueChange = { manualHost = it },
                        label = { Text("Host IP") },
                        singleLine = true,
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = manualPort,
                        onValueChange = { manualPort = it },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = {
                        val port = manualPort.toIntOrNull() ?: 8085
                        syncClient.connect(manualHost, port, passcode = passcodeInput.ifEmpty { null })
                        onDismiss()
                    },
                    enabled = manualHost.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Connect Manually")
                }
            }
        },
        confirmButton = {
            if (connectionState.isConnected || connectionState.isConnecting) {
                TextButton(onClick = { syncClient.disconnect(clearReconnect = true) }) {
                    Text(
                        text = if (connectionState.isConnected) "Disconnect" else "Stop Reconnecting",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ConfigureDialogSystemBars(darkTheme: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val dialogWindow = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                ?: return@SideEffect
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                dialogWindow.isNavigationBarContrastEnforced = false
            }
            @Suppress("DEPRECATION")
            dialogWindow.navigationBarColor = if (darkTheme) android.graphics.Color.BLACK else android.graphics.Color.rgb(247, 247, 247)
            val controller = WindowCompat.getInsetsController(dialogWindow, view)
            controller.isAppearanceLightNavigationBars = !darkTheme
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
    }
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIdx >= 0 && cursor.moveToFirst()) {
            return cursor.getString(nameIdx)
        }
    }
    return uri.lastPathSegment
}
