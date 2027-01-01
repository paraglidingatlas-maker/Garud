package com.paraglidingatlas.garud

import android.app.Application
import com.paraglidingatlas.garud.data.Lang

/** Wave 8, 8.6: the language is set before any screen, service or spoken line is made. */
class GarudApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.load(this)
        com.paraglidingatlas.garud.record.DueAlarm.install() // Step 25
    }
}
