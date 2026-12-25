package com.nexor.vpn

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

class WireGuardController(
    context: Context,
    private val onTunnelState: (Tunnel.State) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    // Defer native library loading until the user starts a tunnel so unsupported devices fail gracefully.\n    private val backend: GoBackend by lazy { GoBackend(context.applicationContext) }

    private val tunnel = object : Tunnel {
        override fun getName(): String = "NexorVPN"
        override fun onStateChange(newState: Tunnel.State) {
            main.post { onTunnelState(newState) }
        }
    }

    fun connect(profile: WireGuardProfile, onFinished: (Result<NodeMetrics>) -> Unit) {
        worker.execute {
            var tunnelStarted = false
            try {
                val config = WireGuardConfigInspector.parse(profile.configText)
                val attemptStartedAt = System.currentTimeMillis() - 2000L
                backend.setState(tunnel, Tunnel.State.UP, config)
                tunnelStarted = true

                val metrics = runCatching { NetworkQualityProbe.measure() }
                    .getOrDefault(NodeMetrics())

                if (!waitForRecentHandshake(attemptStartedAt, 12_000L)) {
                    throw IllegalStateException("Сервер не подтвердил WireGuard-рукопожатие. Проверь источник или выбери другой профиль.")
                }

                main.post { onFinished(Result.success(metrics)) }
            } catch (e: Exception) {
                if (tunnelStarted) {
                    runCatching { backend.setState(tunnel, Tunnel.State.DOWN, null) }
                }
                val message = when (e) {
                    is IllegalArgumentException -> e.message ?: "Конфигурация не прошла проверку."
                    is IllegalStateException -> e.message ?: "Не удалось подтвердить соединение."
                    else -> "WireGuard не смог установить соединение. Проверь конфигурацию и сеть."
                }
                main.post { onFinished(Result.failure(IllegalStateException(message))) }
            } catch (_: LinkageError) {
                if (tunnelStarted) {
                    runCatching { backend.setState(tunnel, Tunnel.State.DOWN, null) }
                }
                main.post {
                    onFinished(Result.failure(IllegalStateException("Не удалось загрузить библиотеку WireGuard для этого устройства.")))
                }
            }
        }
    }

    private fun waitForRecentHandshake(attemptStartedAt: Long, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val statistics = backend.getStatistics(tunnel)
            val freshHandshake = statistics.peers().any { peerKey ->
                val peerStats = statistics.peer(peerKey)
                peerStats != null && peerStats.latestHandshakeEpochMillis() >= attemptStartedAt
            }
            if (freshHandshake) return true
            Thread.sleep(500L)
        }
        return false
    }

    fun disconnect(onFinished: (Result<Unit>) -> Unit = {}) {
        worker.execute {
            try {
                if (backend.getState(tunnel) == Tunnel.State.UP) {
                    backend.setState(tunnel, Tunnel.State.DOWN, null)
                }
                main.post { onFinished(Result.success(Unit)) }
            } catch (_: Exception) {
                main.post {
                    onFinished(Result.failure(IllegalStateException("Не удалось корректно остановить VPN.")))
                }
            }
        }
    }

    fun shutdown() {
        worker.shutdown()
    }
}
