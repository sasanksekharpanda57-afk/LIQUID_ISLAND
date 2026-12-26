package com.liquidisland.app

import android.app.Application
import com.liquidisland.app.data.MediaSessionRepository
import com.liquidisland.app.data.PillConfigRepository
import com.liquidisland.app.util.SafeLog

class LiquidIslandApp : Application() {

    lateinit var pillConfigRepository: PillConfigRepository
        private set

    override fun onCreate() {
        super.onCreate()
        pillConfigRepository = PillConfigRepository(applicationContext)
        MediaSessionRepository.init(applicationContext)
        SafeLog.d("App", "LiquidIslandApp initialized")
    }
}
