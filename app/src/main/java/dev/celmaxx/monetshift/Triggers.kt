package dev.celmaxx.monetshift

import android.content.Context
import android.content.Intent

object Triggers {
    const val ACTION_APPLY = "dev.celmaxx.monetshift.action.APPLY_MODE"
    const val ACTION_RESTORE = "dev.celmaxx.monetshift.action.RESTORE"
    const val EXTRA_MODE = "mode"        // id/name, "next", or "restore"
    const val EXTRA_TOKEN = "token"
    const val EXTRA_DRY = "dry"          // boolean
    const val EXTRA_DELAY = "delay_ms"   // long override

    suspend fun handle(ctx: Context, i: Intent): ApplyResult {
        val repo = ModeRepository(ctx)
        val t = repo.token()
        if (t.isNotEmpty() && i.getStringExtra(EXTRA_TOKEN) != t) return ApplyResult(false, "rejected: bad/missing token")
        var opts = repo.options()
        if (i.getBooleanExtra(EXTRA_DRY, false)) opts = opts.copy(dryRun = true)
        val d = i.getLongExtra(EXTRA_DELAY, -1L)
        if (d >= 0) opts = opts.copy(delayMs = d)
        val mode = i.getStringExtra(EXTRA_MODE) ?: i.data?.lastPathSegment
        val engine = ModeEngine(ctx.applicationContext, repo)
        return if (i.action == ACTION_RESTORE || mode.equals("restore", true)) engine.restore(opts)
        else if (mode.isNullOrBlank()) ApplyResult(false, "missing --es mode <name>")
        else engine.apply(mode, opts)
    }
}
