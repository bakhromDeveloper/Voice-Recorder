package uz.bakhrom.app.voicerecorder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Foreground service that keeps the process alive while a recording or playback is running,
 * so both continue with the app in the background or the screen off. When call recording is
 * switched on it also stays up to watch the phone state and start / stop a recording with
 * each call. The audio work itself lives in [Studio]; this service mirrors its state into
 * an ongoing notification.
 */
class SessionService : Service() {

    private val studio: Studio get() = (application as App).studio

    override fun onBind(intent: Intent?): IBinder? = null

    private var watchingCalls = false
    private val phoneStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
                TelephonyManager.EXTRA_STATE_OFFHOOK -> studio.onCallStarted()   // call answered or dialing
                TelephonyManager.EXTRA_STATE_IDLE -> studio.onCallEnded()
            }
        }
    }

    private fun watchCalls(enable: Boolean) {
        if (enable == watchingCalls) return
        if (enable) {
            ContextCompat.registerReceiver(
                this, phoneStateReceiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
        } else {
            unregisterReceiver(phoneStateReceiver)
        }
        watchingCalls = enable
    }

    override fun onDestroy() {
        watchCalls(false)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RECORDING -> if (studio.recording) studio.toggleRecording()
            ACTION_PAUSE -> if (studio.playing) studio.togglePlayback()
        }
        val recording = studio.recording
        val playing = studio.playing
        val calls = studio.callRecordingEnabled
        // The service has to enter the foreground before it may stop itself again.
        val type = when {
            Build.VERSION.SDK_INT < 30 -> 0
            recording || calls -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }
        val started = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(recording, playing), type)
        }.isSuccess
        watchCalls(started && calls)
        if (!started || (!recording && !playing && !calls)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(recording: Boolean, playing: Boolean): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Recording and playback", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), immutable)
        val action = if (recording) ACTION_STOP_RECORDING else ACTION_PAUSE
        val actionIntent = PendingIntent.getService(this, 1, Intent(this, SessionService::class.java).setAction(action), immutable)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(if (recording) android.R.drawable.ic_btn_speak_now else android.R.drawable.ic_media_play)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
        if (recording) {
            builder.setContentTitle(if (studio.callSession) "Recording call" else "Recording")
                .setContentText("Tap to return to the recorder")
                .setWhen(studio.recordingStartedAt)
                .setUsesChronometer(true)
                .addAction(android.R.drawable.ic_media_pause, "Stop", actionIntent)
        } else if (playing) {
            builder.setContentTitle(studio.playingTitle ?: "Playing")
                .setContentText("Playing")
                .addAction(android.R.drawable.ic_media_pause, "Pause", actionIntent)
        } else {
            builder.setContentTitle("Call recording is on")
                .setContentText("Phone calls will be recorded automatically")
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "session"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP_RECORDING = "uz.bakhrom.app.voicerecorder.STOP_RECORDING"
        private const val ACTION_PAUSE = "uz.bakhrom.app.voicerecorder.PAUSE"

        /** Starts, updates or stops the service to match the current recording / playback state. */
        fun sync(context: Context) {
            val studio = (context.applicationContext as App).studio
            val intent = Intent(context, SessionService::class.java)
            // Watching for calls needs a microphone-type foreground service, which Android refuses without the permission.
            val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (studio.recording || studio.playing || (studio.callRecordingEnabled && micGranted)) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}
