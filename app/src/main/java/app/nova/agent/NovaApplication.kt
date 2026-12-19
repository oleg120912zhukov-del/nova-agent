package app.nova.agent

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class NovaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@NovaApplication)
            modules(module { single { AppDependencies() } })
        }
    }
}

class AppDependencies
