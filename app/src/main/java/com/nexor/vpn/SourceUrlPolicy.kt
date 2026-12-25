package com.nexor.vpn

import java.net.URI
import java.util.Locale

object SourceUrlPolicy {
    private val allowedHosts = setOf(
        "github.com",
        "raw.githubusercontent.com",
        "gist.githubusercontent.com"
    )

    /**
     * Validates URL shape only. It does not fetch content, inspect code,
     * verify a signature, or certify any VPN endpoint.
     */
    fun validate(rawUrl: String): String? {
        val value = rawUrl.trim()
        if (value.isEmpty()) return null
        val uri = runCatching { URI(value) }.getOrNull()
            ?: return "Некорректная ссылка."
        if (!uri.scheme.equals("https", ignoreCase = true)) return "Разрешены только HTTPS-ссылки."
        val host = uri.host?.lowercase(Locale.ROOT) ?: return "В ссылке не найден домен."
        if (host !in allowedHosts) return "Разрешены только официальные GitHub-домены."
        if (uri.userInfo != null) return "Ссылки с логином или паролем запрещены."
        if (uri.port != -1 && uri.port != 443) return "Разрешён только стандартный HTTPS-порт."
        if (uri.query != null || uri.fragment != null) return "Ссылки с параметрами и фрагментами не принимаются."
        if (uri.path.isNullOrBlank() || uri.path == "/") return "Укажи ссылку на репозиторий или файл."
        return null
    }
}
