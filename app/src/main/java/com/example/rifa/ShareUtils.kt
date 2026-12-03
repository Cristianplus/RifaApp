package com.example.rifa

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

private fun saveToCache(ctx: Context, bitmap: Bitmap, fileName: String): Uri {
    val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "$fileName.png")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
}

/**
 * Envía una o varias imágenes directo a WhatsApp (sin el selector del sistema).
 * Cada imagen se dibuja y se guarda (PNG + disco) en segundo plano, de una en una y liberando su memoria
 * al terminar; solo el lanzamiento de WhatsApp ocurre en el hilo principal.
 */
suspend fun shareToWhatsApp(ctx: Context, images: List<Pair<String, () -> Bitmap>>) {
    val appCtx = ctx.applicationContext
    val uris = withContext(Dispatchers.IO) {
        images.map { (name, render) ->
            val bmp = render()
            try {
                saveToCache(appCtx, bmp, name)
            } finally {
                bmp.recycle()
            }
        }
    }
    for (pkg in WHATSAPP_PACKAGES) {   // WhatsApp normal y, si no está, WhatsApp Business
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        intent.apply {
            type = "image/png"
            setPackage(pkg)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            ctx.startActivity(intent)
            return
        } catch (e: ActivityNotFoundException) {
            // probar el siguiente paquete
        }
    }
    Toast.makeText(ctx, "WhatsApp no está instalado", Toast.LENGTH_LONG).show()
}

/** Renderiza el tablero y lo envía a WhatsApp. */
suspend fun shareBoard(ctx: Context, assigned: Set<Int>) {
    shareToWhatsApp(ctx, listOf("tablero_rifa" to { ImageRenderer.renderBoard(ctx.applicationContext, assigned) }))
}
