package io.github.quietflow.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import io.github.quietflow.protocol.ConnectionStatus
import io.github.quietflow.protocol.DeviceCapability
import io.github.quietflow.protocol.NoiseControlMode

class NoiseModeTileService : TileService() {

    private var boundService: HeadsetService? = null
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            boundService = (service as? HeadsetService.LocalBinder)?.getService()
            renderTile()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
            renderTile()
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        val intent = Intent(this, HeadsetService::class.java)
        isBound = bindService(intent, connection, Context.BIND_AUTO_CREATE)
        renderTile()
    }

    override fun onStopListening() {
        if (isBound) {
            try {
                unbindService(connection)
            } catch (_: IllegalArgumentException) {
            }
            isBound = false
        }
        boundService = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val service = boundService
        val state = service?.headsetState?.value
        if (service != null && state?.connectionStatus == ConnectionStatus.CONNECTED) {
            if (DeviceCapability.NOISE_CONTROL in state.capabilities) {
                val cycle = listOf(
                    NoiseControlMode.DEEP_ANC,
                    NoiseControlMode.WIND_REDUCTION,
                    NoiseControlMode.AMBIENT,
                    NoiseControlMode.OFF,
                )
                val next = cycle[(cycle.indexOf(state.noiseMode) + 1) % cycle.size]
                service.setNoiseMode(next)
                renderTile(overrideMode = next)
            } else {
                val nextGame = !state.gameModeEnabled
                service.setGameMode(nextGame)
                renderTile(overrideGame = nextGame)
            }
        } else {
            val intent = Intent(this, HeadsetService::class.java).apply {
                action = HeadsetService.ACTION_CYCLE_NOISE_MODE
            }
            ContextCompat.startForegroundService(this, intent)
        }
    }

    private fun renderTile(
        overrideMode: NoiseControlMode? = null,
        overrideGame: Boolean? = null,
    ) {
        val tile = qsTile ?: return
        val state = boundService?.headsetState?.value
        if (state == null || state.connectionStatus != ConnectionStatus.CONNECTED) {
            tile.state = Tile.STATE_INACTIVE
            tile.label = state?.deviceName ?: "QuietFlow"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (state?.connectionStatus == ConnectionStatus.CONNECTING) {
                    "连接中"
                } else {
                    "点击连接"
                }
            }
        } else {
            if (DeviceCapability.NOISE_CONTROL in state.capabilities) {
                val mode = overrideMode ?: state.noiseMode
                tile.state = if (mode == NoiseControlMode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
                tile.label = mode.label
            } else {
                val game = overrideGame ?: state.gameModeEnabled
                tile.state = if (game) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = if (game) "游戏模式 开" else "游戏模式 关"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val left = state.leftBattery?.let { "左$it%" } ?: "--"
                val right = state.rightBattery?.let { "右$it%" } ?: "--"
                tile.subtitle = "$left · $right"
            }
        }
        tile.updateTile()
    }
}
