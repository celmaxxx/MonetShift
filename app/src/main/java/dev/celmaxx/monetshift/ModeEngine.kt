package dev.celmaxx.monetshift

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** process-wide scope so tile / receiver work survives its caller going away */
object AppScope { val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default) }

class ModeEngine(private val ctx: Context, private val repo: ModeRepository) {

    companion object {
        private val lock = Mutex()
        private const val NONE_MARK = "__NONE__"
        private const val TAG = "MonetShift"
    }

    // ---------- pre-flight ----------
    suspend fun preflight(root: RootShell = RootShell()): Preflight {
        val problems = mutableListOf<String>()
        val sdk = Build.VERSION.SDK_INT
        if (sdk < 31) problems += "android 12+ required (sdk 31), this is sdk $sdk"
        val id = root.read("id", 30_000)   // generous: first call may show the KernelSU grant prompt
        val rootOk = id.ok && id.out.contains("uid=0")
        if (!rootOk) problems += when (id.code) {
            -1 -> "su not found: ${id.err}"
            -2 -> "su timed out: approve the request in the KernelSU Next manager"
            else -> "su refused (${id.code}): ${(id.out + id.err).trim()} - grant this app superuser in the manager"
        }
        var selinux = "unknown"; var ksu = ""
        if (rootOk) {
            selinux = root.read("getenforce").out.trim().ifEmpty { "unknown" }
            ksu = root.read("ls -d /data/adb/ksu /data/adb/ksud 2>/dev/null").out.trim().replace('\n', ' ')
            if (!root.read("settings get secure ${MonetController.SETTING}").ok)
                problems += "cannot read secure settings through su"
            if (!root.read("ls /data/system/users/0 >/dev/null").ok)
                problems += "cannot read /data/system/users/0 (wallpaper backup will not work)"
        }
        val sctx = Regex("context=(\\S+)").find(id.out)?.groupValues?.get(1) ?: ""
        return Preflight(rootOk, id.out.trim().take(120), selinux, Build.VERSION.RELEASE, sdk,
            "ksu paths: ${ksu.ifEmpty { "none found" }} | su ctx: ${sctx.ifEmpty { "?" }}", problems)
    }

    // ---------- apply ----------
    suspend fun apply(key: String, opts: ApplyOptions = repo.options()): ApplyResult = lock.withLock {
        val sb = StringBuilder()
        val log: (String) -> Unit = { sb.appendLine(it); Log.d(TAG, it) }
        val ok = try { doApply(key, opts, log) } catch (e: Exception) { log("ERROR: ${e.message}"); false }
        ApplyResult(ok, sb.toString()).also { repo.setLastLog(it.log) }
    }

    private suspend fun doApply(key: String, opts: ApplyOptions, log: (String) -> Unit): Boolean {
        val resolved = if (key.equals("next", true)) repo.nextModeId() else key
        val mode = repo.find(resolved) ?: run { log("unknown mode '$key'"); return false }
        log("== apply '${mode.name}' (dryRun=${opts.dryRun}) ==")

        val root = RootShell(opts.dryRun, log)
        val pf = preflight(root)
        if (!pf.rootOk) {
            pf.problems.forEach { log("preflight: $it") }
            if (!opts.dryRun) return false
            log("preflight failed but dry-run continues (reads may be empty)")
        }
        val wall = WallpaperApplier(ctx, root, log)
        val monet = MonetController(root, log)

        // 1. snapshot (skip when re-applying the already-active mode so we never overwrite the real "previous" state)
        if (opts.autoBackup && repo.activeId() != mode.id) backup(root, wall, monet, log)
        else if (opts.autoBackup) log("backup: skipped (mode already active)")

        // 2. wallpaper first
        val set = withContext(Dispatchers.IO) { wall.apply(mode) }

        // 3. let wallpaper colour extraction finish so it can't clobber our override
        if (set) {
            log("waiting ${opts.delayMs} ms for wallpaper colour extraction")
            if (!opts.dryRun) delay(opts.delayMs)
        }

        // 4. material you override
        if (!monet.apply(mode)) { log("overlay write FAILED"); return false }
        if (opts.reapplyOverlay) {
            if (!opts.dryRun) delay(600)
            log("re-applying overlay (fresh timestamp)")
            monet.apply(mode)
        }

        // 5. optional, disruptive
        if (opts.restartSystemUi) {
            log("WARNING: restarting SystemUI")
            root.exec("killall com.android.systemui")
        }
        if (!opts.dryRun) repo.setActive(mode.id)
        log("done")
        return true
    }

    private suspend fun backup(root: RootShell, wall: WallpaperApplier, monet: MonetController, log: (String) -> Unit) {
        val cur = monet.readCurrent()
        if (root.dryRun) { log("[dry-run] would snapshot overlay=${cur ?: "<unset>"} + wallpaper files"); return }
        val dir = repo.backupDir.apply { mkdirs() }
        File(dir, "overlay.txt").writeText(cur ?: NONE_MARK)
        wall.backup(dir)
        log("backup: overlay + wallpapers snapshotted")
    }

    // ---------- restore ----------
    suspend fun restore(opts: ApplyOptions = repo.options()): ApplyResult = lock.withLock {
        val sb = StringBuilder()
        val log: (String) -> Unit = { sb.appendLine(it); Log.d(TAG, it) }
        val ok = try { doRestore(opts, log) } catch (e: Exception) { log("ERROR: ${e.message}"); false }
        ApplyResult(ok, sb.toString()).also { repo.setLastLog(it.log) }
    }

    private suspend fun doRestore(opts: ApplyOptions, log: (String) -> Unit): Boolean {
        val f = File(repo.backupDir, "overlay.txt")
        if (!f.isFile) { log("no backup to restore"); return false }
        log("== restore previous state (dryRun=${opts.dryRun}) ==")
        val root = RootShell(opts.dryRun, log)
        val pf = preflight(root)
        if (!pf.rootOk && !opts.dryRun) { pf.problems.forEach { log("preflight: $it") }; return false }
        val wall = WallpaperApplier(ctx, root, log)
        val monet = MonetController(root, log)
        val saved = f.readText()
        val set = withContext(Dispatchers.IO) { wall.restore(repo.backupDir) }
        if (set && !opts.dryRun) delay(opts.delayMs)
        val ok = if (saved == NONE_MARK) root.exec("settings delete secure ${MonetController.SETTING}").ok
                 else monet.write(saved)
        if (opts.restartSystemUi) root.exec("killall com.android.systemui")
        if (ok && !opts.dryRun) repo.setActive("")
        log(if (ok) "restored" else "restore FAILED")
        return ok
    }
}
