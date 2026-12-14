package com.tasirin.tvbrowser.data

import android.content.Context
import android.net.ConnectivityManager

/**
 * Baca IP gateway jaringan aktif (Wi-Fi maupun kabel LAN di STB) dari
 * LinkProperties rute bawaan. Hanya butuh ACCESS_NETWORK_STATE yang sudah
 * ada; WifiManager/DhcpInfo sengaja tidak dipakai karena butuh izin
 * ACCESS_WIFI_STATE tambahan. Null bila tak terbaca — pemanggil memakai
 * cadangan 192.168.0.1.
 */
object GatewayJaringan {

    fun baca(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return null
            val jaringan = cm.activeNetwork ?: return null
            val properti = cm.getLinkProperties(jaringan) ?: return null
            // Rute bawaan = tujuan prefix 0; gateway-nya alamat router.
            val gateway = properti.routes
                .firstOrNull { it.destination.prefixLength == 0 && it.gateway != null }
                ?.gateway?.hostAddress
                ?: properti.routes.firstOrNull { it.gateway != null }
                    ?.gateway?.hostAddress
            gateway?.takeIf { LogikaUrl.ipGatewayValid(it) }
        } catch (e: Exception) {
            null
        }
    }
}
