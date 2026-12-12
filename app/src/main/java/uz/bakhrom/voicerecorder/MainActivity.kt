package uz.bakhrom.voicerecorder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import uz.bakhrom.voicerecorder.ui.BackgroundBrush
import uz.bakhrom.voicerecorder.ui.LibraryScreen
import uz.bakhrom.voicerecorder.ui.RecordScreen
import uz.bakhrom.voicerecorder.ui.SettingsScreen
import uz.bakhrom.voicerecorder.ui.TrackScreen
import uz.bakhrom.voicerecorder.ui.VoiceRecorderTheme

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // Catch up on call recordings made while the app was not running.
        (application as App).studio.importSystemCallRecordings()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Bring the call-watching service back up after the process was restarted.
        SessionService.sync(this)
        setContent {
            VoiceRecorderTheme {
                val vm = (application as App).studio

                // The microphone is required; the notification permission (Android 13+) is optional and
                // only controls whether the background-session notification is visible.
                val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
                    if (result[Manifest.permission.RECORD_AUDIO] == true) vm.toggleRecording()
                    else vm.message = "Microphone permission is required to record"
                }
                val onRecordClick = {
                    val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        vm.toggleRecording()
                    } else {
                        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
                        permissions.launch(wanted.toTypedArray())
                    }
                }

                // Call recording needs the microphone and the phone state; it is switched on only when both are granted.
                val callPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
                    val ok = result[Manifest.permission.RECORD_AUDIO] != false && result[Manifest.permission.READ_PHONE_STATE] != false
                    if (ok) vm.updateCallRecording(true) else vm.message = "Microphone and phone permissions are required to record calls"
                }
                val onCallRecordingChange = { enabled: Boolean ->
                    if (!enabled) {
                        vm.updateCallRecording(false)
                    } else {
                        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_PHONE_STATE)
                        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
                        val missing = wanted.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
                        if (missing.isEmpty()) vm.updateCallRecording(true) else callPermissions.launch(missing.toTypedArray())
                    }
                }

                // Importing the phone's own call recordings needs read access to audio files; the phone
                // state is optional and only lets the import run right after a call instead of on next launch.
                val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
                val importPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
                    if (result[audioPermission] != false) vm.updateCallImport(true)
                    else vm.message = "Access to audio files is required to import call recordings"
                }
                val onCallImportChange = { enabled: Boolean ->
                    if (!enabled) {
                        vm.updateCallImport(false)
                    } else {
                        val wanted = listOf(audioPermission, Manifest.permission.READ_PHONE_STATE)
                        val missing = wanted.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
                        if (missing.isEmpty()) vm.updateCallImport(true) else importPermissions.launch(missing.toTypedArray())
                    }
                }

                BackHandler(enabled = vm.screen != Screen.Record) { vm.back() }

                LaunchedEffect(vm.message) {
                    vm.message?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                        vm.message = null
                    }
                }

                Box(Modifier.fillMaxSize().background(BackgroundBrush).systemBarsPadding()) {
                    when (vm.screen) {
                        Screen.Record -> RecordScreen(vm, onRecordClick)
                        Screen.Library -> LibraryScreen(vm)
                        Screen.Settings -> SettingsScreen(vm, onCallRecordingChange, onCallImportChange)
                        is Screen.Details -> vm.currentTrack?.let { TrackScreen(vm, it) }
                    }
                    if (vm.busy) {
                        Box(
                            Modifier.fillMaxSize().background(Color(0x99000000)).clickable(enabled = false) {},
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                }
            }
        }
    }
}
