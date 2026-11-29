package com.makd.afinity.util

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class NetworkTransportTest {

    @Test
    fun `resolveNetworkTransport prioritizes ethernet, then wifi, then vpn underlying, then other`() {
        assertEquals(
            NetworkTransport.ETHERNET,
            resolveNetworkTransport(
                hasEthernet = true,
                hasWifi = false,
                hasVpn = false,
                hasOtherConnection = false,
                trackedHasEthernet = false,
                trackedHasWifi = false,
            ),
        )
        assertEquals(
            NetworkTransport.ETHERNET,
            resolveNetworkTransport(
                hasEthernet = true,
                hasWifi = true,
                hasVpn = false,
                hasOtherConnection = true,
                trackedHasEthernet = false,
                trackedHasWifi = true,
            ),
        )
        assertEquals(
            NetworkTransport.WIFI,
            resolveNetworkTransport(
                hasEthernet = false,
                hasWifi = true,
                hasVpn = false,
                hasOtherConnection = false,
                trackedHasEthernet = false,
                trackedHasWifi = false,
            ),
        )
        assertEquals(
            NetworkTransport.ETHERNET,
            resolveNetworkTransport(
                hasEthernet = false,
                hasWifi = false,
                hasVpn = true,
                hasOtherConnection = false,
                trackedHasEthernet = true,
                trackedHasWifi = true,
            ),
        )
        assertEquals(
            NetworkTransport.WIFI,
            resolveNetworkTransport(
                hasEthernet = false,
                hasWifi = false,
                hasVpn = true,
                hasOtherConnection = false,
                trackedHasEthernet = false,
                trackedHasWifi = true,
            ),
        )
        assertEquals(
            NetworkTransport.OTHER,
            resolveNetworkTransport(
                hasEthernet = false,
                hasWifi = false,
                hasVpn = true,
                hasOtherConnection = true,
                trackedHasEthernet = false,
                trackedHasWifi = false,
            ),
        )
        assertEquals(
            NetworkTransport.OTHER,
            resolveNetworkTransport(
                hasEthernet = false,
                hasWifi = false,
                hasVpn = false,
                hasOtherConnection = true,
                trackedHasEthernet = false,
                trackedHasWifi = false,
            ),
        )
        assertEquals(
            NetworkTransport.NONE,
            resolveNetworkTransport(
                hasEthernet = false,
                hasWifi = false,
                hasVpn = false,
                hasOtherConnection = false,
                trackedHasEthernet = false,
                trackedHasWifi = false,
            ),
        )
    }

    @Test
    fun `NetworkConnectivityMonitor updates networkTransport for ethernet, wifi, and disconnected`() {
        val defaultCallbackSlot = slot<ConnectivityManager.NetworkCallback>()
        val activeNet = mockk<Network>()
        var currentCaps: NetworkCapabilities? =
            mockCapabilities(ethernet = true, wifi = false, vpn = false, internet = true)
        var currentActiveNetwork: Network? = activeNet

        val connectivityManager =
            mockk<ConnectivityManager>(relaxed = true) {
                every { activeNetwork } answers { currentActiveNetwork }
                every { getNetworkCapabilities(any()) } answers { currentCaps }
                every {
                    registerNetworkCallback(any(), any<ConnectivityManager.NetworkCallback>())
                } just runs
                every { registerDefaultNetworkCallback(capture(defaultCallbackSlot)) } just runs
            }
        val context =
            mockk<Context>(relaxed = true) {
                every { getSystemService(Context.CONNECTIVITY_SERVICE) } returns connectivityManager
            }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val monitor = NetworkConnectivityMonitor(context, scope)
            assertEquals(NetworkTransport.ETHERNET, monitor.networkTransport.value)

            val wifiCaps =
                mockCapabilities(ethernet = false, wifi = true, vpn = false, internet = true)
            currentCaps = wifiCaps
            defaultCallbackSlot.captured.onCapabilitiesChanged(activeNet, wifiCaps)
            assertEquals(NetworkTransport.WIFI, monitor.networkTransport.value)

            currentActiveNetwork = null
            currentCaps = null
            defaultCallbackSlot.captured.onLost(activeNet)
            assertEquals(NetworkTransport.NONE, monitor.networkTransport.value)
        } finally {
            scope.cancel()
        }
    }

    private fun mockCapabilities(
        ethernet: Boolean,
        wifi: Boolean,
        vpn: Boolean,
        internet: Boolean,
    ): NetworkCapabilities = mockk {
        every { hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } returns ethernet
        every { hasTransport(NetworkCapabilities.TRANSPORT_WIFI) } returns wifi
        every { hasTransport(NetworkCapabilities.TRANSPORT_VPN) } returns vpn
        every { hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) } returns false
        every { hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns internet
    }
}
