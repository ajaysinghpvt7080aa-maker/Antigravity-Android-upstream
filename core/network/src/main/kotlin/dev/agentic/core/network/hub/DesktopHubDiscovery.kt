package dev.agentic.core.network.hub

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DiscoveredDesktopHub(
    val serviceName: String,
    val host: String,
    val port: Int
)

/**
 * Discovers Desktop Antigravity Hub / language_server instances advertised on the
 * local Wi-Fi network via Android NsdManager (mDNS/DNS-SD).
 */
class DesktopHubDiscovery(context: Context) {

    companion object {
        private const val TAG = "DesktopHubDiscovery"
        private const val SERVICE_TYPE = "_antigravity._tcp."
    }

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val _discoveredHubs = MutableStateFlow<List<DiscoveredDesktopHub>>(emptyList())
    val discoveredHubs: StateFlow<List<DiscoveredDesktopHub>> = _discoveredHubs.asStateFlow()

    private var discoveryListener: NsdManager.DiscoveryListener? = null

    fun startDiscovery() {
        val mgr = nsdManager ?: return
        if (discoveryListener != null) return
        _discoveredHubs.value = emptyList()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                Log.d(TAG, "mDNS discovery started for $regType")
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("antigravity", ignoreCase = true)) return
                try {
                    @Suppress("DEPRECATION")
                    mgr.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            Log.w(TAG, "Resolve failed for ${serviceInfo.serviceName}: $errorCode")
                        }

                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val hostAddr = serviceInfo.host?.hostAddress ?: return
                            val item = DiscoveredDesktopHub(
                                serviceName = serviceInfo.serviceName,
                                host = hostAddr,
                                port = serviceInfo.port
                            )
                            val cur = _discoveredHubs.value.filterNot {
                                it.host == item.host && it.port == item.port
                            }
                            _discoveredHubs.value = cur + item
                        }
                    })
                } catch (e: Exception) {
                    Log.w(TAG, "resolveService error: ${e.message}")
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _discoveredHubs.value = _discoveredHubs.value.filterNot {
                    it.serviceName == service.serviceName
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                Log.d(TAG, "mDNS discovery stopped")
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Start discovery failed: $errorCode")
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Stop discovery failed: $errorCode")
            }
        }

        discoveryListener = listener
        try {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(TAG, "discoverServices failed: ${e.message}")
            discoveryListener = null
        }
    }

    fun stopDiscovery() {
        val mgr = nsdManager ?: return
        val listener = discoveryListener ?: return
        discoveryListener = null
        try {
            mgr.stopServiceDiscovery(listener)
        } catch (_: Exception) {}
    }
}
