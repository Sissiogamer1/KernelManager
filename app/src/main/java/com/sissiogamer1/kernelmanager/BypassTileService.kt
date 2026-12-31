package com.sissiogamer1.kernelmanager

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BypassTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var status: BypassStatus? = null
    private var busy = false
    private var generation = 0
    private val stateListener: (BypassStatus) -> Unit = { updated ->
        if (!busy) {
            generation++
            status = updated
            render(updated)
        }
    }

    override fun onCreate() {
        super.onCreate()
        BypassStateStore.addListener(stateListener)
    }

    override fun onStartListening() {
        super.onStartListening()
        if (!busy) {
            BypassStateStore.load()?.let { cached ->
                status = cached
                render(cached)
            }
        }
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (busy) return
        busy = true
        val clickGeneration = ++generation
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    toggleBypassCharging(TILE_ROOT_TIMEOUT_MS)
                }
                if (clickGeneration != generation) return@launch
                result.onSuccess { updated ->
                    BypassStateStore.update(updated)
                    status = updated
                    render(updated)
                }.onFailure { error ->
                    val message = error.message ?: getString(R.string.tile_bypass_error)
                    Log.w(TAG, "Bypass toggle failed: $message")
                    renderError(message)
                    Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Bypass toggle failed", e)
                val message = e.message ?: getString(R.string.tile_bypass_error)
                renderError(message)
                Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }

    override fun onDestroy() {
        BypassStateStore.removeListener(stateListener)
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        if (busy) return
        val refreshGeneration = ++generation
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    loadBypassStatus(TILE_ROOT_TIMEOUT_MS)
                }
                if (updated != null) {
                    BypassStateStore.update(updated)
                }
                if (!busy && refreshGeneration == generation && updated != null) {
                    status = updated
                    render(updated)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Bypass state refresh failed", e)
            }
        }
    }

    private fun render(current: BypassStatus) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_bypass_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_bypass_tile)
        val subtitle = when {
            !current.supported -> R.string.tile_bypass_unsupported_kernel
            current.enabled && current.active -> R.string.tile_bypass_paused
            current.enabled -> R.string.tile_bypass_on
            else -> R.string.tile_bypass_off
        }
        tile.state = if (current.enabled) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(subtitle)
        }
        tile.updateTile()
    }

    private fun renderError(message: String) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_bypass_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_bypass_tile)
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = message.lineSequence().firstOrNull()?.take(48).orEmpty()
        }
        tile.updateTile()
    }

    companion object {
        private const val TAG = "BypassTileService"
        private const val TILE_ROOT_TIMEOUT_MS = 15_000L

        fun requestRefresh(context: Context) {
            try {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, BypassTileService::class.java),
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to request tile refresh", e)
            }
        }
    }
}
