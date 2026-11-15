package com.mohsinmomin440.auraauth

import android.app.Application
import com.mohsinmomin440.auraauth.data.SettingsRepository

/**
 * Application entry point. Initializes the encrypted settings store so the theme and
 * lock configuration are available before the first frame.
 */
class AuraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsRepository.init(this)
    }
}
