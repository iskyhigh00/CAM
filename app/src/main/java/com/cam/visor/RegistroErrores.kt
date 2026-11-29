package com.cam.visor

import android.content.Context
import android.util.Log

/** Guarda el último error que cerró la app para mostrarlo al abrirla de nuevo. */
object RegistroErrores {
    private const val CLAVE = "ultimo_error"

    fun instalar(ctx: Context) {
        val app = ctx.applicationContext
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            runCatching {
                app.getSharedPreferences("errores", Context.MODE_PRIVATE).edit()
                    .putString(CLAVE, Log.getStackTraceString(error).take(6000)).commit()
            }
            anterior?.uncaughtException(hilo, error)
        }
    }

    fun leer(ctx: Context): String? =
        ctx.getSharedPreferences("errores", Context.MODE_PRIVATE).getString(CLAVE, null)

    fun borrar(ctx: Context) {
        ctx.getSharedPreferences("errores", Context.MODE_PRIVATE).edit().remove(CLAVE).apply()
    }
}
