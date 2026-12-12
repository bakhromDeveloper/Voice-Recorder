package uz.bakhrom.voicerecorder

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.telephony.TelephonyManager

/**
 * Finds call recordings made by the phone's built-in recorder. Phones that ship one (for
 * example Samsung in many regions) record the call line itself, so both sides are clear —
 * something an ordinary app cannot do. They save into a "Call" folder (Samsung:
 * Recordings/Call) that is indexed by MediaStore.
 */
object SystemCallRecordings {
    data class Recording(val id: String, val uri: Uri, val title: String, val addedAtMs: Long)

    fun findNew(context: Context, sinceSeconds: Long, alreadyImported: Set<String>): List<Recording> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val pathColumn = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATE_ADDED)
        val result = ArrayList<Recording>()
        context.contentResolver.query(
            collection, projection,
            "$pathColumn LIKE ? AND ${MediaStore.Audio.Media.DATE_ADDED} >= ?",
            arrayOf("%Call/%", sinceSeconds.toString()),
            "${MediaStore.Audio.Media.DATE_ADDED} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0).toString()
                if (id in alreadyImported) continue
                val name = c.getString(1)?.substringBeforeLast('.')?.ifBlank { null } ?: "Call recording"
                result += Recording(id, ContentUris.withAppendedId(collection, c.getLong(0)), name, c.getLong(2) * 1000)
            }
        }
        return result
    }
}

/** Declared in the manifest: when a call ends, schedules [CallImportJob] even if the app is not running. */
class CallEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) != TelephonyManager.EXTRA_STATE_IDLE) return
        val studio = (context.applicationContext as App).studio
        if (!studio.callImportEnabled) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, CallImportJob::class.java))
            .setMinimumLatency(3_000)       // give the phone app time to finish writing the file
            .setOverrideDeadline(15_000)
            .build()
        context.getSystemService(JobScheduler::class.java).schedule(job)
    }

    companion object {
        private const val JOB_ID = 100
    }
}

/** Imports the new recording in the background; retries a few times while the file is still being indexed. */
class CallImportJob : JobService() {
    private val handler = Handler(Looper.getMainLooper())
    private var cancelled = false

    override fun onStartJob(params: JobParameters): Boolean {
        cancelled = false
        attempt(params, 1)
        return true
    }

    private fun attempt(params: JobParameters, number: Int) {
        if (cancelled) return
        (application as App).studio.importSystemCallRecordings { imported ->
            if (imported > 0 || number >= MAX_ATTEMPTS) jobFinished(params, false)
            else handler.postDelayed({ attempt(params, number + 1) }, RETRY_DELAY_MS)
        }
    }

    override fun onStopJob(params: JobParameters): Boolean {
        cancelled = true
        handler.removeCallbacksAndMessages(null)
        return false
    }

    companion object {
        private const val MAX_ATTEMPTS = 5
        private const val RETRY_DELAY_MS = 4_000L
    }
}
