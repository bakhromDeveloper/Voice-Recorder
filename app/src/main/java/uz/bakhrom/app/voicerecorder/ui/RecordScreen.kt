package uz.bakhrom.app.voicerecorder.ui

import android.media.audiofx.NoiseSuppressor
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.bakhrom.app.voicerecorder.Studio
import uz.bakhrom.app.voicerecorder.Screen
import kotlin.math.sqrt

@Composable
fun RecordScreen(vm: Studio, onRecordClick: () -> Unit) {
    var showMicInfo by remember { mutableStateOf(false) }
    val idle = !vm.recording && vm.countdown == 0

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { showMicInfo = true }) {
                Icon(
                    if (vm.micClipped) Icons.Filled.Warning else Icons.Filled.GraphicEq,
                    contentDescription = "Mic details",
                    tint = if (vm.micClipped) Coral else Color.White,
                )
            }
            Text("Voice Recorder", color = Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }

        Spacer(Modifier.weight(1f))
        Text(
            if (vm.countdown > 0) vm.countdown.toString() else formatTime(vm.elapsedMs),
            color = Color.White, fontSize = 84.sp, fontWeight = FontWeight.Black,
        )
        Text(
            when {
                vm.countdown > 0 -> "Get ready"
                vm.recording && vm.micClipped -> "Mic is overloading — move it away"
                vm.recording -> "Recording"
                else -> "Tap the mic to record"
            },
            color = if (vm.recording && vm.micClipped) Coral else Muted, fontSize = 15.sp,
        )
        Spacer(Modifier.height(28.dp))
        LevelBars(vm.levels, Modifier.fillMaxWidth().height(150.dp))
        Spacer(Modifier.weight(1f))

        Row(
            Modifier.fillMaxWidth().padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.open(Screen.Library) }, enabled = idle) {
                Icon(Icons.Filled.LibraryMusic, "Library", tint = if (idle) Color.White else Muted, modifier = Modifier.size(30.dp))
            }
            Box(
                Modifier.size(104.dp).clip(CircleShape)
                    .background(if (vm.recording) androidx.compose.ui.graphics.SolidColor(Coral) else AccentBrush)
                    .clickable(onClick = onRecordClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (idle) Icons.Filled.Mic else Icons.Filled.Stop,
                    contentDescription = if (idle) "Record" else "Stop",
                    tint = Color.White, modifier = Modifier.size(48.dp),
                )
            }
            IconButton(onClick = { vm.open(Screen.Settings) }, enabled = idle) {
                Icon(Icons.Filled.Settings, "Settings", tint = if (idle) Color.White else Muted, modifier = Modifier.size(30.dp))
            }
        }
    }

    if (showMicInfo) {
        AlertDialog(
            onDismissRequest = { showMicInfo = false },
            confirmButton = { TextButton(onClick = { showMicInfo = false }) { Text("OK") } },
            title = { Text("${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Input: built-in microphone, 48 kHz, 16-bit mono")
                    Text("System noise suppressor: " + if (NoiseSuppressor.isAvailable()) "available" else "not available")
                    Text(
                        if (vm.micClipped) "Level check: the mic overloaded during this recording. Try moving it away from the source."
                        else "Level check: no overload detected.",
                        color = if (vm.micClipped) Coral else Teal,
                    )
                }
            },
        )
    }
}

/** Scrolling bar graph of the most recent microphone levels; the newest bar is on the right. */
@Composable
fun LevelBars(levels: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val count = Studio.MAX_LEVELS
        val step = size.width / count
        val barWidth = step * 0.6f
        val offset = count - levels.size
        for (i in 0 until count) {
            val level = if (i >= offset) levels[i - offset] else 0f
            val h = (sqrt(level) * size.height).coerceIn(4f, size.height)
            drawRoundRect(
                brush = AccentBrush,
                topLeft = Offset(i * step + (step - barWidth) / 2, (size.height - h) / 2),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2),
                alpha = if (i >= offset) 1f else 0.25f,
            )
        }
    }
}
