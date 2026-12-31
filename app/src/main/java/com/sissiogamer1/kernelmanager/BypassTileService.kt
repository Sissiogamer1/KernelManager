package com.sissiogamer1.kernelmanager

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (busy) return
        busy = true
        scope.launch {
            try {
                val cached = status
                if (cached != null && !cached.supported) {
                    openApp()
                    return@launch
                }
                val current = withContext(Dispatchers.IO) {
                    loadBypassStatus(TILE_ROOT_TIMEOUT_MS)
                }
                status = current
                if (!current.supported) {
                    render(current)
                    openApp()
                    return@launch
                }
                val result = withContext(Dispatchers.IO) {
                    setBypassCharging(!current.enabled, TILE_ROOT_TIMEOUT_MS)
                }
                val updated = withContext(Dispatchers.IO) {
                    loadBypassStatus(TILE_ROOT_TIMEOUT_MS)
                }
                status = updated
                render(updated)
                if (result.isFailure) {
                    val message = result.exceptionOrNull()?.message
                        ?: getString(R.string.tile_bypass_error)
                    Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Bypass toggle failed", e)
                Toast.makeText(
                    applicationContext,
                    e.message ?: getString(R.string.tile_bypass_error),
                    Toast.LENGTH_SHORT,
                ).show()
            } finally {
                busy = false
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        if (busy) return
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    loadBypassStatus(TILE_ROOT_TIMEOUT_MS)
                }
                if (!busy) {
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
            !current.supported -> R.string.tile_bypass_unavailable
            current.enabled && current.active -> R.string.tile_bypass_paused
            current.enabled -> R.string.tile_bypass_on
            else -> R.string.tile_bypass_off
        }
        tile.state = if (current.supported && current.enabled) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(subtitle)
        }
        tile.updateTile()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private const val TAG = "BypassTileService"
        private const val TILE_ROOT_TIMEOUT_MS = 4_000L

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
