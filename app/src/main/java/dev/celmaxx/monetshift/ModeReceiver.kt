package dev.celmaxx.monetshift

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch

class ModeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        AppScope.scope.launch {
            try { Triggers.handle(context, intent) } finally { pending.finish() }
        }
    }
}
