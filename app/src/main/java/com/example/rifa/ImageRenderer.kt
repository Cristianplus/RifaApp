package com.example.rifa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Compone los Bitmap del tablero y de la boleta (se usan tanto para mostrar como para compartir).
 *
 * Rendimiento: la parte que nunca cambia (fondo + encabezado + tabla + pie, y la plantilla de la boleta)
 * se compone UNA vez por ancho y se guarda; cada render solo copia esa base y dibuja encima las tapas
 * o el número. El resultado es idéntico píxel a píxel al de antes. Llamar siempre fuera del hilo principal.
 */
object ImageRenderer {

    /** Fondo + encabezado + tabla + pie ya compuestos (sin tapas) y dónde queda la tabla dentro. */
    private class BoardBase(val bitmap: Bitmap, val gridTop: Float, val gridHeight: Float)

    // Máximo 2 anchos en memoria (1080 normal + 720 de la pantalla CALIBRAR)
    private val boardBases = LruCache<Int, BoardBase>(2)
    private val boletaBases = LruCache<Int, Bitmap>(2)
    private var tapaTrimmed: Bitmap? = null

    /** Decodifica sin escalar por densidad y con límite de tamaño para ahorrar memoria. */
    private fun decode(ctx: Context, id: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(ctx.resources, id, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1600) sample *= 2
        val o = BitmapFactory.Options().apply { inScaled = false; inSampleSize = sample }
        return BitmapFactory.decodeResource(ctx.resources, id, o)
    }

    /** Escala al ancho dado y libera la imagen original (solo para bitmaps temporales). */
    private fun Bitmap.scaleToWidthAndRecycle(w: Int): Bitmap {
        val scaled = Bitmap.createScaledBitmap(this, w, (height * w.toFloat() / width).roundToInt(), true)
        if (scaled !== this) recycle()
        return scaled
    }

    /** La tapa se recorta a su contenido visible: así encaja exacto en la celda sin márgenes transparentes. */
    @Synchronized
    private fun tapa(ctx: Context): Bitmap = tapaTrimmed ?: run {
        val original = decode(ctx, R.drawable.tapa_numeros)
        val trimmed = trimTransparent(original)
        if (trimmed !== original) original.recycle()
        trimmed
    }.also { tapaTrimmed = it }

    private fun trimTransparent(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) for (x in 0 until w) {
            if ((px[y * w + x] ushr 24) > 16) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX < 0) return b
        return Bitmap.createBitmap(b, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }

    /** Compone (una sola vez por ancho) fondo + encabezado + tabla + pie. */
    @Synchronized
    private fun boardBase(ctx: Context, targetWidth: Int): BoardBase {
        boardBases.get(targetWidth)?.let { return it }

        val header = decode(ctx, R.drawable.header).scaleToWidthAndRecycle(targetWidth)
        val gridImg = decode(ctx, R.drawable.superposicion_numeros).scaleToWidthAndRecycle(targetWidth)
        val footer = decode(ctx, R.drawable.footer).scaleToWidthAndRecycle(targetWidth)
        val fondo = decode(ctx, R.drawable.fondo)

        val totalH = header.height + gridImg.height + footer.height
        val out = Bitmap.createBitmap(targetWidth, totalH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Fondo con recorte centrado (cover)
        val scale = max(targetWidth / fondo.width.toFloat(), totalH / fondo.height.toFloat())
        val srcW = (targetWidth / scale).toInt()
        val srcH = (totalH / scale).toInt()
        val srcL = (fondo.width - srcW) / 2
        val srcT = (fondo.height - srcH) / 2
        c.drawBitmap(fondo, Rect(srcL, srcT, srcL + srcW, srcT + srcH), Rect(0, 0, targetWidth, totalH), paint)

        val gridTop = header.height.toFloat()
        c.drawBitmap(header, 0f, 0f, paint)
        c.drawBitmap(gridImg, 0f, gridTop, paint)
        c.drawBitmap(footer, 0f, gridTop + gridImg.height, paint)

        val base = BoardBase(out, gridTop, gridImg.height.toFloat())
        // Las imágenes sueltas ya no hacen falta: solo se conserva el resultado compuesto
        header.recycle(); gridImg.recycle(); footer.recycle(); fondo.recycle()
        boardBases.put(targetWidth, base)
        return base
    }

    /** Plantilla de la boleta ya escalada al ancho pedido (se guarda y se copia en cada render). */
    @Synchronized
    private fun boletaBase(ctx: Context, targetWidth: Int): Bitmap {
        boletaBases.get(targetWidth)?.let { return it }
        val base = decode(ctx, R.drawable.ejemplo_boleta).scaleToWidthAndRecycle(targetWidth)
        boletaBases.put(targetWidth, base)
        return base
    }

    /** debug = true: tapas semitransparentes + contorno rojo de cada celda (para calibrar). */
    fun renderBoard(
        ctx: Context,
        assigned: Set<Int>,
        targetWidth: Int = 1080,
        debug: Boolean = false,
        grid: GridParams? = null
    ): Bitmap {
        Calibration.ensureLoaded(ctx)
        val g = grid ?: Calibration.grid
        val appCtx = ctx.applicationContext
        val base = boardBase(appCtx, targetWidth)
        val tapa = tapa(appCtx)

        val out = base.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val tapaPaint = Paint(paint).apply { if (debug) alpha = 130 }
        val w = targetWidth.toFloat()
        for (n in assigned) {
            val r = Calibration.cellRect(n, w, base.gridHeight, g)
            c.drawBitmap(tapa, null, RectF(r.left, r.top + base.gridTop, r.right, r.bottom + base.gridTop), tapaPaint)
        }

        if (debug) {
            val line = Paint().apply {
                color = 0xFFFF0000.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f
            }
            val full = g.copy(inset = 0f)
            for (n in 0..99) {
                val r = Calibration.cellRect(n, w, base.gridHeight, full)
                c.drawRect(r.left, r.top + base.gridTop, r.right, r.bottom + base.gridTop, line)
            }
        }
        return out
    }

    fun renderBoleta(
        ctx: Context,
        number: Int,
        targetWidth: Int = 1080,
        p: BoletaParams? = null
    ): Bitmap {
        Calibration.ensureLoaded(ctx)
        val params = p ?: Calibration.boleta
        val out = boletaBase(ctx.applicationContext, targetWidth).copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Calibration.BOLETA_COLOR
            textSize = params.size * out.width
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val text = NUMBER_LABELS[number]
        // Centrado exacto del texto visible en (x, y): se usan los límites reales de los dígitos.
        val b = Rect()
        paint.getTextBounds(text, 0, text.length, b)
        val cx = params.x * out.width
        val cy = params.y * out.height
        c.drawText(text, cx - b.exactCenterX(), cy - b.exactCenterY(), paint)
        return out
    }
}
