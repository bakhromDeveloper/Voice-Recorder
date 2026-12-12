package uz.bakhrom.app.voicerecorder.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Night = Color(0xFF0B1020)
val NightSoft = Color(0xFF161D36)
val Card = Color(0xFF1C2444)
val Teal = Color(0xFF2DD4BF)
val Violet = Color(0xFF8B5CF6)
val Coral = Color(0xFFFF6B6B)
val Muted = Color(0xFF9AA4C7)

val BackgroundBrush = Brush.verticalGradient(listOf(Color(0xFF1B1447), Night, Color(0xFF06131A)))
val AccentBrush = Brush.linearGradient(listOf(Teal, Violet))

private val Colors = darkColorScheme(
    primary = Teal,
    onPrimary = Night,
    secondary = Violet,
    background = Night,
    surface = NightSoft,
    surfaceVariant = Card,
    onSurface = Color.White,
    onSurfaceVariant = Muted,
    error = Coral,
)

@Composable
fun VoiceRecorderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}

fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000).toInt()
    return "%02d:%02d".format(total / 60, total % 60)
}

fun formatPreciseTime(ms: Long): String {
    val safe = ms.coerceAtLeast(0)
    return "%d:%02d.%02d".format(safe / 60000, safe / 1000 % 60, safe % 1000 / 10)
}

fun formatDate(time: Long): String = SimpleDateFormat("EEE, d MMM · HH:mm", Locale.ENGLISH).format(Date(time))
