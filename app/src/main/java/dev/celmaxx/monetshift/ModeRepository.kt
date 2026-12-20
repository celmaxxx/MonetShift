package dev.celmaxx.monetshift

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import java.io.File

class ModeRepository(private val ctx: Context) {
    private val p = ctx.getSharedPreferences("mode_switcher", Context.MODE_PRIVATE)
    val backupDir: File get() = File(ctx.filesDir, "backup")

    fun modes(): List<Mode> {
        val raw = p.getString("modes", null) ?: return seed().also { saveAll(it) }
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { Mode.fromJson(arr.getJSONObject(it)) }
    }

    private fun saveAll(list: List<Mode>) {
        val a = JSONArray(); list.forEach { a.put(it.toJson()) }
        p.edit().putString("modes", a.toString()).apply()
    }

    fun upsert(m: Mode) {
        val l = modes().toMutableList()
        val i = l.indexOfFirst { it.id == m.id }
        if (i >= 0) l[i] = m else l.add(m)
        saveAll(l)
    }

    fun delete(id: String) = saveAll(modes().filter { it.id != id })

    /** match by id or by name, case-insensitive (so `--es mode Night` works) */
    fun find(key: String): Mode? =
        modes().firstOrNull { it.id.equals(key, true) } ?: modes().firstOrNull { it.name.equals(key, true) }

    fun nextModeId(): String {
        val l = modes(); if (l.isEmpty()) return ""
        val i = l.indexOfFirst { it.id == activeId() }
        return l[(i + 1) % l.size].id
    }

    fun activeId(): String = p.getString("active", "") ?: ""
    fun setActive(id: String) = p.edit().putString("active", id).apply()

    fun options() = ApplyOptions(
        delayMs = p.getLong("delay_ms", 1500),
        reapplyOverlay = p.getBoolean("reapply", true),
        restartSystemUi = p.getBoolean("restart_ui", false),
        dryRun = p.getBoolean("dry", false),
        autoBackup = p.getBoolean("auto_backup", true),
    )

    fun setOptions(o: ApplyOptions) = p.edit()
        .putLong("delay_ms", o.delayMs).putBoolean("reapply", o.reapplyOverlay)
        .putBoolean("restart_ui", o.restartSystemUi).putBoolean("dry", o.dryRun)
        .putBoolean("auto_backup", o.autoBackup).apply()

    /** optional shared secret for broadcast/am-start triggers (empty = open) */
    fun token(): String = p.getString("token", "") ?: ""
    fun setToken(t: String) = p.edit().putString("token", t).apply()

    fun lastLog(): String = p.getString("last_log", "") ?: ""
    fun setLastLog(s: String) = p.edit().putString("last_log", s.takeLast(20_000)).apply()

    fun hasBackup(): Boolean = File(backupDir, "overlay.txt").isFile

    /** copy a picked image into app storage so it survives and is readable later */
    fun importImage(uri: Uri, modeId: String, slot: String): String {
        val dir = File(ctx.filesDir, "wallpapers").apply { mkdirs() }
        val f = File(dir, "${modeId}_$slot.img")
        ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        return f.absolutePath
    }

    private fun seed() = listOf(
        Mode("default", "default", target = WallpaperTarget.NONE, seedHex = "6750A4",
            style = ThemeStyle.TONAL_SPOT, colorSource = ColorSource.WALLPAPER),
        Mode("focus", "focus", seedHex = "1E88E5", style = ThemeStyle.TONAL_SPOT, colorSource = ColorSource.PRESET),
        Mode("night", "night", seedHex = "7E57C2", style = ThemeStyle.VIBRANT, colorSource = ColorSource.PRESET),
        Mode("custom", "custom", seedHex = "E91E63", style = ThemeStyle.EXPRESSIVE, colorSource = ColorSource.PRESET),
    )
}
