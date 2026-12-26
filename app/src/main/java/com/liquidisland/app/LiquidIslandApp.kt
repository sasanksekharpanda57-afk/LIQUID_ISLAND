package com.liquidisland.app

import android.app.Application
import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.data.ModuleSettingsRepository
import com.liquidisland.app.data.PillConfigRepository
import com.liquidisland.app.data.ReminderRepository
import com.liquidisland.app.util.SafeLog

class LiquidIslandApp : Application() {

    lateinit var pillConfigRepository: PillConfigRepository
        private set

    lateinit var moduleSettingsRepository: ModuleSettingsRepository
        private set

    lateinit var reminderRepository: ReminderRepository
        private set

    override fun onCreate() {
        super.onCreate()
        pillConfigRepository = PillConfigRepository(applicationContext)
        moduleSettingsRepository = ModuleSettingsRepository(applicationContext)
        reminderRepository = ReminderRepository(applicationContext)
        IslandStateHolder.init(
            context = applicationContext,
            pillConfigRepository = pillConfigRepository,
            moduleSettingsRepository = moduleSettingsRepository,
            reminderRepository = reminderRepository
        )
        SafeLog.d("App", "LiquidIslandApp initialized")
    }
}
