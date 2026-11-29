package com.cam.visor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Actualiza la app desde la release `app-latest` del repositorio (la publica GitHub Actions). */
object Actualizador {
    private const val API = "https://api.github.com/repos/iskyhigh00/CAM/releases/tags/app-latest"

    class Nueva(val build: Int, val url: String)

    fun versionActual(ctx: Context): Long =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode

    /** Consulta la release. Lanza una excepción si no hay red o no se entiende la respuesta. */
    suspend fun buscar(): Nueva = withContext(Dispatchers.IO) {
        val con = URL(API).openConnection() as HttpURLConnection
        con.connectTimeout = 8000
        con.readTimeout = 8000
        con.setRequestProperty("Accept", "application/vnd.github+json")
        val json = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        val build = Regex("build\\s+(\\d+)").find(json.optString("body"))?.groupValues?.get(1)?.toInt()
            ?: error("La release no indica su número de versión")
        val assets = json.getJSONArray("assets")
        val url = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name") == "cam.apk" }?.optString("browser_download_url")
            ?: error("La release no tiene el archivo cam.apk")
        Nueva(build, url)
    }

    suspend fun descargar(ctx: Context, url: String, avance: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val carpeta = File(ctx.cacheDir, "apk").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val destino = File(carpeta, "cam.apk")
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 10000
        con.readTimeout = 20000
        val total = con.contentLengthLong
        con.inputStream.use { entrada ->
            destino.outputStream().use { salida ->
                val buf = ByteArray(64 * 1024)
                var leido = 0L
                while (true) {
                    val n = entrada.read(buf)
                    if (n < 0) break
                    salida.write(buf, 0, n)
                    leido += n
                    if (total > 0) avance((leido * 100 / total).toInt())
                }
            }
        }
        destino
    }

    /** Abre el instalador de Android. Devuelve false si primero hay que dar permiso para instalar apps. */
    fun instalar(ctx: Context, apk: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.archivos", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }
}

private sealed interface Estado {
    data object Buscando : Estado
    data object AlDia : Estado
    data class Hay(val nueva: Actualizador.Nueva) : Estado
    data class Descargando(val pct: Int) : Estado
    data object PedirPermiso : Estado
    data class Error(val texto: String) : Estado
}

@Composable
fun DialogoActualizar(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val actual = remember { Actualizador.versionActual(ctx) }
    var estado by remember { mutableStateOf<Estado>(Estado.Buscando) }

    LaunchedEffect(Unit) {
        estado = runCatching { Actualizador.buscar() }.fold(
            onSuccess = { if (it.build > actual) Estado.Hay(it) else Estado.AlDia },
            onFailure = { Estado.Error("No se pudo consultar: ${it.message ?: it.javaClass.simpleName}") },
        )
    }

    fun descargarEInstalar(n: Actualizador.Nueva) {
        estado = Estado.Descargando(0)
        scope.launch {
            estado = runCatching {
                val apk = Actualizador.descargar(ctx, n.url) { estado = Estado.Descargando(it) }
                if (Actualizador.instalar(ctx, apk)) Estado.Hay(n) else Estado.PedirPermiso
            }.getOrElse { Estado.Error("Falló la descarga: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Actualizar la app") },
        text = {
            Column {
                Text("Versión instalada: $actual")
                when (val e = estado) {
                    Estado.Buscando -> Text("Buscando actualizaciones…", Modifier.padding(top = 8.dp))
                    Estado.AlDia -> Text("Ya tienes la última versión.", Modifier.padding(top = 8.dp))
                    is Estado.Hay -> Text("Hay una versión nueva: ${e.nueva.build}.", Modifier.padding(top = 8.dp))
                    is Estado.Descargando -> {
                        Text("Descargando… ${e.pct}%", Modifier.padding(top = 8.dp))
                        LinearProgressIndicator(progress = { e.pct / 100f }, modifier = Modifier.padding(top = 8.dp))
                    }
                    Estado.PedirPermiso -> Text(
                        "Permite a esta app instalar aplicaciones en la pantalla que se abrió, vuelve y toca de nuevo Descargar e instalar.",
                        Modifier.padding(top = 8.dp),
                    )
                    is Estado.Error -> Text(e.texto, Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            val e = estado
            val nueva = when (e) { is Estado.Hay -> e.nueva; else -> null }
            if (nueva != null) Button(onClick = { descargarEInstalar(nueva) }) { Text("Descargar e instalar") }
            else if (e == Estado.PedirPermiso) OutlinedButton(onClick = onCerrar) { Text("Entendido") }
        },
        dismissButton = { OutlinedButton(onClick = onCerrar) { Text("Cerrar") } },
    )
}
