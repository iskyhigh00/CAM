package com.cam.visor

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Control PTZ (mover la cámara) por ONVIF. Funciona solo si la cámara soporta ONVIF y PTZ. */
class OnvifPtz(private val cam: Camara) {
    private var ptzUrl: String? = null
    private var token: String? = null

    private suspend fun preparar(): Boolean = withContext(Dispatchers.IO) {
        if (ptzUrl != null && token != null) return@withContext true
        val dispositivo = "http://${cam.host}:${cam.puertoOnvif}/onvif/device_service"
        val caps = soap(
            dispositivo,
            "<GetCapabilities xmlns=\"http://www.onvif.org/ver10/device/wsdl\"><Category>All</Category></GetCapabilities>",
        ) ?: return@withContext false
        val ptz = Regex("PTZ>\\s*<(?:\\w+:)?XAddr>([^<]+)<").find(caps)?.groupValues?.get(1)
        val media = Regex("Media>\\s*<(?:\\w+:)?XAddr>([^<]+)<").find(caps)?.groupValues?.get(1)
        if (ptz == null || media == null) return@withContext false
        val perfiles = soap(
            fijarHost(media),
            "<GetProfiles xmlns=\"http://www.onvif.org/ver10/media/wsdl\"/>",
        ) ?: return@withContext false
        val t = Regex("Profiles[^>]*token=\"([^\"]+)\"").find(perfiles)?.groupValues?.get(1)
            ?: return@withContext false
        ptzUrl = fijarHost(ptz)
        token = t
        true
    }

    suspend fun mover(x: Float, y: Float, zoom: Float): Boolean = withContext(Dispatchers.IO) {
        if (!preparar()) return@withContext false
        val cuerpo = "<ContinuousMove xmlns=\"http://www.onvif.org/ver20/ptz/wsdl\">" +
            "<ProfileToken>$token</ProfileToken><Velocity>" +
            "<PanTilt x=\"$x\" y=\"$y\" xmlns=\"http://www.onvif.org/ver10/schema\"/>" +
            "<Zoom x=\"$zoom\" xmlns=\"http://www.onvif.org/ver10/schema\"/>" +
            "</Velocity></ContinuousMove>"
        soap(ptzUrl!!, cuerpo) != null
    }

    suspend fun parar(): Boolean = withContext(Dispatchers.IO) {
        if (!preparar()) return@withContext false
        val cuerpo = "<Stop xmlns=\"http://www.onvif.org/ver20/ptz/wsdl\"><ProfileToken>$token</ProfileToken>" +
            "<PanTilt>true</PanTilt><Zoom>true</Zoom></Stop>"
        soap(ptzUrl!!, cuerpo) != null
    }

    /** Algunas cámaras anuncian su IP interna; se usa siempre la que escribió la persona. */
    private fun fijarHost(url: String): String {
        val u = URL(url)
        return URL(u.protocol, cam.host, if (u.port > 0) u.port else 80, u.file).toString()
    }

    private fun cabeceraSeguridad(): String {
        if (cam.usuario.isBlank()) return ""
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val formato = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val creado = formato.format(Date())
        val sha = MessageDigest.getInstance("SHA-1")
        sha.update(nonce); sha.update(creado.toByteArray()); sha.update(cam.clave.toByteArray())
        val digest = Base64.encodeToString(sha.digest(), Base64.NO_WRAP)
        val nonce64 = Base64.encodeToString(nonce, Base64.NO_WRAP)
        return "<s:Header><Security s:mustUnderstand=\"1\" xmlns=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd\">" +
            "<UsernameToken><Username>${escapar(cam.usuario)}</Username>" +
            "<Password Type=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest\">$digest</Password>" +
            "<Nonce EncodingType=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary\">$nonce64</Nonce>" +
            "<Created xmlns=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd\">$creado</Created>" +
            "</UsernameToken></Security></s:Header>"
    }

    private fun escapar(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun soap(url: String, cuerpo: String): String? = runCatching {
        val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<s:Envelope xmlns:s=\"http://www.w3.org/2003/05/soap-envelope\">" +
            cabeceraSeguridad() + "<s:Body>$cuerpo</s:Body></s:Envelope>"
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 3000
        con.readTimeout = 3000
        con.requestMethod = "POST"
        con.doOutput = true
        con.setRequestProperty("Content-Type", "application/soap+xml; charset=utf-8")
        con.outputStream.use { it.write(xml.toByteArray()) }
        if (con.responseCode == 200) con.inputStream.bufferedReader().use { it.readText() } else null
    }.getOrNull()
}
