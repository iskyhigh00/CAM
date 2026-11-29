package com.cam.visor

import android.app.Activity
import android.content.res.Configuration
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun buscarTextura(v: View): TextureView? = when (v) {
    is TextureView -> v
    is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { buscarTextura(v.getChildAt(it)) }
    else -> null
}

@Composable
fun Visor(camara: Camara, onAtras: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val vertical = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE

    var estado by remember { mutableStateOf("Conectando…") }
    var grabando by remember { mutableStateOf(false) }
    var silencio by remember { mutableStateOf(false) }
    var vista by remember { mutableStateOf<VLCVideoLayout?>(null) }

    val libVLC = remember { LibVLC(ctx, arrayListOf("--rtsp-tcp", "--network-caching=300")) }
    val player = remember { MediaPlayer(libVLC) }
    val ptz = remember(camara) { OnvifPtz(camara) }

    // Pantalla encendida y barras del sistema ocultas en horizontal.
    DisposableEffect(vertical) {
        val ventana = (ctx as Activity).window
        val ctl = WindowInsetsControllerCompat(ventana, ventana.decorView)
        if (!vertical) {
            ctl.hide(WindowInsetsCompat.Type.systemBars())
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose { ctl.show(WindowInsetsCompat.Type.systemBars()) }
    }

    DisposableEffect(Unit) {
        player.setEventListener { e ->
            when (e.type) {
                MediaPlayer.Event.Playing -> estado = ""
                MediaPlayer.Event.EncounteredError -> {
                    estado = "No se pudo conectar. Probando la cámara…"
                    scope.launch { estado = "No se pudo conectar.\n\n" + Diagnostico.probar(camara) }
                }
                MediaPlayer.Event.EndReached -> estado = "Se cortó la transmisión."
                MediaPlayer.Event.Buffering -> if (e.buffering < 100f && estado.isNotEmpty()) estado = "Cargando…"
            }
        }
        onDispose {
            player.setEventListener(null)
            if (grabando) player.record(null)
            player.stop()
            player.detachViews()
            player.release()
            libVLC.release()
        }
    }

    LaunchedEffect(vista) {
        val v = vista ?: return@LaunchedEffect
        // Si la vista se recreó (p. ej. al girar la pantalla), hay que soltar la anterior antes de asignar la nueva.
        player.stop()
        runCatching { player.detachViews() }
        player.attachViews(v, null, false, true)
        val media = Media(libVLC, android.net.Uri.parse(camara.url()))
        media.setHWDecoderEnabled(true, false)
        player.media = media
        media.release()
        player.play()
    }

    fun tomarFoto() {
        val bmp = vista?.let { buscarTextura(it)?.bitmap }
        val nombre = "cam_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val ok = bmp != null && Guardar.foto(ctx, bmp, nombre)
        Toast.makeText(ctx, if (ok) "Foto guardada en la galería" else "No se pudo guardar la foto", Toast.LENGTH_SHORT).show()
    }

    fun alternarGrabacion() {
        if (!grabando) {
            grabando = player.record(Guardar.carpetaGrabacion(ctx).absolutePath)
            if (!grabando) Toast.makeText(ctx, "No se pudo iniciar la grabación", Toast.LENGTH_SHORT).show()
        } else {
            player.record(null)
            grabando = false
            scope.launch {
                delay(800)
                val archivos = Guardar.carpetaGrabacion(ctx).listFiles()?.filter { it.isFile } ?: emptyList()
                val ok = archivos.isNotEmpty() && archivos.all { Guardar.video(ctx, it) }
                Toast.makeText(ctx, if (ok) "Video guardado en la galería" else "No se pudo guardar el video", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val controles: @Composable () -> Unit = {
        Controles(
            grabando = grabando, silencio = silencio, conPtz = camara.ptz,
            onFoto = ::tomarFoto, onGrabar = ::alternarGrabacion,
            onAudio = { silencio = !silencio; player.setVolume(if (silencio) 0 else 100) },
            onMover = { x, y, z ->
                scope.launch { if (!ptz.mover(x, y, z)) Toast.makeText(ctx, "La cámara no respondió al control PTZ (ONVIF)", Toast.LENGTH_SHORT).show() }
            },
            onParar = { scope.launch { ptz.parar() } },
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            if (vertical) {
                Row(Modifier.statusBarsPadding().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onAtras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", tint = Color.White) }
                    Text(camara.nombre, color = Color.White)
                }
            }
            Box(
                if (vertical) Modifier.fillMaxWidth().aspectRatio(16 / 9f) else Modifier.fillMaxWidth().weight(1f),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { c -> VLCVideoLayout(c).also { vista = it } },
                )
                if (estado.isNotEmpty()) {
                    Text(estado, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(16.dp))
                }
                if (grabando) Text("● REC", color = Color.Red, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
            if (vertical) Box(Modifier.fillMaxWidth().padding(12.dp)) { controles() }
        }
        if (!vertical) {
            IconButton(onClick = onAtras, Modifier.align(Alignment.TopStart)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", tint = Color.White)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(8.dp)) { controles() }
        }
    }
}

@Composable
private fun Controles(
    grabando: Boolean, silencio: Boolean, conPtz: Boolean,
    onFoto: () -> Unit, onGrabar: () -> Unit, onAudio: () -> Unit,
    onMover: (Float, Float, Float) -> Unit, onParar: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onFoto) { Text("Foto") }
            FilledTonalButton(onClick = onGrabar) { Text(if (grabando) "Detener" else "Grabar") }
            FilledTonalButton(onClick = onAudio) { Text(if (silencio) "Activar audio" else "Silenciar") }
        }
        if (conPtz) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BotonMantener(Icons.Default.KeyboardArrowUp, 0f, 0.5f, 0f, onMover, onParar)
                    Row {
                        BotonMantener(Icons.Default.KeyboardArrowLeft, -0.5f, 0f, 0f, onMover, onParar)
                        Box(Modifier.size(48.dp))
                        BotonMantener(Icons.Default.KeyboardArrowRight, 0.5f, 0f, 0f, onMover, onParar)
                    }
                    BotonMantener(Icons.Default.KeyboardArrowDown, 0f, -0.5f, 0f, onMover, onParar)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BotonMantenerTexto("Zoom +", 0f, 0f, 0.5f, onMover, onParar)
                    BotonMantenerTexto("Zoom −", 0f, 0f, -0.5f, onMover, onParar)
                }
            }
        }
    }
}

/** Mientras el dedo está apoyado la cámara se mueve; al soltar se detiene. */
@Composable
private fun BotonMantener(
    icono: androidx.compose.ui.graphics.vector.ImageVector, x: Float, y: Float, z: Float,
    onMover: (Float, Float, Float) -> Unit, onParar: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = {},
        modifier = Modifier.size(48.dp).pointerInput(Unit) {
            detectTapGestures(onPress = { onMover(x, y, z); tryAwaitRelease(); onParar() })
        },
    ) { Icon(icono, null) }
}

@Composable
private fun BotonMantenerTexto(
    texto: String, x: Float, y: Float, z: Float,
    onMover: (Float, Float, Float) -> Unit, onParar: () -> Unit,
) {
    FilledTonalButton(
        onClick = {},
        modifier = Modifier.pointerInput(Unit) {
            detectTapGestures(onPress = { onMover(x, y, z); tryAwaitRelease(); onParar() })
        },
    ) { Text(texto) }
}
