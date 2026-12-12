package uz.bakhrom.voicerecorder.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uz.bakhrom.voicerecorder.BuildConfig
import uz.bakhrom.voicerecorder.CallAccessService
import uz.bakhrom.voicerecorder.Studio

@Composable
fun SettingsScreen(vm: Studio, onCallRecordingChange: (Boolean) -> Unit, onCallImportChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    // The accessibility switch lives in system settings, so re-read it while this screen is open.
    var callAccess by remember { mutableStateOf(CallAccessService.isEnabled(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            callAccess = CallAccessService.isEnabled(context)
            delay(1000)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Text("Settings", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Text("AUDIO OPTIONS", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        SettingRow(
            "Countdown", "Show a 3-2-1 countdown before the recording starts",
            vm.countdownEnabled, vm::updateCountdown,
        )
        Spacer(Modifier.height(10.dp))
        SettingRow(
            "Lossless export", "Share and save uncompressed 16-bit WAV files instead of AAC (.m4a)",
            vm.losslessExport, vm::updateLossless,
        )
        Spacer(Modifier.height(22.dp))
        Text("CALLS", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        SettingRow(
            "Import phone's call recordings",
            "If the phone has its own call recorder (it captures both sides), add each new recording to the library automatically",
            vm.callImportEnabled, onCallImportChange,
        )
        if (vm.callImportEnabled) {
            Text(
                "Turn on call recording in the Phone app's settings. Only calls recorded from now on are imported; " +
                    "the phone's own files are left untouched.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        SettingRow(
            "Record calls with the microphone",
            "Start a recording automatically when a phone call begins and save it when the call ends. " +
                "Not needed when the import above is on",
            vm.callRecordingEnabled, onCallRecordingChange,
        )
        if (vm.callRecordingEnabled) {
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text("Microphone access during calls", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (callAccess) "Enabled" else "Not enabled — on Android 10 and newer the recording will be silent",
                    color = if (callAccess) Teal else Coral, fontSize = 13.sp,
                )
                Text(
                    "Android mutes the microphone for other apps during a call unless an accessibility service of the app " +
                        "is switched on. Turn on \"Voice Recorder call access\" in the accessibility settings.",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
                )
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Open accessibility settings") }
            }
            Text(
                "The call is recorded through the microphone: your voice is always captured, the other side only as loud " +
                    "as the microphone hears it (use the speaker). Recording calls without consent is illegal in some " +
                    "places — tell the other person.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "Recordings are kept as 48 kHz WAV inside the app. Style, tone, noise reduction, boost and trim " +
                "never change the original — they are applied on playback and when you export.",
            color = Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp),
        )
        Text("Version ${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp).padding(bottom = 16.dp))
    }
}

@Composable
private fun SettingRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Card, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = Muted, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
