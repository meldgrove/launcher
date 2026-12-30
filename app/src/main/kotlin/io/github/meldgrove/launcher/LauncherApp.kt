package io.github.meldgrove.launcher

import android.app.Application
import android.content.res.Configuration

class LauncherApp : Application() {
    lateinit var store: Store
        private set
    lateinit var repository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        repository = AppRepository(this, store)
        repository.start()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // App names and their order depend on the language.
        repository.reload()
    }
}
