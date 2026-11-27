package kr.ecampus.agent

import android.app.Application
import kr.ecampus.agent.data.sync.SyncWorker

class SejongPulseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SyncWorker.ensureChannels(this)
    }
}
