package com.example.fgoscanner

import android.app.Application
import com.example.fgoscanner.data.LocalStore

class FgoScannerApp : Application() {
    lateinit var store: LocalStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = LocalStore(this)
        instance = this
    }

    companion object {
        @Volatile
        lateinit var instance: FgoScannerApp
            private set
    }
}
