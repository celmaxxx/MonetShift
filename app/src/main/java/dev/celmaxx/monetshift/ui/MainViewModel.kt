package dev.celmaxx.monetshift.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.celmaxx.monetshift.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val repo = ModeRepository(ctx)
    private val engine = ModeEngine(ctx, repo)

    var modes by mutableStateOf(repo.modes())
        private set
    var activeId by mutableStateOf(repo.activeId())
        private set
    var options by mutableStateOf(repo.options())
        private set
    var token by mutableStateOf(repo.token())
        private set
    var preflight by mutableStateOf<Preflight?>(null)
        private set
    var log by mutableStateOf(repo.lastLog())
        private set
    var busy by mutableStateOf(false)
        private set
    var hasBackup by mutableStateOf(repo.hasBackup())
        private set
    var editing by mutableStateOf<Mode?>(null)

    init { checkRoot() }

    fun checkRoot() {
        viewModelScope.launch { preflight = engine.preflight() }
    }

    fun apply(id: String, forceDry: Boolean = false) {
        if (busy) return
        AppScope.scope.launch(Dispatchers.Main) {
            busy = true
            val o = if (forceDry) options.copy(dryRun = true) else options
            val r = engine.apply(id, o)
            log = r.log; activeId = repo.activeId(); hasBackup = repo.hasBackup(); busy = false
        }
    }

    fun restore() {
        if (busy) return
        AppScope.scope.launch(Dispatchers.Main) {
            busy = true
            val r = engine.restore(options)
            log = r.log; activeId = repo.activeId(); busy = false
        }
    }

       @JvmName("applyOptions")
    fun setOptions(o: ApplyOptions) { options = o; repo.setOptions(o) }

    @JvmName("applyToken")
    fun setToken(t: String) { token = t; repo.setToken(t) }

    fun startNew() { editing = Mode(id = "m${System.currentTimeMillis()}", name = "") }
    fun startEdit(m: Mode) { editing = m }

    fun importImage(uri: Uri, slot: String) {
        val m = editing ?: return
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { repo.importImage(uri, m.id, slot) }
            val cur = editing ?: m
            editing = if (slot == "home") cur.copy(homePath = path) else cur.copy(lockPath = path)
        }
    }

    /** returns an error string, or null on success */
    fun saveEditing(): String? {
        val m = editing ?: return null
        val hex = m.seedHex.uppercase()
        if (m.name.isBlank()) return "name is required"
        if (!isValidHex(hex)) return "seed must be 6 hex digits (RRGGBB)"
        if (m.target != WallpaperTarget.NONE && m.homePath == null && m.lockPath == null)
            return "pick an image or set wallpaper target to NONE"
        repo.upsert(m.copy(seedHex = hex)); modes = repo.modes(); editing = null
        return null
    }

    fun deleteEditing() {
        val m = editing ?: return
        repo.delete(m.id); modes = repo.modes(); editing = null
    }
}
