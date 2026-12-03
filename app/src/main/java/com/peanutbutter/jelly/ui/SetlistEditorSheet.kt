package com.peanutbutter.jelly.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.peanutbutter.jelly.sync.LibraryStore
import com.peanutbutter.jelly.sync.LocalSetlist
import com.peanutbutter.jelly.sync.LocalSetlistItem

private val KEY_OVERRIDE_OPTIONS = listOf(
    "C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"
)

@Composable
fun SetlistEditorDialog(
    libraryStore: LibraryStore,
    existingSetlist: LocalSetlist?,
    darkTheme: Boolean,
    onSave: (LocalSetlist) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val librarySongs by libraryStore.songs.collectAsState()
    val songMap = remember(librarySongs) { librarySongs.associateBy { it.id } }

    var name by remember { mutableStateOf(existingSetlist?.name ?: "") }
    val items = remember {
        mutableStateListOf<LocalSetlistItem>().apply {
            addAll(existingSetlist?.items.orEmpty())
        }
    }
    var search by remember { mutableStateOf("") }

    val filteredLibrary = remember(librarySongs, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) librarySongs
        else librarySongs.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingSetlist == null) "New Custom Set" else "Edit Set") },
        text = {
            ConfigureDialogSystemBars(darkTheme)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Set Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    "Set Songs (${items.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (items.isEmpty()) {
                    Text(
                        "Tap songs from your Library below to add them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 170.dp)) {
                        itemsIndexed(items, key = { _, it -> it.id }) { idx, item ->
                            val song = songMap[item.librarySongId]
                            var keyMenuOpen by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${idx + 1}. ${song?.title ?: "Unknown"}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box {
                                    TextButton(onClick = { keyMenuOpen = true }) {
                                        Text(item.keyOverride ?: (song?.baseKey ?: "C"), fontSize = 12.sp)
                                    }
                                    DropdownMenu(
                                        expanded = keyMenuOpen,
                                        onDismissRequest = { keyMenuOpen = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Song Default (${song?.baseKey ?: "C"})") },
                                            onClick = {
                                                keyMenuOpen = false
                                                items[idx] = item.copy(keyOverride = null)
                                            },
                                        )
                                        for (k in KEY_OVERRIDE_OPTIONS) {
                                            DropdownMenuItem(
                                                text = { Text(k) },
                                                onClick = {
                                                    keyMenuOpen = false
                                                    items[idx] = item.copy(keyOverride = k)
                                                },
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val moved = items.removeAt(idx)
                                            items.add(idx - 1, moved)
                                        }
                                    },
                                    enabled = idx > 0,
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < items.lastIndex) {
                                            val moved = items.removeAt(idx)
                                            items.add(idx + 1, moved)
                                        }
                                    },
                                    enabled = idx < items.lastIndex,
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                                }
                                IconButton(onClick = { items.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Add from Library") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 140.dp)) {
                    itemsIndexed(filteredLibrary, key = { _, s -> s.id }) { _, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    items.add(LocalSetlistItem(librarySongId = song.id))
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = song.title,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = song.baseKey,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (items.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val draft = LocalSetlist(
                                id = existingSetlist?.id ?: java.util.UUID.randomUUID().toString(),
                                name = name.trim().ifEmpty { "Custom Set" },
                                items = items.toList(),
                            )
                            val file = libraryStore.exportSetlistToShareFile(draft)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file,
                            )
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share .jellyset"))
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
                Button(
                    onClick = {
                        val saved = LocalSetlist(
                            id = existingSetlist?.id ?: java.util.UUID.randomUUID().toString(),
                            name = name.trim().ifEmpty { "Untitled Set" },
                            items = items.toList(),
                        )
                        onSave(saved)
                    }
                ) {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
