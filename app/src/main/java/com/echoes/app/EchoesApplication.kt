package com.echoes.app

import android.app.Application
import com.echoes.app.di.AppContainer

class EchoesApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
