package com.stormneogeo.emulator

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.data.StormEcosystemProfileSync
import com.stormneogeo.emulator.ui.theme.AppOrientationManager
import com.stormneogeo.emulator.ui.theme.AppThemeManager
import com.stormneogeo.emulator.data.StormUserStorage

class StormNeogeoApplication : Application() {
    companion object {
        const val NOTIFICATION_CHANNEL_ID_APP_UPDATES = "channel_app_updates"

        @Volatile
        lateinit var instance: StormNeogeoApplication
            private set

        /** Resolves a string resource honoring the in-app selected locale from any thread or service. */
        fun appString(@StringRes resId: Int, vararg formatArgs: Any): String {
            val ctx = localizedContext()
            return if (formatArgs.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *formatArgs)
        }

        fun localizedContext(): Context {
            val app = instance
            val appLocales = AppCompatDelegate.getApplicationLocales()
            val locale = if (!appLocales.isEmpty) appLocales[0] else null
            if (locale == null) return app
            val conf = Configuration(app.resources.configuration)
            conf.setLocales(LocaleList(locale))
            return app.createConfigurationContext(conf)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        NeogeoPrefs.init(this)
        StormUserStorage.ensureAndMigrateAsync(this)
        AppOrientationManager.registerLifecycleCallbacks(this)
        AppThemeManager.init(this)
        StormEcosystemProfileSync.syncFromDisk(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val updatesChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID_APP_UPDATES,
                getString(R.string.update_notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(updatesChannel)
        }
    }
}
