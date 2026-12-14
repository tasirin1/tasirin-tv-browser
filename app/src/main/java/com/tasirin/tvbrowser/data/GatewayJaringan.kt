package com.tasirin.tvbrowser.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Baca IP gateway jaringan fisik aktif (Wi-Fi maupun kabel LAN di STB)
 * dari LinkProperties rute bawaan. Hanya butuh ACCESS_NETWORK_STATE yang
 * sudah ada; WifiManager/DhcpInfo sengaja tidak dipakai karena butuh izin
 * ACCESS_WIFI_STATE tambahan. Null bila tak terbaca — pemanggil memakai
 * cadangan 192.168.0.1.
 *
 * JANGAN memakai activeNetwork membabi buta: bila VPN (mis. IKEv2) sedang
 * aktif, activeNetwork adalah jaringan VPN dan "gateway"-nya alamat ujung
 * terowongan (IP privat yang lolos ipGatewayValid) — domain router lalu
 * diarahkan ke alamat yang menggantung, bukan ke router sungguhan.
 * Karena itu semua jaringan diperiksa, VPN dilewati, Wi-Fi/Ethernet
 * didahulukan.
 */
object GatewayJaringan {

    fun baca(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return null
            val kandidat = cm.allNetworks
                .mapNotNull { jaringan ->
                    val kemampuan = cm.getNetworkCapabilities(jaringan)
                    // Jaringan VPN bukan router fisik; lewati.
                    if (kemampuan?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
                        return@mapNotNull null
                    }
                    val gateway = gatewayDari(cm, jaringan) ?: return@mapNotNull null
                    // Wi-Fi/Ethernet (jaringan rumah) didahulukan dari seluler dll.
                    val skor = when {
                        kemampuan?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> 0
                        kemampuan?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> 1
                        else -> 2
                    }
                    skor to gateway
                }
                .sortedBy { it.first }
            kandidat.firstOrNull()?.second
        } catch (e: Exception) {
            null
        }
    }

    private fun gatewayDari(cm: ConnectivityManager, jaringan: Network): String? {
        val properti = cm.getLinkProperties(jaringan) ?: return null
        // Rute bawaan = tujuan prefix 0; gateway-nya alamat router.
        val gateway = properti.routes
            .firstOrNull { it.destination.prefixLength == 0 && it.gateway != null }
            ?.gateway?.hostAddress
            ?: properti.routes.firstOrNull { it.gateway != null }
                ?.gateway?.hostAddress
        return gateway?.takeIf { LogikaUrl.ipGatewayValid(it) }
    }
}
