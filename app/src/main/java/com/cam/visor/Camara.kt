package com.cam.visor

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Una cámara IP. Si [urlCompleta] viene rellena se usa tal cual; si no, se arma con host, puerto y ruta. */
data class Camara(
    val id: String = UUID.randomUUID().toString(),
    val nombre: String = "Cámara",
    val host: String = "",
    val puerto: Int = 554,
    val usuario: String = "",
    val clave: String = "",
    val ruta: String = "/live/ch00_0",
    val urlCompleta: String = "",
    val ptz: Boolean = false,
    val puertoOnvif: Int = 80,
) {
    fun url(): String {
        if (urlCompleta.isNotBlank()) return urlCompleta.trim()
        val cred = if (usuario.isNotBlank()) "${Uri.encode(usuario)}:${Uri.encode(clave)}@" else ""
        val r = if (ruta.startsWith("/")) ruta else "/$ruta"
        return "rtsp://$cred${host.trim()}:$puerto$r"
    }

    fun toJson() = JSONObject().apply {
        put("id", id); put("nombre", nombre); put("host", host); put("puerto", puerto)
        put("usuario", usuario); put("clave", clave); put("ruta", ruta)
        put("urlCompleta", urlCompleta); put("ptz", ptz); put("puertoOnvif", puertoOnvif)
    }

    companion object {
        fun desde(o: JSONObject) = Camara(
            id = o.optString("id", UUID.randomUUID().toString()),
            nombre = o.optString("nombre", "Cámara"),
            host = o.optString("host"),
            puerto = o.optInt("puerto", 554),
            usuario = o.optString("usuario"),
            clave = o.optString("clave"),
            ruta = o.optString("ruta", "/live/ch00_0"),
            urlCompleta = o.optString("urlCompleta"),
            ptz = o.optBoolean("ptz", false),
            puertoOnvif = o.optInt("puertoOnvif", 80),
        )
    }
}

/** Guarda la lista de cámaras en las preferencias privadas de la app. */
class Almacen(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("camaras", Context.MODE_PRIVATE)

    fun leer(): List<Camara> = runCatching {
        val arr = JSONArray(prefs.getString("lista", "[]"))
        (0 until arr.length()).map { Camara.desde(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun guardar(lista: List<Camara>) {
        val arr = JSONArray()
        lista.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("lista", arr.toString()).apply()
    }
}
