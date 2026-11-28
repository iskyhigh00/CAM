package com.cam.visor

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class Hallazgo(val ip: String, val onvif: Boolean, val rtsp: Boolean)

/** Busca cámaras en la red local: WS-Discovery de ONVIF + prueba del puerto RTSP (554) en toda la subred. */
object Descubrimiento {

    suspend fun buscar(ctx: Context): List<Hallazgo> = withContext(Dispatchers.IO) {
        val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wifi.createMulticastLock("cam").apply { setReferenceCounted(false); acquire() }
        try {
            val onvif = ConcurrentHashMap.newKeySet<String>()
            val rtsp = ConcurrentHashMap.newKeySet<String>()
            coroutineScope {
                val a = async { wsDiscovery(onvif) }
                val b = async { escanear(rtsp) }
                awaitAll(a, b)
            }
            (onvif + rtsp).toSortedSet(compareBy { ipNumero(it) })
                .map { Hallazgo(it, it in onvif, it in rtsp) }
        } finally {
            lock.release()
        }
    }

    private fun ipNumero(ip: String) = ip.split(".").fold(0L) { acc, p -> acc * 256 + (p.toLongOrNull() ?: 0) }

    private fun wsDiscovery(destino: MutableSet<String>) {
        val sonda = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<e:Envelope xmlns:e=\"http://www.w3.org/2003/05/soap-envelope\" " +
            "xmlns:w=\"http://schemas.xmlsoap.org/ws/2004/08/addressing\" " +
            "xmlns:d=\"http://schemas.xmlsoap.org/ws/2005/04/discovery\" " +
            "xmlns:dn=\"http://www.onvif.org/ver10/network/wsdl\"><e:Header>" +
            "<w:MessageID>uuid:${UUID.randomUUID()}</w:MessageID>" +
            "<w:To>urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>" +
            "<w:Action>http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action></e:Header>" +
            "<e:Body><d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe></e:Body></e:Envelope>"
        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 1000
                val datos = sonda.toByteArray()
                socket.send(DatagramPacket(datos, datos.size, InetAddress.getByName("239.255.255.250"), 3702))
                val fin = System.currentTimeMillis() + 4000
                val buf = ByteArray(16384)
                while (System.currentTimeMillis() < fin) {
                    try {
                        val p = DatagramPacket(buf, buf.size)
                        socket.receive(p)
                        destino += p.address.hostAddress ?: continue
                    } catch (_: java.net.SocketTimeoutException) {
                    }
                }
            }
        }
    }

    private suspend fun escanear(destino: MutableSet<String>) {
        val base = ipLocal()?.substringBeforeLast('.') ?: return
        val limite = Semaphore(64)
        coroutineScope {
            (1..254).map { i ->
                async(Dispatchers.IO) {
                    limite.withPermit {
                        val ip = "$base.$i"
                        if (abierto(ip, 554)) destino += ip
                    }
                }
            }.awaitAll()
        }
    }

    private fun abierto(ip: String, puerto: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(ip, puerto), 500); true }
    }.getOrDefault(false)

    private fun ipLocal(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedByDescending { it.name.startsWith("wlan") }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()
}
