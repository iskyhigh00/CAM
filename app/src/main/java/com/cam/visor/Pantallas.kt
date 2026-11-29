package com.cam.visor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaLista(
    camaras: List<Camara>,
    onVer: (Camara) -> Unit,
    onEditar: (Camara) -> Unit,
    onNueva: () -> Unit,
    onBuscar: () -> Unit,
    onEmparejar: () -> Unit,
    onActualizar: () -> Unit,
    onBorrar: (Camara) -> Unit,
) {
    var porBorrar by remember { mutableStateOf<Camara?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mis cámaras") },
                actions = {
                    IconButton(onClick = onActualizar) { Icon(Icons.Default.Refresh, "Buscar actualización de la app") }
                    IconButton(onClick = onEmparejar) { Icon(Icons.Default.Settings, "Emparejar cámara nueva") }
                    IconButton(onClick = onBuscar) { Icon(Icons.Default.Search, "Buscar en la red") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNueva) { Icon(Icons.Default.Add, "Añadir cámara") }
        },
    ) { margen ->
        if (camaras.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(margen).padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Aún no hay cámaras.\nToca la lupa para buscarlas en tu red o el + para añadir una a mano.")
            }
        } else {
            LazyColumn(Modifier.padding(margen).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(camaras, key = { it.id }) { cam ->
                    Card(Modifier.fillMaxWidth().clickable { onVer(cam) }) {
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(cam.nombre, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                                Text(if (cam.urlCompleta.isNotBlank()) "URL personalizada" else "${cam.host}:${cam.puerto}${cam.ruta}")
                            }
                            IconButton(onClick = { onEditar(cam) }) { Icon(Icons.Default.Edit, "Editar") }
                            IconButton(onClick = { porBorrar = cam }) { Icon(Icons.Default.Delete, "Borrar") }
                        }
                    }
                }
            }
        }
    }
    porBorrar?.let { cam ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { porBorrar = null },
            title = { Text("¿Borrar \"${cam.nombre}\"?") },
            confirmButton = { Button(onClick = { onBorrar(cam); porBorrar = null }) { Text("Borrar") } },
            dismissButton = { OutlinedButton(onClick = { porBorrar = null }) { Text("Cancelar") } },
        )
    }
}

