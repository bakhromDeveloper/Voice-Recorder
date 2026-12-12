package uz.bakhrom.app.voicerecorder

import android.app.Application

class App : Application() {
    lateinit var studio: Studio
        private set

    override fun onCreate() {
        super.onCreate()
        studio = Studio(this)
    }
}
