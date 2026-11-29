package com.cam.visor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.zip.CRC32

/**
 * Emparejamiento por Wi-Fi de cámaras ICSee / XMEye (Xiongmai) con "QuickConfig".
 * Los datos viajan en la IP de destino (226.x.y.z, puerto UDP 1234) de paquetes de 1 byte.
 * Basado en https://github.com/forfuncsake/xmquickconfig (MIT). OJO: la contraseña va casi sin protección por el aire.
 */
object XmQuickConfig {

    /** Devuelve las direcciones de destino, en orden, como cuatro octetos (0..255). */
    fun codificar(ssid: String, clave: String): List<IntArray> {
        val s = ssid.toByteArray()
        val p = clave.toByteArray()
        require(s.isNotEmpty() && p.isNotEmpty()) { "Se necesitan el nombre y la contraseña del Wi-Fi" }
        require(p.size <= 380 && s.size <= 410) { "Nombre o contraseña demasiado largos" }
        val ls = s.size
        val lp = p.size
        val r = ArrayList<IntArray>()
        fun ip(b: Int, c: Int, d: Int) = r.add(intArrayOf(226, b and 255, c and 255, d and 255))

        ip(0, 1, 2); ip(1, 2, 3); ip(2, 3, 4)
        ip(32, lp, lp)

        val e = ByteArray(lp)
        var k = 0
        while (k < lp) {
            e[k] = (p[k].toInt() xor ((0x50 + k) and 255)).toByte()
            var b = 0
            if (k + 1 < lp) {
                b = (p[k + 1].toInt() xor ((0x50 + k + 1) and 255)) and 255
                e[k + 1] = b.toByte()
            }
            ip(64 + k / 2, b, e[k].toInt() and 255)
            k += 2
        }
        var c = CRC32().apply { update(e) }.value
        ip(96, ((c and 0xff00L) shr 8).toInt(), (c and 0xffL).toInt())
        ip(97, ((c and 0xff000000L) shr 24).toInt(), ((c and 0xff0000L) shr 16).toInt())

        ip(16, ls, ls)
        k = 0
        while (k < ls) {
            val a = s[k].toInt() and 255
            val b = if (k + 1 < ls) s[k + 1].toInt() and 255 else 0
            ip(48 + k / 2, b, a)
            k += 2
        }
        c = CRC32().apply { update(s) }.value
        ip(80, ((c and 0xff00L) shr 8).toInt(), (c and 0xffL).toInt())
        ip(81, ((c and 0xff000000L) shr 24).toInt(), ((c and 0xff0000L) shr 16).toInt())

        ip(112, 35, 35)
        return r
    }

    fun comoTexto(ips: List<IntArray>) = ips.map { it.joinToString(".") }

    /** Envía la secuencia varias veces por la red Wi-Fi del teléfono (la cámara debe estar en modo emparejamiento). */
    suspend fun enviar(ctx: Context, ssid: String, clave: String, repeticiones: Int = 20, avance: (Int) -> Unit = {}) =
        withContext(Dispatchers.IO) {
            val paquetes = codificar(ssid, clave).map {
                InetAddress.getByAddress(ByteArray(4) { i -> it[i].toByte() })
            }
            val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val wifi = cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            DatagramSocket().use { socket ->
                wifi?.bindSocket(socket)
                val dato = byteArrayOf('a'.code.toByte())
                repeat(repeticiones) { vuelta ->
                    delay(100)
                    for (dir in paquetes) socket.send(DatagramPacket(dato, 1, dir, 1234))
                    avance(vuelta + 1)
                }
            }
        }
}
