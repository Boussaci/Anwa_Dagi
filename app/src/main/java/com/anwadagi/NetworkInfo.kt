package com.anwadagi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.Inet4Address

/** Réseau auquel ce téléphone est connecté. */
data class LocalNetwork(
    val ip: String,
    val prefixLength: Int,
    val transport: String,
    /** Débit théorique annoncé par la connexion, en kb/s (null si inconnu). */
    val downstreamKbps: Int?,
    val upstreamKbps: Int?,
    /** Débit du lien Wi-Fi en Mb/s, et puissance du signal en dBm (Wi-Fi seulement). */
    val wifiLinkMbps: Int?,
    val wifiRssi: Int?,
)

object NetworkInfo {

    /** Renvoie le réseau actif, ou null si le téléphone n'est pas connecté. */
    fun current(context: Context): LocalNetwork? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(network)
        val props = cm.getLinkProperties(network) ?: return null
        val address = props.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        val ip = address.address.hostAddress ?: return null

        val transport = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Données mobiles"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            else -> "Autre"
        }

        val wifi = if (transport == "Wi-Fi") wifiDetails(context) else null

        return LocalNetwork(
            ip = ip,
            prefixLength = address.prefixLength,
            transport = transport,
            downstreamKbps = caps?.linkDownstreamBandwidthKbps,
            upstreamKbps = caps?.linkUpstreamBandwidthKbps,
            wifiLinkMbps = wifi?.first,
            wifiRssi = wifi?.second,
        )
    }

    @Suppress("DEPRECATION")
    private fun wifiDetails(context: Context): Pair<Int, Int>? {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java)
        val info = wm.connectionInfo ?: return null
        return Pair(info.linkSpeed, info.rssi)
    }
}
