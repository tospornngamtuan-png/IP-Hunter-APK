package com.netpulse.lan.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.netpulse.lan.model.Device
import com.netpulse.lan.model.DeviceType
import com.netpulse.lan.model.NetworkRange
import com.netpulse.lan.model.ScanProgress
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext

class NetworkScanner(context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun detectWifiRange(): NetworkRange? {
        val network = connectivityManager.activeNetwork ?: return null
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

        val linkProperties = connectivityManager.getLinkProperties(network) ?: return null
        val address = linkProperties.linkAddresses.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        } ?: return null
        val ip = address.address as Inet4Address
        val prefixLength = address.prefixLength
        if (prefixLength !in 0..30) return null

        val ipNumber = ByteBuffer.wrap(ip.address).int.toLong() and IPV4_MASK
        val mask = (IPV4_MASK shl (32 - prefixLength)) and IPV4_MASK
        val networkNumber = ipNumber and mask
        val broadcastNumber = networkNumber or (IPV4_MASK xor mask)
        if (broadcastNumber - networkNumber <= 1) return null

        return NetworkRange(
            startIp = numberToIp(networkNumber + 1),
            endIp = numberToIp(broadcastNumber - 1),
            cidr = "${ip.hostAddress}/$prefixLength"
        )
    }

    fun scan(startIp: String, endIp: String): Flow<ScanProgress> {
        val start = ipToNumber(startIp)
        val end = ipToNumber(endIp)
        require(start <= end) { "IP เริ่มต้นต้องไม่มากกว่า IP สิ้นสุด" }
        val total = (end - start + 1).toInt()
        require(total <= MAX_ADDRESSES) {
            "ช่วงที่เลือกมีเกิน $MAX_ADDRESSES IP กรุณาระบุช่วงให้แคบลง"
        }

        return channelFlow {
            val nextAddress = AtomicInteger(0)
            val completed = AtomicInteger(0)
            val results = Channel<Pair<String, Device?>>(capacity = WORKER_COUNT)
            val workers = List(minOf(WORKER_COUNT, total)) {
                async(Dispatchers.IO) {
                    while (true) {
                        val offset = nextAddress.getAndIncrement()
                        if (offset >= total) break
                        val host = numberToIp(start + offset)
                        val result = probeHost(host)
                        results.send(host to result)
                    }
                }
            }

            val collector = async {
                repeat(total) {
                    val (host, device) = results.receive()
                    send(
                        ScanProgress(
                            scanned = completed.incrementAndGet(),
                            total = total,
                            ipAddress = host,
                            device = device
                        )
                    )
                }
            }
            workers.awaitAll()
            results.close()
            collector.await()
        }
    }

    suspend fun checkPort(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        require(port in 1..65535) { "หมายเลขพอร์ตไม่ถูกต้อง" }
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), PORT_TIMEOUT_MS)
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    private fun probeHost(host: String): Device? {
        val address = try {
            InetAddress.getByName(host)
        } catch (_: IOException) {
            return null
        }

        val startTime = System.nanoTime()
        var online = try {
            address.isReachable(PING_TIMEOUT_MS)
        } catch (_: IOException) {
            false
        }
        val openPorts = mutableSetOf<Int>()

        if (!online) {
            for (port in DISCOVERY_PORTS) {
                if (isPortOpen(host, port, DISCOVERY_PORT_TIMEOUT_MS)) {
                    online = true
                    openPorts += port
                }
            }
        } else {
            for (port in DISCOVERY_PORTS) {
                if (isPortOpen(host, port, DISCOVERY_PORT_TIMEOUT_MS)) openPorts += port
            }
        }
        if (!online) return null

        val latency = ((System.nanoTime() - startTime) / 1_000_000L).coerceAtLeast(1L)
        val hostname = try {
            address.hostName.takeIf { it != host } ?: "ไม่ทราบชื่อ"
        } catch (_: SecurityException) {
            "ไม่ทราบชื่อ"
        }
        return Device(
            ipAddress = host,
            hostname = hostname,
            latencyMs = latency,
            openPorts = openPorts,
            deviceType = guessDeviceType(hostname, openPorts)
        )
    }

    private fun guessDeviceType(hostname: String, openPorts: Set<Int>): DeviceType {
        val name = hostname.lowercase()
        return when {
            listOf("iphone", "ipad", "ipod", "ios", "apple-watch").any(name::contains) ->
                DeviceType.IOS
            listOf("macbook", "imac", "mac-mini", "macpro", "macos").any(name::contains) ->
                DeviceType.MACOS
            listOf("android", "pixel", "galaxy", "samsung").any(name::contains) ->
                DeviceType.ANDROID
            openPorts.contains(3389) ||
                listOf("windows", "win-", "win_", "desktop-").any(name::contains) ->
                DeviceType.WINDOWS
            listOf("linux", "ubuntu", "debian", "raspberrypi", "raspberry-pi").any(name::contains) ->
                DeviceType.LINUX
            else -> DeviceType.UNKNOWN
        }
    }

    private fun isPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    private fun ipToNumber(ip: String): Long {
        val address = InetAddress.getByName(ip)
        require(address is Inet4Address && address.hostAddress == ip) {
            "กรุณาป้อน IPv4 ที่ถูกต้อง"
        }
        return ByteBuffer.wrap(address.address).int.toLong() and IPV4_MASK
    }

    private fun numberToIp(number: Long): String =
        listOf(24, 16, 8, 0).joinToString(".") { shift ->
            ((number shr shift) and 0xff).toString()
        }

    private companion object {
        const val IPV4_MASK = 0xffff_ffffL
        const val MAX_ADDRESSES = 4096
        const val WORKER_COUNT = 32
        const val PING_TIMEOUT_MS = 350
        const val DISCOVERY_PORT_TIMEOUT_MS = 120
        const val PORT_TIMEOUT_MS = 800
        val DISCOVERY_PORTS = listOf(80, 443, 445, 3389)
    }
}
