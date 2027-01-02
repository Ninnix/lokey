package org.lokey.app

import android.app.Application

class LokeyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Acceleration.start(this)
        getSystemService(android.app.NotificationManager::class.java).deleteNotificationChannel("downloads")
        Downloads.cancel(this,"model:onejev")
        Models.io.execute {
            Models.recoverUpgrades(this)
            for(suffix in listOf("",".part",".part.validator")) java.io.File(filesDir,"models/OneJev1.6-0.8B.Q4_K_M.gguf$suffix").delete()
        }
        Downloads.resume(this)
        Thread({ Languages.shared(this) }, "lokey-vocabulary").apply { priority = Thread.MIN_PRIORITY; start() }
    }
    override fun onTrimMemory(level:Int) {
        super.onTrimMemory(level)
        if(level==TRIM_MEMORY_RUNNING_LOW || level==TRIM_MEMORY_RUNNING_CRITICAL || level>=TRIM_MEMORY_BACKGROUND) ModelMemory.trim()
    }
    override fun onLowMemory() { super.onLowMemory();ModelMemory.trim() }
}
