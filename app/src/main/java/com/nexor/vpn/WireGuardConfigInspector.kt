package com.nexor.vpn

import com.wireguard.config.Config
import java.io.ByteArrayInputStream
import java.util.UUID

object WireGuardConfigInspector {
    private const val MAX_CONFIG_BYTES = 64 * 1024

    fun parse(raw: String): Config {
        val bytes = raw.toByteArray(Charsets.UTF_8)
        require(bytes.isNotEmpty() && bytes.size <= MAX_CONFIG_BYTES) {
            "Конфигурация пустая или слишком большая."
        }
        require(raw.indexOf(0.toChar()) < 0) { "Конфигурация содержит недопустимые символы." }

        val config = try {
            Config.parse(ByteArrayInputStream(bytes))
        } catch (_: Exception) {
            throw IllegalArgumentException("Файл не является корректной конфигурацией WireGuard.")
        }

        val iface = config.getInterface()
        require(iface.getAddresses().isNotEmpty()) {
            "В конфигурации не указан адрес VPN-интерфейса."
        }
        require(iface.getDnsServers().isNotEmpty()) {
            "В конфигурации не указан DNS-сервер."
        }
        require(iface.getIncludedApplications().isEmpty() &&
                iface.getExcludedApplications().isEmpty()) {
            "Профили с правилами отдельных приложений пока не поддерживаются."
        }
        require(config.getPeers().size == 1) {
            "Для этой версии требуется ровно один WireGuard peer."
        }

        val peer = config.getPeers().single()
        require(peer.getEndpoint().isPresent) {
            "В конфигурации не указан адрес сервера."
        }

        val routes = peer.getAllowedIps()
        val hasIpv4Default = routes.any { route ->
            route.getMask() == 0 &&
                route.getAddress().getAddress().size == 4 &&
                route.getAddress().getAddress().all { it == 0.toByte() }
        }
        val hasIpv6Default = routes.any { route ->
            route.getMask() == 0 &&
                route.getAddress().getAddress().size == 16 &&
                route.getAddress().getAddress().all { it == 0.toByte() }
        }
        require(hasIpv4Default && hasIpv6Default) {
            "Нужны маршруты IPv4 и IPv6 по умолчанию. Профиль без них может допускать утечки трафика."
        }
        return config
    }

    fun createProfile(name: String, source: String, raw: String): WireGuardProfile {
        parse(raw)
        val displayName = name.trim().ifBlank { "WireGuard " + System.currentTimeMillis() }.take(48)
        return WireGuardProfile(
            id = UUID.randomUUID().toString(),
            name = displayName,
            source = source.take(512),
            configText = raw
        )
    }
}
