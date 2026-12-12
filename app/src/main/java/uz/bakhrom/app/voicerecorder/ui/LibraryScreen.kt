package uz.bakhrom.app.voicerecorder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.bakhrom.app.voicerecorder.Studio
import uz.bakhrom.app.voicerecorder.Screen
import uz.bakhrom.app.voicerecorder.data.Track

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(vm: Studio) {
    var query by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.import(uri)
    }

    val visible = vm.tracks.filter {
        (!favoritesOnly || it.favorite) && (query.isBlank() || it.title.contains(query.trim(), ignoreCase = true))
    }
    val selecting = selected.isNotEmpty()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Filled.Close, "Cancel selection", tint = Color.White) }
                    Text("${selected.size} selected", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.share(selected); selected = emptySet() }) { Icon(Icons.Filled.Share, "Share selected", tint = Color.White) }
                    IconButton(onClick = { vm.saveToDevice(selected); selected = emptySet() }) { Icon(Icons.Filled.Save, "Save selected to device", tint = Color.White) }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete selected", tint = Coral) }
                } else {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    Text("Library", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { selected = visible.map { it.id }.toSet() }, enabled = visible.isNotEmpty()) {
                        Icon(Icons.Filled.CheckCircle, "Select all", tint = Color.White)
                    }
                    IconButton(onClick = { favoritesOnly = !favoritesOnly }) {
                        Icon(if (favoritesOnly) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorites only", tint = if (favoritesOnly) Teal else Color.White)
                    }
                    IconButton(onClick = { importer.launch(arrayOf("audio/*")) }) { Icon(Icons.Filled.FileDownload, "Import track", tint = Color.White) }
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true, shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            vm.tracks.isEmpty() -> "No recordings yet"
                            favoritesOnly -> "No favorites match"
                            else -> "Nothing found"
                        },
                        color = Muted, fontSize = 16.sp,
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 110.dp)) {
                    items(visible, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            selected = track.id in selected,
                            onClick = {
                                if (selecting) selected = if (track.id in selected) selected - track.id else selected + track.id
                                else vm.open(Screen.Details(track.id))
                            },
                            onLongClick = { selected = selected + track.id },
                            onFavorite = { vm.update(track.copy(favorite = !track.favorite)) },
                        )
                    }
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp).size(68.dp).clip(CircleShape)
                .background(AccentBrush).clickable { vm.back() },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Mic, "New recording", tint = Color.White, modifier = Modifier.size(32.dp)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${selected.size} track(s)?") },
            text = { Text("The recordings will be removed from the app. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { vm.delete(selected); selected = emptySet(); confirmDelete = false }) { Text("Delete", color = Coral) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(track: Track, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onFavorite: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .background(if (selected) Teal.copy(alpha = 0.22f) else Card, RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                formatDate(track.createdAt) + "  |  " + formatTime(track.playableMs) + if (track.imported) "  |  imported" else "",
                color = Muted, fontSize = 13.sp,
            )
            Text(track.title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = onFavorite, modifier = Modifier.size(40.dp)) {
                Icon(
                    if (track.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    if (track.favorite) "Remove from favorites" else "Add to favorites",
                    tint = if (track.favorite) Teal else Muted,
                )
            }
        }
        Spacer(Modifier.size(12.dp))
        Box(Modifier.size(64.dp).clip(CircleShape).background(AccentBrush), contentAlignment = Alignment.Center) {
            Icon(if (selected) Icons.Filled.CheckCircle else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}
