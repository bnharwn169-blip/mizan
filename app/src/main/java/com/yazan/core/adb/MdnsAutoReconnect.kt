package com.yazan.core.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.yazan.core.state.YazanStateBus

/**
 * Discovers the active Android 11+ Wireless Debugging port automatically via mDNS
 * (_adb-tls-connect._tcp) after the single mandatory one-time pairing.
 */
class MdnsAutoReconnect(
    context: Context,
    private val onEndpointDiscovered: (host: String, port: Int) -> Unit,
) {
    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var isDiscovering = false

    fun start() {
        if (isDiscovering) return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String?) {
                isDiscovering = true
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_adb-tls-connect")) return
                runCatching {
                    @Suppress("DEPRECATION")
                    nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit

                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val host = resolved.host?.hostAddress ?: return
                            val port = resolved.port
                            if (port > 0) {
                                YazanStateBus.setAdbStatus(connected = true, endpoint = "$host:$port")
                                onEndpointDiscovered(host, port)
                            }
                        }
                    })
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo?) {
                YazanStateBus.setAdbStatus(connected = false)
            }

            override fun onDiscoveryStopped(serviceType: String?) {
                isDiscovering = false
            }

            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                isDiscovering = false
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
                isDiscovering = false
            }
        }
        discoveryListener = listener
        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            isDiscovering = false
        }
    }

    fun stop() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        isDiscovering = false
        runCatching { nsdManager.stopServiceDiscovery(listener) }
    }

    companion object {
        private const val SERVICE_TYPE = "_adb-tls-connect._tcp."
    }
}
