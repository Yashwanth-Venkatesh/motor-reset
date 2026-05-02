package com.test.motorReset

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.test.motorReset.data.FirebaseRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MidnightResetReceiver : BroadcastReceiver() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "com.test.motorReset.MIDNIGHT_RESET") {
            scope.launch {
                val repo = FirebaseRepository()
                repo.clearReset()
            }
        }
    }
}