private val RUTAS = listOf(
    "/live/ch00_0", "/live/ch00_1", "/stream1", "/onvif1", "/h264",
    "/Streaming/Channels/101", "/cam/realmonitor?channel=1&subtype=0",
    "/user=admin&password=&channel=1&stream=0.sdp?real_stream",
)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PantallaEditar(base: Camara, onAtras: () -> Unit, onGuardar: (Camara) -> Unit) {
    var nombre by rememberSaveable { mutableStateOf(base.nombre) }
    var host by rememberSaveable { mutableStateOf(base.host) }
    var puerto by rememberSaveable { mutableStateOf(base.puerto.toString()) }
    var usuario by rememberSaveable { mutableStateOf(base.usuario) }
    var clave by rememberSaveable { mutableStateOf(base.clave) }
    var ruta by rememberSaveable { mutableStateOf(base.ruta) }
    var url by rememberSaveable { mutableStateOf(base.urlCompleta) }
    var ptz by rememberSaveable { mutableStateOf(base.ptz) }
    var puertoOnvif by rememberSaveable { mutableStateOf(base.puertoOnvif.toString()) }

    val valido = url.isNotBlank() || host.isNotBlank()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cámara") },
                navigationIcon = { IconButton(onClick = onAtras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
            )
        },
    ) { margen ->
        Column(
            Modifier.padding(margen).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Plantillas:")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { puerto = "554"; ruta = "/live/ch00_0"; puertoOnvif = "80"; url = "" }) { Text("V380 / genérica") }
                OutlinedButton(onClick = {
                    puerto = "554"; puertoOnvif = "8899"; url = ""
                    ruta = "/user=${usuario.ifBlank { "admin" }}&password=$clave&channel=1&stream=0.sdp?real_stream"
                }) { Text("ICSee / XMEye") }
            }
            OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(host, { host = it }, label = { Text("IP o dominio (ej. 192.168.1.50)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(
                puerto, { puerto = it.filter(Char::isDigit) }, label = { Text("Puerto RTSP (normalmente 554)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(usuario, { usuario = it }, label = { Text("Usuario") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(
                clave, { clave = it }, label = { Text("Contraseña") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
            )
            OutlinedTextField(ruta, { ruta = it }, label = { Text("Ruta del video") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("Rutas comunes (prueba hasta que una funcione):")
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RUTAS.forEach { r -> FilterChip(selected = ruta == r, onClick = { ruta = r }, label = { Text(r) }) }
            }
            OutlinedTextField(
                url, { url = it }, label = { Text("URL completa (opcional, reemplaza lo anterior)") },
                placeholder = { Text("rtsp://usuario:clave@192.168.1.50:554/ruta") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Control de movimiento (PTZ por ONVIF)", Modifier.weight(1f))
                Switch(ptz, { ptz = it })
            }
            if (ptz) {
                OutlinedTextField(
                    puertoOnvif, { puertoOnvif = it.filter(Char::isDigit) }, label = { Text("Puerto ONVIF (80, 8080, 2020…)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Button(
                enabled = valido,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onGuardar(
                        base.copy(
                            nombre = nombre.ifBlank { "Cámara" }, host = host.trim(),
                            puerto = puerto.toIntOrNull() ?: 554, usuario = usuario, clave = clave,
                            ruta = ruta, urlCompleta = url.trim(), ptz = ptz,
                            puertoOnvif = puertoOnvif.toIntOrNull() ?: 80,
                        ),
                    )
                },
            ) { Text("Guardar") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaBuscar(onAtras: () -> Unit, onElegir: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var buscando by remember { mutableStateOf(false) }
    var resultados by remember { mutableStateOf<List<Hallazgo>?>(null) }

    fun lanzar() {
        buscando = true
        scope.launch {
            resultados = Descubrimiento.buscar(ctx)
            buscando = false
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { lanzar() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Buscar en la red") },
                navigationIcon = { IconButton(onClick = onAtras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
            )
        },
    ) { margen ->
        Column(Modifier.padding(margen).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Conecta el teléfono al mismo Wi-Fi que la cámara.")
            if (buscando) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.padding(4.dp))
                    Text("Buscando…")
                }
            } else {
                OutlinedButton(onClick = ::lanzar) { Text("Buscar de nuevo") }
            }
            val lista = resultados
            if (lista != null && !buscando) {
                if (lista.isEmpty()) Text("No se encontró nada. Puedes añadir la cámara a mano con su IP (la ves en la app del router).")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lista, key = { it.ip }) { h ->
                        Card(Modifier.fillMaxWidth().clickable { onElegir(h.ip) }) {
                            Column(Modifier.padding(16.dp)) {
                                Text(h.ip, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                                Text(
                                    listOfNotNull(
                                        if (h.rtsp) "RTSP abierto (554)" else null,
                                        if (h.onvif) "ONVIF" else null,
                                    ).joinToString(" · "),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaEmparejar(onAtras: () -> Unit, onListo: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ssid by rememberSaveable { mutableStateOf("") }
    var clave by rememberSaveable { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    var vuelta by remember { mutableStateOf(0) }
    var mensaje by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Emparejar cámara nueva") },
                navigationIcon = { IconButton(onClick = onAtras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
            )
        },
    ) { margen ->
        Column(
            Modifier.padding(margen).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Para cámaras ICSee / XMEye (Xiongmai). Enciende la cámara reseteada, espera a que hable y que esté en modo emparejamiento.")
            Text("Conecta el teléfono al Wi-Fi de 2,4 GHz al que quieres unir la cámara y escribe sus datos:")
            OutlinedTextField(ssid, { ssid = it }, label = { Text("Nombre del Wi-Fi (2,4 GHz)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(
                clave, { clave = it }, label = { Text("Contraseña del Wi-Fi") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
            )
            Text("Aviso: este método envía la contraseña sin cifrar por el aire. Úsalo en tu casa.")
            Button(
                enabled = !enviando && ssid.isNotBlank() && clave.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    enviando = true; mensaje = ""
                    scope.launch {
                        mensaje = runCatching {
                            XmQuickConfig.enviar(ctx, ssid, clave) { vuelta = it }
                            "Enviado. Espera 1–2 minutos a que la cámara se conecte y luego busca en la red."
                        }.getOrElse { "Error: ${it.message}" }
                        enviando = false
                    }
                },
            ) { Text(if (enviando) "Enviando… $vuelta/20" else "Enviar datos a la cámara") }
            if (mensaje.isNotEmpty()) Text(mensaje)
            OutlinedButton(onClick = onListo, modifier = Modifier.fillMaxWidth()) { Text("Buscar cámaras en la red") }
        }
    }
}
