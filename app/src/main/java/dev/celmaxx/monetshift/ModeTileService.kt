package dev.celmaxx.monetshift

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** tap = cycle to the next mode, long-press = open the app */
class ModeTileService : TileService() {

    override fun onStartListening() = refresh()

    override fun onClick() {
        val app = applicationContext
        val repo = ModeRepository(app)
        val next = repo.nextModeId()
        qsTile?.apply { state = Tile.STATE_UNAVAILABLE; subtitle = "applying..."; updateTile() }
        AppScope.scope.launch {
            ModeEngine(app, repo).apply(next)
            withContext(Dispatchers.Main) { refresh() }
        }
    }

    private fun refresh() {
        val repo = ModeRepository(applicationContext)
        val active = repo.find(repo.activeId())
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "Mode"
            subtitle = active?.name ?: "tap to switch"
            updateTile()
        }
    }
}
