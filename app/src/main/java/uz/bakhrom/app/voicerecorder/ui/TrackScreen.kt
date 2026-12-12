package uz.bakhrom.app.voicerecorder.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.bakhrom.app.voicerecorder.Studio
import uz.bakhrom.app.voicerecorder.audio.Fx
import uz.bakhrom.app.voicerecorder.audio.Style
import uz.bakhrom.app.voicerecorder.data.Track
import kotlin.math.roundToInt

private enum class Tool(val title: String, val icon: ImageVector) {
    STYLE("Style", Icons.Filled.AutoAwesome),
    NOISE("Noise reduction", Icons.Filled.BlurOn),
    TONE("Tone", Icons.Filled.Equalizer),
    BOOST("Boost", Icons.AutoMirrored.Filled.VolumeUp),
    TRIM("Trim", Icons.Filled.ContentCut),
}

@Composable
fun TrackScreen(vm: Studio, track: Track) {
    var toolsOpen by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf<Tool?>(null) }
    var toolsSnapshot by remember { mutableStateOf(track.fx) }
    var toolSnapshot by remember { mutableStateOf(track.fx) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var shareMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }

    val fx = track.fx
    val start = fx.trimStartMs
    val end = if (fx.trimEndMs < 0) track.durationMs else fx.trimEndMs

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // ---- Header ----
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            if (toolsOpen && tool == null) {
                TextButton(onClick = { vm.updateFx(track, toolsSnapshot); toolsOpen = false }) { Text("Cancel", color = Color.White, fontSize = 16.sp) }
                Spacer(Modifier.weight(1f))
                Button(onClick = { toolsOpen = false }) { Text("Done", fontWeight = FontWeight.Bold) }
            } else if (toolsOpen) {
                Text(tool!!.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else {
                IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Text(
                    track.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clickable { renaming = true },
                )
                Switch(checked = fx.enabled, onCheckedChange = { vm.updateFx(track, fx.copy(enabled = it)) })
            }
        }
        if (!toolsOpen) {
            Text(
                formatDate(track.createdAt) + "  ·  enhancement " + if (fx.enabled) "on" else "off",
                color = Muted, fontSize = 13.sp,
            )
        }

        // ---- Visualizer with play / pause ----
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val pulse by animateFloatAsState(if (vm.playing) kotlin.math.sqrt(vm.playLevel) else 0f, label = "pulse")
            Canvas(Modifier.fillMaxWidth(0.82f).aspectRatio(1f).clip(androidx.compose.foundation.shape.CircleShape).clickable { vm.togglePlayback() }) {
                val base = size.minDimension / 2 * 0.62f
                val extra = size.minDimension / 2 * 0.36f * pulse
                drawCircle(Violet.copy(alpha = 0.32f), radius = base + extra)
                drawCircle(Teal.copy(alpha = 0.55f), radius = base + extra * 0.55f, style = Stroke(width = 3.dp.toPx()))
                drawCircle(AccentBrush, radius = base)
            }
            Icon(
                if (vm.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (vm.playing) "Pause" else "Play",
                tint = Color.White, modifier = Modifier.size(64.dp),
            )
        }

        // ---- Seek bar ----
        Row(Modifier.fillMaxWidth()) {
            Text(formatTime(vm.positionMs - start), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(formatTime(end - start), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = vm.positionMs.coerceIn(start, end).toFloat(),
            onValueChange = { vm.seekTo(it.toLong()) },
            valueRange = start.toFloat()..maxOf(end, start + 1).toFloat(),
        )

        // ---- Bottom area: actions, tool grid or the open tool ----
        when {
            !toolsOpen -> Row(
                Modifier.fillMaxWidth().padding(bottom = 20.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Button(onClick = { toolsSnapshot = fx; toolsOpen = true }) {
                    Icon(Icons.Filled.Tune, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tools", fontWeight = FontWeight.Bold)
                }
                Box {
                    IconButton(onClick = { shareMenu = true }) { Icon(Icons.Filled.Share, "Share", tint = Color.White) }
                    DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                        DropdownMenuItem(text = { Text("Share to apps") }, onClick = { shareMenu = false; vm.share(listOf(track.id)) })
                        DropdownMenuItem(text = { Text("Save to device") }, onClick = { shareMenu = false; vm.saveToDevice(listOf(track.id)) })
                    }
                }
                IconButton(onClick = { vm.update(track.copy(favorite = !track.favorite)) }) {
                    Icon(
                        if (track.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        if (track.favorite) "Remove from favorites" else "Add to favorites",
                        tint = if (track.favorite) Teal else Color.White,
                    )
                }
                Box {
                    IconButton(onClick = { moreMenu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Color.White) }
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { moreMenu = false; renaming = true })
                        DropdownMenuItem(text = { Text("Delete", color = Coral) }, onClick = { moreMenu = false; confirmDelete = true })
                    }
                }
            }

            tool == null -> Column(Modifier.padding(bottom = 16.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Tool.entries.chunked(3).forEach { rowTools ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowTools.forEach { t ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Card)
                                    .clickable { toolSnapshot = fx; tool = t }.padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(t.icon, null, tint = Teal)
                                Spacer(Modifier.height(6.dp))
                                Text(t.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        repeat(3 - rowTools.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            else -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                ToolPanel(tool!!, track, fx) { vm.updateFx(track, it) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onClick = { vm.updateFx(track, toolSnapshot); tool = null }) { Icon(Icons.Filled.Close, "Discard", tint = Color.White) }
                    IconButton(onClick = { tool = null }) { Icon(Icons.Filled.Check, "Accept", tint = Teal) }
                }
            }
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(track.title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename track") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) vm.update(track.copy(title = name.trim()))
                    renaming = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${track.title}\"?") },
            text = { Text("The recording will be removed from the app. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(listOf(track.id)) }) { Text("Delete", color = Coral) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToolPanel(tool: Tool, track: Track, fx: Fx, onChange: (Fx) -> Unit) {
    when (tool) {
        Tool.STYLE -> Column {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Style.entries.forEach { style ->
                    val selected = fx.style == style
                    Text(
                        style.label,
                        color = if (selected) Night else Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Teal else Card)
                            .clickable { onChange(fx.copy(style = style)) }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                    )
                }
            }
            Text(fx.style.hint, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        }

        Tool.NOISE -> LabeledSlider(
            value = fx.noise, range = 0..10, left = "Gentle", right = "Strong",
            caption = if (fx.noise == 0) "Off" else "Level ${fx.noise}",
        ) { onChange(fx.copy(noise = it)) }

        Tool.TONE -> Column {
            ToneRow("Treble", fx.treble) { onChange(fx.copy(treble = it)) }
            ToneRow("Mids", fx.mids) { onChange(fx.copy(mids = it)) }
            ToneRow("Bass", fx.bass) { onChange(fx.copy(bass = it)) }
        }

        Tool.BOOST -> LabeledSlider(
            value = fx.boost, range = 0..10, left = "Light", right = "Heavy",
            caption = if (fx.boost == 0) "Off" else "Level ${fx.boost}",
        ) { onChange(fx.copy(boost = it)) }

        Tool.TRIM -> {
            val total = track.durationMs.toFloat()
            val start = fx.trimStartMs.toFloat()
            val end = if (fx.trimEndMs < 0) total else fx.trimEndMs.toFloat()
            Column {
                Row(Modifier.fillMaxWidth()) {
                    Text(formatPreciseTime(start.toLong()), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text(formatPreciseTime(end.toLong()), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                RangeSlider(
                    value = start..end,
                    onValueChange = { range ->
                        // Keep at least half a second between the handles.
                        if (range.endInclusive - range.start >= MIN_TRIM_MS) {
                            val newEnd = range.endInclusive.toLong()
                            onChange(fx.copy(trimStartMs = range.start.toLong(), trimEndMs = if (newEnd >= track.durationMs) -1 else newEnd))
                        }
                    },
                    valueRange = 0f..total,
                )
                Text("Drag start and end to trim", color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun LabeledSlider(value: Int, range: IntRange, left: String, right: String, caption: String, onChange: (Int) -> Unit) {
    Column {
        Text(caption, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Slider(
            value = value.toFloat(), onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(), steps = range.last - range.first - 1,
        )
        Row(Modifier.fillMaxWidth()) {
            Text(left, color = Muted, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(right, color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ToneRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.width(56.dp))
        Slider(
            value = value.toFloat(), onValueChange = { onChange(it.roundToInt()) },
            valueRange = -10f..10f, steps = 19, modifier = Modifier.weight(1f),
        )
        Text(if (value > 0) "+$value" else "$value", color = Muted, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
    }
}

private const val MIN_TRIM_MS = 500f
