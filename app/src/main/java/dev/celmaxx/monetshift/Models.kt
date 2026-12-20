package dev.celmaxx.monetshift

import org.json.JSONObject

enum class ThemeStyle { TONAL_SPOT, VIBRANT, EXPRESSIVE, SPRITZ, RAINBOW, FRUIT_SALAD, CONTENT, MONOCHROMATIC }
enum class ColorSource { WALLPAPER, PRESET }
enum class WallpaperTarget { NONE, HOME, LOCK, BOTH }

private val HEX = Regex("^[0-9A-Fa-f]{6}$")
fun isValidHex(s: String) = HEX.matches(s)

data class Mode(
    val id: String,
    val name: String,
    val homePath: String? = null,
    val lockPath: String? = null,          // optional separate lock-screen image
    val target: WallpaperTarget = WallpaperTarget.NONE,
    val seedHex: String = "6750A4",        // RRGGBB, no '#'
    val style: ThemeStyle = ThemeStyle.TONAL_SPOT,
    val colorSource: ColorSource = ColorSource.PRESET,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name)
        .put("homePath", homePath).put("lockPath", lockPath)
        .put("target", target.name).put("seedHex", seedHex)
        .put("style", style.name).put("colorSource", colorSource.name)

    companion object {
        fun fromJson(o: JSONObject) = Mode(
            id = o.getString("id"),
            name = o.getString("name"),
            homePath = o.optString("homePath").takeIf { it.isNotEmpty() && it != "null" },
            lockPath = o.optString("lockPath").takeIf { it.isNotEmpty() && it != "null" },
            target = runCatching { WallpaperTarget.valueOf(o.optString("target")) }.getOrDefault(WallpaperTarget.NONE),
            seedHex = o.optString("seedHex", "6750A4"),
            style = runCatching { ThemeStyle.valueOf(o.optString("style")) }.getOrDefault(ThemeStyle.TONAL_SPOT),
            colorSource = runCatching { ColorSource.valueOf(o.optString("colorSource")) }.getOrDefault(ColorSource.PRESET),
        )
    }
}

data class ApplyOptions(
    val delayMs: Long = 1500,           // wallpaper -> overlay gap so wallpaper colour extraction finishes first
    val reapplyOverlay: Boolean = true, // write the overlay a 2nd time (fresh timestamp) to beat late SystemUI clobbering
    val restartSystemUi: Boolean = false, // DESTRUCTIVE-ish: kills com.android.systemui
    val dryRun: Boolean = false,
    val autoBackup: Boolean = true,
)

data class Preflight(
    val rootOk: Boolean, val idLine: String, val selinux: String,
    val androidRelease: String, val sdk: Int, val ksuHint: String, val problems: List<String>,
)

data class ApplyResult(val ok: Boolean, val log: String)
