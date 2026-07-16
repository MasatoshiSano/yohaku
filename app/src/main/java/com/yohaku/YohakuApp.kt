package com.yohaku

import android.app.Application

class YohakuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
    }
}
