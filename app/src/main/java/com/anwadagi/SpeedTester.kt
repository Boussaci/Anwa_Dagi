package com.anwadagi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

data class SpeedResult(
    /** Latence médiane, en millisecondes. */
    val latencyMs: Double,
    /** Variation moyenne de la latence, en millisecondes. */
    val jitterMs: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
)

/**
 * Test de vitesse avec le service public de Cloudflare (speed.cloudflare.com).
 * Nécessite une connexion Internet.
 */
object SpeedTester {

    private const val BASE = "https://speed.cloudflare.com"
    private const val DOWNLOAD_BYTES = 25_000_000L
    private const val UPLOAD_BYTES = 10_000_000L

    suspend fun run(onStep: (String) -> Unit): SpeedResult = withContext(Dispatchers.IO) {
        onStep("Latence…")
        val pings = (1..6).mapNotNull { measurePing() }
        if (pings.isEmpty()) throw IllegalStateException("Serveur de test injoignable. Vérifiez la connexion Internet.")
        val latency = pings.sorted()[pings.size / 2]
        val jitter = if (pings.size > 1) pings.zipWithNext { a, b -> abs(b - a) }.average() else 0.0

        onStep("Téléchargement…")
        val download = measureDownload()

        onStep("Envoi…")
        val upload = measureUpload()

        SpeedResult(latency, jitter, download, upload)
    }

    private fun measurePing(): Double? = try {
        val conn = open("$BASE/__down?bytes=0")
        val start = System.nanoTime()
        conn.responseCode
        val elapsed = (System.nanoTime() - start) / 1_000_000.0
        conn.disconnect()
        elapsed
    } catch (_: Exception) {
        null
    }

    private fun measureDownload(): Double {
        val conn = open("$BASE/__down?bytes=$DOWNLOAD_BYTES", readTimeout = 20_000)
        try {
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            val start = System.nanoTime()
            conn.inputStream.use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                }
            }
            val seconds = (System.nanoTime() - start) / 1e9
            return total * 8 / seconds / 1_000_000
        } finally {
            conn.disconnect()
        }
    }

    private fun measureUpload(): Double {
        val conn = (URL("$BASE/__up").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 5_000
            readTimeout = 30_000
            useCaches = false
            setFixedLengthStreamingMode(UPLOAD_BYTES)
        }
        try {
            val buffer = ByteArray(64 * 1024)
            val start = System.nanoTime()
            conn.outputStream.use { out ->
                var sent = 0L
                while (sent < UPLOAD_BYTES) {
                    val n = minOf(buffer.size.toLong(), UPLOAD_BYTES - sent).toInt()
                    out.write(buffer, 0, n)
                    sent += n
                }
            }
            conn.responseCode
            val seconds = (System.nanoTime() - start) / 1e9
            return UPLOAD_BYTES * 8 / seconds / 1_000_000
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String, readTimeout: Int = 5_000): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            this.readTimeout = readTimeout
            useCaches = false
        }
}
