package dev.celmaxx.monetshift

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

data class ShellResult(
    val cmd: String, val code: Int, val out: String, val err: String, val dry: Boolean = false
) {
    val ok get() = code == 0
}

/**
 * Thin `su -c <cmd>` wrapper (KernelSU Next Legacy compatible: the command is one argv element,
 * so quoting is handled by su's shell, not by us).
 *  - read():  always executes (used for state reads that merging depends on)
 *  - exec():  mutating command; in dryRun mode it is only logged, never run
 * code -1 = su missing, -2 = timeout.
 */
class RootShell(var dryRun: Boolean = false, private val log: (String) -> Unit = {}) {

    suspend fun read(cmd: String, timeoutMs: Long = 10_000) = run(cmd, timeoutMs, mutating = false)
    suspend fun exec(cmd: String, timeoutMs: Long = 10_000) = run(cmd, timeoutMs, mutating = true)

    private suspend fun run(cmd: String, timeoutMs: Long, mutating: Boolean): ShellResult =
        withContext(Dispatchers.IO) {
            if (mutating && dryRun) {
                log("[dry-run] su -c $cmd")
                return@withContext ShellResult(cmd, 0, "", "", dry = true)
            }
            if (mutating) log("$ su -c $cmd")
            try {
                val p = ProcessBuilder("su", "-c", cmd).start()
                p.outputStream.close()
                val out = StringBuilder()
                val err = StringBuilder()
                val t1 = thread(isDaemon = true) { out.append(p.inputStream.bufferedReader().readText()) }
                val t2 = thread(isDaemon = true) { err.append(p.errorStream.bufferedReader().readText()) }
                if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                    p.destroyForcibly()
                    return@withContext ShellResult(cmd, -2, "", "timeout after ${timeoutMs}ms")
                }
                t1.join(1000); t2.join(1000)
                val r = ShellResult(cmd, p.exitValue(), out.toString(), err.toString())
                if (!r.ok && mutating) log("  -> exit ${r.code}: ${r.err.trim()}")
                r
            } catch (e: IOException) {
                ShellResult(cmd, -1, "", e.message ?: "su failed to start")
            }
        }
}
