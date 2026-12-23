package com.novelarrow.phonon

import android.app.Application
import com.novelarrow.phonon.engine.PackDownloads

class PhononApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PackDownloads.initialize(this)
    }
}
