package com.nexor.vpn

import android.os.SystemClock
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.math.sqrt

/**
 * These probes run only after the user has initiated a WireGuard connection.
 * They send three small HTTPS requests and at most 1 MiB to a public speed-test
 * endpoint. Results are approximate and are used only for relative selection.
 */
object NetworkQualityProbe {
    private const val LATENCY_URL = "https://connectivitycheck.gstatic.com/generate_204"
    private const val DOWNLOAD_URL = "https://speed.cloudflare.com/__down?bytes=1048576"
    private const val DOWNLOAD_LIMIT = 1024 * 1024

    fun measure(): NodeMetrics {
        val samples = mutableListOf<Int>()
        repeat(3) {
            val started = SystemClock.elapsedRealtime()
            val ok = runCatching { request204() }.getOrDefault(false)
            val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L).toInt()
            if (ok) samples += elapsed
        }

        val latency = samples.sorted().takeIf { it.isNotEmpty() }?.let { it[it.size / 2] }
        val jitter = if (samples.size >= 2) {
            val mean = samples.average()
            sqrt(samples.map { (it - mean) * (it - mean) }.average()).toInt()
        } else null
        val packetLoss = (3 - samples.size) * 100.0 / 3.0
        val speed = runCatching { downloadMbps() }.getOrNull()

        return NodeMetrics(
            latencyMs = latency,
            jitterMs = jitter,
            packetLossPercent = packetLoss,
            throughputMbps = speed
        )
    }

    private fun request204(): Boolean {
        val connection = URL(LATENCY_URL).openConnection() as HttpsURLConnection
        connection.connectTimeout = 3500
        connection.readTimeout = 3500
        connection.requestMethod = "GET"
        connection.useCaches = false
        connection.setRequestProperty("Cache-Control", "no-cache")
        return try {
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadMbps(): Double? {
        val connection = URL(DOWNLOAD_URL).openConnection() as HttpsURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 7000
        connection.useCaches = false
        return try {
            val started = SystemClock.elapsedRealtimeNanos()
            var total = 0
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (total < DOWNLOAD_LIMIT) {
                    val count = input.read(buffer, 0, minOf(buffer.size, DOWNLOAD_LIMIT - total))
                    if (count < 0) break
                    total += count
                }
            }
            val elapsedNanos = (SystemClock.elapsedRealtimeNanos() - started).coerceAtLeast(1L)
            if (total == 0) null
            else {
                val seconds = elapsedNanos / 1_000_000_000.0
                (total * 8.0 / seconds / 1_000_000.0).coerceAtLeast(0.0)
            }
        } finally {
            connection.disconnect()
        }
    }
}
