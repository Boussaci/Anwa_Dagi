package com.anwadagi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Appareil trouvé sur le réseau local. */
data class Device(
    val ip: String,
    /** Adresse MAC, si Android la fournit (souvent masquée pour les autres appareils). */
    val mac: String?,
    /** Nom donné par le réseau (DNS inverse), si disponible. */
    val hostname: String?,
)

/**
 * Découvre les appareils du réseau local sans root.
 *
 * Principe : une tentative de connexion vers chaque adresse de la plage oblige le téléphone
 * à demander l'adresse MAC correspondante (protocole ARP). Le cache ARP du système
 * est ensuite lu dans /proc/net/arp. Ce n'est qu'une lecture : rien n'est envoyé pour gêner
 * les autres appareils.
 */
object DeviceScanner {

    private const val PROBE_TIMEOUT_MS = 400
    private val PROBE_PORTS = intArrayOf(80, 443, 445)

    suspend fun scan(network: LocalNetwork): List<Device> = withContext(Dispatchers.IO) {
        val hosts = hostsOf(network)

        // Un appareil qui répond (même par un refus de connexion) est compté comme présent.
        val responded = coroutineScope {
            hosts.map { ip -> async { ip to probe(ip) } }.awaitAll()
        }.filter { it.second }.map { it.first }.toSet()

        val arp = readArp()
        val alive = (responded + hosts.filter { arp.containsKey(it) } +
            listOfNotNull(network.ip.takeIf { arp.containsKey(it) })).distinct()

        coroutineScope {
            alive.map { ip ->
                async { Device(ip = ip, mac = arp[ip], hostname = reverseName(ip)) }
            }.awaitAll()
        }.sortedBy { unsigned(ipToInt(it.ip)) }
    }

    /** Adresses de la plage du réseau, sans l'adresse propre du téléphone. Limité à 1022 hôtes. */
    fun hostsOf(network: LocalNetwork): List<String> {
        val prefix = network.prefixLength.coerceIn(22, 30)
        val ip = ipToInt(network.ip)
        val mask = -1 shl (32 - prefix)
        val start = ip and mask
        val count = 1 shl (32 - prefix)
        return (1 until count - 1)
            .map { intToIp(start + it) }
            .filter { it != network.ip }
    }

    /** Lit le cache ARP : adresse IP → adresse MAC, pour les entrées complètes uniquement. */
    fun readArp(): Map<String, String> = runCatching {
        File("/proc/net/arp").readLines().drop(1).mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 4 && parts[2] != "0x0" && parts[3] != "00:00:00:00:00:00") {
                parts[0] to parts[3].lowercase()
            } else {
                null
            }
        }.toMap()
    }.getOrDefault(emptyMap())

    /** Vrai si l'appareil répond : connexion acceptée, ou refusée (il est là, sans service sur ce port). */
    private fun probe(ip: String): Boolean {
        for (port in PROBE_PORTS) {
            try {
                Socket().use { it.connect(InetSocketAddress(ip, port), PROBE_TIMEOUT_MS) }
                return true
            } catch (_: ConnectException) {
                return true
            } catch (_: Exception) {
                // Pas de réponse sur ce port : on essaie le suivant.
            }
        }
        return false
    }

    private fun reverseName(ip: String): String? = runCatching {
        InetAddress.getByName(ip).canonicalHostName.takeIf { it != ip }
    }.getOrNull()

    private fun ipToInt(ip: String): Int =
        ip.split(".").fold(0) { acc, part -> (acc shl 8) or part.toInt() }

    private fun intToIp(value: Int): String =
        "${(value shr 24) and 255}.${(value shr 16) and 255}.${(value shr 8) and 255}.${value and 255}"

    private fun unsigned(value: Int): Long = value.toLong() and 0xFFFFFFFFL
}
