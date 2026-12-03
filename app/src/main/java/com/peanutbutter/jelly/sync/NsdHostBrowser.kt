package com.peanutbutter.jelly.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DiscoveredPeanutButterHost(
    val id: String,
    val name: String,
    val serviceName: String,
    val serviceType: String,
    val peerUUID: String,
    val requiresPasscode: Boolean,
    val protocolVersion: Int,
    val resolvedHost: String? = null,
    val resolvedPort: Int? = null,
)

class NsdHostBrowser(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _hosts = MutableStateFlow<List<DiscoveredPeanutButterHost>>(emptyList())
    val hosts: StateFlow<List<DiscoveredPeanutButterHost>> = _hosts.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val discoveredByServiceName = LinkedHashMap<String, DiscoveredPeanutButterHost>()
    private val pendingResolves = ArrayDeque<NsdServiceInfo>()
    private val activeInfoCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()
    private val callbackExecutor = Executors.newCachedThreadPool()
    private var isResolving = false
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    fun start() {
        if (discoveryListener != null) return
        _lastError.value = null

        try {
            val lock = wifiManager?.createMulticastLock("JellyNsdLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        } catch (_: Exception) {
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _isScanning.value = true
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_peanutbutter._tcp")) return
                synchronized(discoveredByServiceName) {
                    if (!discoveredByServiceName.containsKey(serviceInfo.serviceName)) {
                        discoveredByServiceName[serviceInfo.serviceName] = DiscoveredPeanutButterHost(
                            id = serviceInfo.serviceName,
                            name = serviceInfo.serviceName,
                            serviceName = serviceInfo.serviceName,
                            serviceType = serviceInfo.serviceType,
                            peerUUID = serviceInfo.serviceName,
                            requiresPasscode = false,
                            protocolVersion = 1,
                        )
                        _hosts.value = discoveredByServiceName.values
                            .sortedBy { it.name.lowercase() }
                    }
                }
                if (Build.VERSION.SDK_INT >= 34) {
                    registerFastResolveCallback(serviceInfo)
                } else {
                    enqueueResolve(serviceInfo)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                if (Build.VERSION.SDK_INT >= 34) {
                    unregisterFastResolveCallback(serviceInfo.serviceName)
                }
                synchronized(discoveredByServiceName) {
                    discoveredByServiceName.remove(serviceInfo.serviceName)
                    _hosts.value = discoveredByServiceName.values
                        .sortedBy { it.name.lowercase() }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _isScanning.value = false
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isScanning.value = false
                _lastError.value = "Discovery start failed ($errorCode)"
                stop()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isScanning.value = false
            }
        }

        discoveryListener = listener
        try {
            nsdManager.discoverServices("_peanutbutter._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
            sendMdnsPtrQueryBurst()
        } catch (e: Exception) {
            discoveryListener = null
            _isScanning.value = false
            _lastError.value = e.localizedMessage ?: "Failed to start NSD discovery"
        }
    }

    fun stop() {
        val listener = discoveryListener
        discoveryListener = null
        _isScanning.value = false
        synchronized(pendingResolves) {
            pendingResolves.clear()
            isResolving = false
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val callbacksToRemove = synchronized(activeInfoCallbacks) {
                val list = activeInfoCallbacks.values.toList()
                activeInfoCallbacks.clear()
                list
            }
            for (cb in callbacksToRemove) {
                runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
            }
        }
        if (listener != null) {
            try {
                nsdManager.stopServiceDiscovery(listener)
            } catch (_: Exception) {
            }
        }
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {
        }
        multicastLock = null
    }

    fun restart() {
        stop()
        synchronized(discoveredByServiceName) {
            discoveredByServiceName.clear()
        }
        _hosts.value = emptyList()
        start()
    }

    suspend fun resolveHostAndPort(host: DiscoveredPeanutButterHost): Pair<String, Int> {
        if (!host.resolvedHost.isNullOrEmpty() && (host.resolvedPort ?: 0) > 0) {
            return host.resolvedHost to host.resolvedPort!!
        }
        return withTimeout(6_000L) {
            suspendCancellableCoroutine { cont ->
                val target = NsdServiceInfo().apply {
                    serviceName = host.serviceName
                    serviceType = host.serviceType
                }
                if (Build.VERSION.SDK_INT >= 34) {
                    val cb = object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                            if (cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Resolve failed ($errorCode)"))
                            }
                        }

                        override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                            val cleanHost = formatBestHostAddress(serviceInfo)
                            val port = serviceInfo.port
                            if (cleanHost != null && port > 0 && cont.isActive) {
                                runCatching { nsdManager.unregisterServiceInfoCallback(this) }
                                cont.resume(cleanHost to port)
                            }
                        }

                        override fun onServiceLost() {
                            if (cont.isActive) {
                                runCatching { nsdManager.unregisterServiceInfoCallback(this) }
                                cont.resumeWithException(IllegalStateException("Host lost"))
                            }
                        }

                        override fun onServiceInfoCallbackUnregistered() = Unit
                    }
                    cont.invokeOnCancellation {
                        runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
                    }
                    nsdManager.registerServiceInfoCallback(target, callbackExecutor, cb)
                } else {
                    @Suppress("DEPRECATION")
                    nsdManager.resolveService(target, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            if (cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Resolve failed ($errorCode)"))
                            }
                        }

                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            if (!cont.isActive) return
                            val cleanHost = formatBestHostAddress(serviceInfo)
                            val port = serviceInfo.port
                            if (cleanHost != null && port > 0) {
                                cont.resume(cleanHost to port)
                            } else {
                                cont.resumeWithException(IllegalStateException("Missing host or port"))
                            }
                        }
                    })
                }
            }
        }
    }

    private fun registerFastResolveCallback(serviceInfo: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT < 34) return
        val key = serviceInfo.serviceName
        val cb = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                unregisterFastResolveCallback(key)
            }

            override fun onServiceUpdated(info: NsdServiceInfo) {
                applyResolvedServiceInfo(info)
                val hostAddr = formatBestHostAddress(info)
                if (hostAddr != null && info.port > 0) {
                    unregisterFastResolveCallback(key)
                }
            }

            override fun onServiceLost() {
                unregisterFastResolveCallback(key)
            }

            override fun onServiceInfoCallbackUnregistered() = Unit
        }
        synchronized(activeInfoCallbacks) {
            activeInfoCallbacks.remove(key)?.let { old ->
                runCatching { nsdManager.unregisterServiceInfoCallback(old) }
            }
            activeInfoCallbacks[key] = cb
        }
        runCatching {
            nsdManager.registerServiceInfoCallback(serviceInfo, callbackExecutor, cb)
        }.onFailure {
            unregisterFastResolveCallback(key)
        }
    }

    private fun unregisterFastResolveCallback(serviceName: String) {
        if (Build.VERSION.SDK_INT < 34) return
        val cb = synchronized(activeInfoCallbacks) { activeInfoCallbacks.remove(serviceName) } ?: return
        runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
    }

    private fun applyResolvedServiceInfo(info: NsdServiceInfo) {
        val attrs = info.attributes
        fun txt(key: String): String? =
            attrs[key]?.let { String(it, Charsets.UTF_8) }

        val chartsEnabled = txt("charts")?.let { it == "1" || it.equals("true", true) } ?: true
        if (!chartsEnabled) {
            synchronized(discoveredByServiceName) {
                if (discoveredByServiceName.remove(info.serviceName) != null) {
                    _hosts.value = discoveredByServiceName.values
                        .sortedBy { it.name.lowercase() }
                }
            }
            return
        }

        val nickname = txt("deviceNickname")?.takeIf { it.isNotBlank() } ?: info.serviceName
        val peerUUID = txt("peerUUID")?.takeIf { it.isNotBlank() } ?: info.serviceName
        val requiresPasscode = txt("chartsAuth")?.let { it == "1" || it.equals("true", true) } ?: false
        val proto = txt("proto")?.toIntOrNull() ?: 1
        val hostAddr = formatBestHostAddress(info)
        val port = info.port.takeIf { it > 0 }

        val resolved = DiscoveredPeanutButterHost(
            id = "$peerUUID::${info.serviceName}",
            name = nickname,
            serviceName = info.serviceName,
            serviceType = info.serviceType,
            peerUUID = peerUUID,
            requiresPasscode = requiresPasscode,
            protocolVersion = proto,
            resolvedHost = hostAddr,
            resolvedPort = port,
        )
        synchronized(discoveredByServiceName) {
            discoveredByServiceName[info.serviceName] = resolved
            _hosts.value = discoveredByServiceName.values
                .sortedBy { it.name.lowercase() }
        }
    }

    private fun enqueueResolve(serviceInfo: NsdServiceInfo) {
        val nextToResolve: NsdServiceInfo?
        synchronized(pendingResolves) {
            pendingResolves.addLast(serviceInfo)
            if (isResolving) return
            isResolving = true
            nextToResolve = pendingResolves.removeFirstOrNull()
        }
        if (nextToResolve != null) {
            resolveNext(nextToResolve)
        }
    }

    private fun resolveNext(serviceInfo: NsdServiceInfo) {
        @Suppress("DEPRECATION")
        nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                advanceResolveQueue()
            }

            override fun onServiceResolved(info: NsdServiceInfo) {
                applyResolvedServiceInfo(info)
                advanceResolveQueue()
            }
        })
    }

    private fun advanceResolveQueue() {
        val next: NsdServiceInfo?
        synchronized(pendingResolves) {
            next = pendingResolves.removeFirstOrNull()
            if (next == null) {
                isResolving = false
            }
        }
        if (next != null) {
            resolveNext(next)
        }
    }

    private fun formatBestHostAddress(info: NsdServiceInfo): String? {
        val bestInet: InetAddress? = if (Build.VERSION.SDK_INT >= 34) {
            val addrs = info.hostAddresses
            addrs.firstOrNull { it is Inet4Address } ?: addrs.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            info.host
        }
        val raw = bestInet?.hostAddress ?: return null
        val pctIdx = raw.indexOf('%')
        val clean = if (pctIdx >= 0) raw.substring(0, pctIdx) else raw
        return if (bestInet is Inet4Address) clean else "[$clean]"
    }

    private fun sendMdnsPtrQueryBurst() {
        callbackExecutor.execute {
            runCatching {
                val queryBytes = buildMdnsPtrQuery("_peanutbutter._tcp.local")
                val group = InetAddress.getByName("224.0.0.251")
                DatagramSocket().use { socket ->
                    val packet = DatagramPacket(queryBytes, queryBytes.size, group, 5353)
                    socket.send(packet)
                    Thread.sleep(350)
                    socket.send(packet)
                }
            }
        }
    }

    private fun buildMdnsPtrQuery(domain: String): ByteArray {
        val out = ByteArrayOutputStream()
        // DNS Header: ID=0, Flags=0, QDCOUNT=1, ANCOUNT=0, NSCOUNT=0, ARCOUNT=0
        out.write(byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        for (label in domain.split('.')) {
            if (label.isEmpty()) continue
            val bytes = label.toByteArray(Charsets.UTF_8)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0) // Root terminator
        out.write(byteArrayOf(0x00, 0x0C)) // QTYPE = PTR (12)
        out.write(byteArrayOf(0x80.toByte(), 0x01)) // QCLASS = IN with QU bit
        return out.toByteArray()
    }
}
