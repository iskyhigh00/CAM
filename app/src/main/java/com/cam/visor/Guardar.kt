package com.cam.visor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** Guarda fotos y videos en la galería del teléfono (carpetas Pictures/Cámara y Movies/Cámara). */
object Guardar {

    fun foto(ctx: Context, bmp: Bitmap, nombre: String): Boolean = runCatching {
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$nombre.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Cámara")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores)!!
        ctx.contentResolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        true
    }.getOrDefault(false)

    /** Copia a la galería un video grabado por VLC en la carpeta privada y borra el original. */
    fun video(ctx: Context, archivo: File): Boolean = runCatching {
        val mime = when (archivo.extension.lowercase()) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "ts" -> "video/mp2t"
            else -> "video/*"
        }
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, archivo.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Cámara")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, valores)!!
        ctx.contentResolver.openOutputStream(uri)!!.use { salida -> archivo.inputStream().use { it.copyTo(salida) } }
        archivo.delete()
        true
    }.getOrDefault(false)

    fun carpetaGrabacion(ctx: Context): File =
        File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "grabaciones").apply { mkdirs() }
}
