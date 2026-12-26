package com.goreecloud.memos

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** A new memo from the quick settings, above whatever is open. On a locked phone it asks to unlock first. */
class NewMemoTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; label = getString(R.string.new_memo) }?.updateTile()
    }

    override fun onClick() { if (isLocked) unlockAndRun(::write) else write() }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun write() {
        val intent = Go.sheet(this, false)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
    }
}
