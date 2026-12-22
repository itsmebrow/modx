package com.example

import android.app.Application

/** Keep the existing anonymous installation identity separate from account login. */
class CineflixApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DevicePresence.install(this)
    }
}
