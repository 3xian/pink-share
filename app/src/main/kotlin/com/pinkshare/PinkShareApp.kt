package com.pinkshare

import android.app.Application
import com.pinkshare.data.ShareController

class PinkShareApp : Application() {

    lateinit var controller: ShareController
        private set

    override fun onCreate() {
        super.onCreate()
        controller = ShareController(this)
    }
}
