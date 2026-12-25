package com.eurekatv.app

import android.app.Application
import com.eurekatv.app.data.SettingsRepository

class EurekaTvApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
    }
}
