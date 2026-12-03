package com.peanutbutter.jelly.ui

import android.app.Activity
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.peanutbutter.jelly.sync.DiscoveredPeanutButterHost
import com.peanutbutter.jelly.sync.JellyConnectionState
import com.peanutbutter.jelly.sync.JellySyncClient
import com.peanutbutter.jelly.sync.NsdHostBrowser
import kotlinx.coroutines.launch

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

    LaunchedEffect(Unit) {
        if (syncClient.cloudSync.isLinked.value) {
            syncClient.cloudSync.syncNow()
        }
    }

    LaunchedEffect(incomingImportUri) {
        val uri = incomingImportUri ?: return@LaunchedEffect
        try {
            val fileName = queryFileName(context, uri) ?: "import.jellyset"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Could not read file")
            syncClient.importFilesToLibrary(listOf(fileName to bytes))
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
                val files = uris.map { uri ->
                    val fileName = queryFileName(context, uri) ?: "chart.cho"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read $fileName")
                    fileName to bytes
                }
                syncClient.importFilesToLibrary(files)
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

    val colorScheme = if (uiState.settings.darkStageTheme) {
        darkColorScheme(
            primary = Color(0xFF29B6F6),
            onPrimary = Color.Black,
            secondary = Color(0xFF29B6F6),
            onSecondary = Color.Black,
            secondaryContainer = Color(0xFF1A242E),
            onSecondaryContainer = Color.White,
            background = Color.Black,
            onBackground = Color.White,
            surface = Color(0xFF0A0B0E),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF14161B),
            onSurfaceVariant = Color(0xFFA0A7B4),
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0B0E),
            surfaceContainer = Color(0xFF111318),
            surfaceContainerHigh = Color(0xFF181B22),
            surfaceContainerHighest = Color(0xFF20242C),
            outline = Color(0xFF2C313A),
            outlineVariant = Color(0xFF1E222A),
        )
    } else {
        lightColorScheme(
            background = Color(0xFFF7F7F7),
            surface = Color.White,
            primary = Color(0xFF0288D1),
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val darkTheme = uiState.settings.darkStageTheme
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            @Suppress("DEPRECATION")
            window.navigationBarColor = if (darkTheme) android.graphics.Color.BLACK else android.graphics.Color.rgb(247, 247, 247)
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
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
                                    Text(
                                        "Protocol v${host.protocolVersion}",
                                        style = MaterialTheme.typography.bodySmall,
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
