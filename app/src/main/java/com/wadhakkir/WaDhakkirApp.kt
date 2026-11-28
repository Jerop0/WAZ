package com.wadhakkir

import android.app.Application
import com.wadhakkir.core.di.AppContainer

class WaDhakkirApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
