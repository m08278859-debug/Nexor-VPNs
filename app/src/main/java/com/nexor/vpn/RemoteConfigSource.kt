package com.nexor.vpn

import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object RemoteConfigSource {
    private const val MAX_BYTES = 64 * 1024
    private const val MAX_REDIRECTS = 3

    fun download(rawUrl: String): String {
        SourceUrlPolicy.validate(rawUrl)?.let { throw IllegalArgumentException(it) }
        var current = URI(rawUrl.trim())
        for (redirectCount in 0..MAX_REDIRECTS) {
            SourceUrlPolicy.validate(current.toString())?.let {
                throw IllegalArgumentException("Источник или перенаправление не разрешено.")
            }
            val connection = URL(current.toString()).openConnection() as? HttpsURLConnection
                ?: throw IllegalArgumentException("Разрешены только HTTPS-источники.")
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 7000
            connection.readTimeout = 7000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "text/plain, application/octet-stream")
            connection.setRequestProperty("User-Agent", "NexorVPN-ConfigImporter/0.1")
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    if (redirectCount == MAX_REDIRECTS) {
                        throw IllegalArgumentException("Слишком много перенаправлений.")
                    }
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalArgumentException("Источник вернул некорректное перенаправление.")
                    current = current.resolve(location)
                    continue
                }
                if (status !in 200..299) {
                    throw IllegalArgumentException("Источник вернул HTTP $status.")
                }
                val output = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_BYTES) {
                            throw IllegalArgumentException("Файл источника превышает 64 КБ.")
                        }
                        output.write(buffer, 0, count)
                    }
                }
                return output.toByteArray().toString(Charsets.UTF_8)
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalArgumentException("Не удалось получить конфигурацию.")
    }
}
