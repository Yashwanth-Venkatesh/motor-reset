package com.test.motorReset

import android.app.Application
import com.google.firebase.database.FirebaseDatabase

class MotorResetApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Cache data locally so the app works offline and syncs on reconnect
        FirebaseDatabase.getInstance().setPersistenceEnabled(true)
    }
}
