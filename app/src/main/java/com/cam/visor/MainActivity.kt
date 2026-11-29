package com.cam.visor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

sealed interface Pantalla {
    data object Lista : Pantalla
    data object Buscar : Pantalla
    data object Emparejar : Pantalla
    data class Editar(val base: Camara, val esNueva: Boolean) : Pantalla
    data class Ver(val camara: Camara) : Pantalla
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val almacen = Almacen(applicationContext)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface { App(almacen) }
            }
        }
    }
}

@Composable
fun App(almacen: Almacen) {
    val camaras = remember { mutableStateListOf<Camara>().apply { addAll(almacen.leer()) } }
    var pantalla by remember { mutableStateOf<Pantalla>(Pantalla.Lista) }

    BackHandler(enabled = pantalla != Pantalla.Lista) { pantalla = Pantalla.Lista }

    when (val p = pantalla) {
        Pantalla.Lista -> PantallaLista(
            camaras = camaras,
            onVer = { pantalla = Pantalla.Ver(it) },
            onEditar = { pantalla = Pantalla.Editar(it, false) },
            onNueva = { pantalla = Pantalla.Editar(Camara(), true) },
            onBuscar = { pantalla = Pantalla.Buscar },
            onEmparejar = { pantalla = Pantalla.Emparejar },
            onBorrar = { camaras.remove(it); almacen.guardar(camaras.toList()) },
        )
        Pantalla.Emparejar -> PantallaEmparejar(onAtras = { pantalla = Pantalla.Lista }, onListo = { pantalla = Pantalla.Buscar })
        Pantalla.Buscar -> PantallaBuscar(
            onAtras = { pantalla = Pantalla.Lista },
            onElegir = { ip -> pantalla = Pantalla.Editar(Camara(nombre = "Cámara $ip", host = ip), true) },
        )
        is Pantalla.Editar -> PantallaEditar(
            base = p.base,
            onAtras = { pantalla = Pantalla.Lista },
            onGuardar = { cam ->
                val i = camaras.indexOfFirst { it.id == cam.id }
                if (i >= 0) camaras[i] = cam else camaras.add(cam)
                almacen.guardar(camaras.toList())
                pantalla = Pantalla.Lista
            },
        )
        is Pantalla.Ver -> Visor(camara = p.camara, onAtras = { pantalla = Pantalla.Lista })
    }
}
