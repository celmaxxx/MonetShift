package dev.celmaxx.monetshift

import org.json.JSONObject

/**
 * Reads/merges/writes Settings.Secure "theme_customization_overlay_packages" (a JSON string).
 * Unrelated keys (fonts, icon packs, clock, etc.) are preserved; only the palette keys are touched.
 */
class MonetController(private val root: RootShell, private val log: (String) -> Unit) {

    companion object {
        const val SETTING = "theme_customization_overlay_packages"
        const val K_PALETTE = "android.theme.customization.system_palette"
        const val K_ACCENT = "android.theme.customization.accent_color"
        const val K_SOURCE = "android.theme.customization.color_source"
        const val K_STYLE = "android.theme.customization.theme_style"
        const val K_TS = "_applied_timestamp"
    }

    private fun shq(s: String) = "'" + s.replace("'", "'\\''") + "'"

    suspend fun readCurrent(): String? {
        val r = root.read("settings get secure $SETTING")
        val s = r.out.trim()
        return if (!r.ok || s.isEmpty() || s == "null") null else s
    }

    fun merge(existing: String?, mode: Mode): String {
        val o = try { JSONObject(existing ?: "{}") } catch (_: Exception) { JSONObject() }
        when (mode.colorSource) {
            ColorSource.PRESET -> {
                o.put(K_PALETTE, mode.seedHex.uppercase())
                o.put(K_ACCENT, mode.seedHex.uppercase())
                o.put(K_SOURCE, "preset")
            }
            ColorSource.WALLPAPER -> {
                o.remove(K_PALETTE); o.remove(K_ACCENT)
                o.put(K_SOURCE, if (mode.target == WallpaperTarget.LOCK) "lock_wallpaper" else "home_wallpaper")
            }
        }
        o.put(K_STYLE, mode.style.name)
        o.put(K_TS, System.currentTimeMillis())   // changes the value so observers always fire
        return o.toString()
    }

    suspend fun apply(mode: Mode): Boolean {
        val merged = merge(readCurrent(), mode)
        return write(merged)
    }

    suspend fun write(json: String): Boolean = root.exec("settings put secure $SETTING ${shq(json)}").ok
    suspend fun clear(): Boolean = root.exec("settings delete secure $SETTING").ok
}
