package com.cam.visor

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/** Pregunta a la cámara por RTSP (DESCRIBE) y traduce la respuesta a un motivo comprensible. */
object Diagnostico {

    suspend fun probar(cam: Camara): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(cam.url())
        val host = uri.host ?: return@withContext "La dirección no tiene IP o dominio."
        val puerto = if (uri.port > 0) uri.port else 554
        val ruta = (uri.encodedPath ?: "/") + (uri.encodedQuery?.let { "?$it" } ?: "")
        val sinClave = "rtsp://$host:$puerto$ruta"
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, puerto), 3000)
                s.soTimeout = 4000
                s.getOutputStream().write(
                    "DESCRIBE $sinClave RTSP/1.0\r\nCSeq: 1\r\nAccept: application/sdp\r\n\r\n".toByteArray(),
                )
                val primera = s.getInputStream().bufferedReader().readLine().orEmpty()
                val codigo = Regex("RTSP/\\d\\.\\d\\s+(\\d{3})").find(primera)?.groupValues?.get(1)
                when (codigo) {
                    "200" -> "La cámara responde y la ruta existe. Si no hay imagen, el video puede estar en H.265 o necesitar otro canal (prueba /live/ch00_1)."
                    "401" -> "La cámara está accesible, pero pide usuario y contraseña (o están mal). Revisa las credenciales."
                    "403" -> "La cámara rechazó el acceso (403). Revisa usuario y contraseña."
                    "404" -> "La cámara responde, pero la ruta \"$ruta\" no existe. Prueba otra de las rutas comunes."
                    null -> "El puerto $puerto está abierto pero no habla RTSP (respondió: \"${primera.take(60)}\")."
                    else -> "La cámara respondió RTSP $codigo."
                }
            }
        } catch (e: java.net.ConnectException) {
            "El puerto $puerto de $host rechazó la conexión: la cámara no tiene RTSP activo (o la IP no es la de la cámara)."
        } catch (e: java.net.SocketTimeoutException) {
            "No hubo respuesta de $host:$puerto. Revisa que la IP sea correcta, que la cámara esté encendida y en el mismo Wi-Fi que el teléfono."
        } catch (e: Exception) {
            "No se pudo probar: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
