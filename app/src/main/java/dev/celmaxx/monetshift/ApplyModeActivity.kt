package dev.celmaxx.monetshift

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** invisible activity for `am start`, MacroDroid "launch activity", Tasker, etc. */
class ApplyModeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext
        val i = intent
        AppScope.scope.launch {
            val r = Triggers.handle(app, i)
            launch(Dispatchers.Main) {
                Toast.makeText(app, if (r.ok) "mode applied" else "mode failed: ${r.log.trim().lines().last()}", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }
}
