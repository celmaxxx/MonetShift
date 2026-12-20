package dev.celmaxx.monetshift

import android.app.WallpaperManager
import android.content.Context
import java.io.File

/**
 * Setting uses WallpaperManager.setStream (SET_WALLPAPER is a normal permission, no root needed and
 * it goes through the real system path so SystemUI gets the proper WallpaperColors callback).
 * Backing up the CURRENT wallpaper needs root, because apps can't read the live wallpaper file.
 */
class WallpaperApplier(
    private val ctx: Context, private val root: RootShell, private val log: (String) -> Unit
) {
    private val wm = WallpaperManager.getInstance(ctx)
    private val sysDir = "/data/system/users/0"

    /** returns true if at least one wallpaper was (or, in dry-run, would be) set */
    fun apply(mode: Mode): Boolean {
        if (mode.target == WallpaperTarget.NONE) { log("wallpaper: skipped (target NONE)"); return false }
        val home = mode.homePath?.let(::File)?.takeIf { it.isFile }
        val lock = mode.lockPath?.let(::File)?.takeIf { it.isFile }
        val jobs: List<Pair<Int, File?>> = when (mode.target) {
            WallpaperTarget.HOME -> listOf(WallpaperManager.FLAG_SYSTEM to home)
            WallpaperTarget.LOCK -> listOf(WallpaperManager.FLAG_LOCK to (lock ?: home))
            WallpaperTarget.BOTH ->
                if (lock != null) listOf(WallpaperManager.FLAG_SYSTEM to home, WallpaperManager.FLAG_LOCK to lock)
                else listOf((WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) to home)
            WallpaperTarget.NONE -> emptyList()
        }
        var any = false
        for ((flag, file) in jobs) {
            if (file == null) { log("wallpaper: no image file for flag $flag, skipped"); continue }
            set(flag, file); any = true
        }
        return any
    }

    private fun set(flag: Int, file: File) {
        if (root.dryRun) { log("[dry-run] WallpaperManager.setStream(${file.name}, which=$flag)"); return }
        file.inputStream().use { wm.setStream(it, null, true, flag) }
        log("wallpaper: set ${file.name} (which=$flag)")
    }

    suspend fun backup(dir: File) {
        val uid = ctx.applicationInfo.uid
        val slots = mapOf(
            "home" to listOf("wallpaper_orig", "wallpaper"),
            "lock" to listOf("wallpaper_lock_orig", "wallpaper_lock"),
        )
        for ((slot, names) in slots) {
            val dst = File(dir, "$slot.bak").also { it.delete() }
            val src = names.map { "$sysDir/$it" }
                .firstOrNull { root.read("test -s '$it' && echo y").out.trim() == "y" }
            if (src == null) { log("backup: no $slot wallpaper file (live wallpaper, or lock follows home)"); continue }
            val d = dst.absolutePath
            val r = root.exec("cp '$src' '$d' && chown $uid:$uid '$d' && chmod 600 '$d'")
            log(if (r.ok) "backup: $slot <- $src" else "backup: $slot FAILED: ${r.err.trim()}")
        }
    }

    fun restore(dir: File): Boolean {
        val home = File(dir, "home.bak").takeIf { it.isFile }
        val lock = File(dir, "lock.bak").takeIf { it.isFile }
        when {
            home != null && lock != null -> { set(WallpaperManager.FLAG_SYSTEM, home); set(WallpaperManager.FLAG_LOCK, lock) }
            home != null -> set(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK, home)
            lock != null -> set(WallpaperManager.FLAG_LOCK, lock)
            else -> { log("restore: no wallpaper backup files, wallpaper left alone"); return false }
        }
        return true
    }
}
