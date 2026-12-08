package com.dpbypass.tile

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dpbypass.R
import com.dpbypass.prefs.Prefs

class BypassTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE)
        val current = prefs.getBoolean(Prefs.KEY_ENABLED, Prefs.DEFAULT_ENABLED)
        prefs.edit().putBoolean(Prefs.KEY_ENABLED, !current).apply()
        updateTile()
    }

    private fun updateTile() {
        val prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE)
        val enabled = prefs.getBoolean(Prefs.KEY_ENABLED, Prefs.DEFAULT_ENABLED)
        qsTile?.apply {
            state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = getString(R.string.tile_label)
            icon = Icon.createWithResource(this@BypassTileService, R.mipmap.ic_launcher)
            updateTile()
        }
    }
}
