package io.github.meldgrove.launcher

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList

class LauncherApp : Application() {
    lateinit var store: Store
        private set
    lateinit var repository: AppRepository
        private set

    private lateinit var locales: LocaleList

    override fun onCreate() {
        super.onCreate()
        locales = resources.configuration.locales
        store = Store(this)
        repository = AppRepository(this, store)
        repository.start()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // App names and their order depend on the language, on nothing else here.
        if (newConfig.locales == locales) return
        locales = newConfig.locales
        repository.reload()
    }
}
