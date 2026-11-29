package com.makd.afinity.util

enum class NetworkTransport {
    NONE,
    ETHERNET,
    WIFI,
    OTHER,
}

internal fun resolveNetworkTransport(
    hasEthernet: Boolean,
    hasWifi: Boolean,
    hasVpn: Boolean,
    hasOtherConnection: Boolean,
    trackedHasEthernet: Boolean,
    trackedHasWifi: Boolean,
): NetworkTransport =
    when {
        hasEthernet -> NetworkTransport.ETHERNET
        hasWifi -> NetworkTransport.WIFI
        hasVpn ->
            when {
                trackedHasEthernet -> NetworkTransport.ETHERNET
                trackedHasWifi -> NetworkTransport.WIFI
                else -> NetworkTransport.OTHER
            }
        hasOtherConnection -> NetworkTransport.OTHER
        else -> NetworkTransport.NONE
    }
