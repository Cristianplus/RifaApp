package com.example.rifa

import android.content.Context
import android.graphics.RectF

/**
 * Tabla: fracciones (0..1) del ANCHO/ALTO de superposicion_numeros.
 * left/top/right/bottom = área que ocupa la cuadrícula 10x10 (primer y último borde exterior).
 * inset = recorte de cada tapa como fracción de la celda, para no pisar las líneas divisorias.
 */
data class GridParams(val left: Float, val top: Float, val right: Float, val bottom: Float, val inset: Float)

/**
 * Boleta: fracciones del ANCHO/ALTO de ejemplo_boleta.
 * x, y = CENTRO exacto del recuadro [ N° __ ] donde va el número (el texto se centra en ese punto).
 * size = alto del texto como fracción del ANCHO de la imagen.
 */
data class BoletaParams(val x: Float, val y: Float, val size: Float)

object Calibration {
    // === VALORES POR DEFECTO: pega aquí los que obtengas en la pantalla CALIBRAR ===
    val DEFAULT_GRID = GridParams(left = 0f, top = 0f, right = 1f, bottom = 1f, inset = 0.02f)
    val DEFAULT_BOLETA = BoletaParams(x = 0.30f, y = 0.20f, size = 0.07f)
    const val BOLETA_COLOR = 0xFF000000.toInt()

    // @Volatile: se leen desde hilos de fondo (render) y se escriben desde la pantalla CALIBRAR
    @Volatile var grid = DEFAULT_GRID
    @Volatile var boleta = DEFAULT_BOLETA
    @Volatile private var loaded = false

    private const val PREFS = "calibration"

    /**
     * Lee la calibración guardada la primera vez que se necesita. Se llama desde los hilos de render
     * (fuera del hilo principal), así el arranque de la app no espera lectura de disco.
     */
    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            grid = GridParams(
                p.getFloat("g_left", DEFAULT_GRID.left), p.getFloat("g_top", DEFAULT_GRID.top),
                p.getFloat("g_right", DEFAULT_GRID.right), p.getFloat("g_bottom", DEFAULT_GRID.bottom),
                p.getFloat("g_inset", DEFAULT_GRID.inset)
            )
            boleta = BoletaParams(
                p.getFloat("b_x", DEFAULT_BOLETA.x), p.getFloat("b_y", DEFAULT_BOLETA.y),
                p.getFloat("b_size", DEFAULT_BOLETA.size)
            )
            loaded = true
        }
    }

    fun save(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("g_left", grid.left).putFloat("g_top", grid.top)
            .putFloat("g_right", grid.right).putFloat("g_bottom", grid.bottom)
            .putFloat("g_inset", grid.inset)
            .putFloat("b_x", boleta.x).putFloat("b_y", boleta.y).putFloat("b_size", boleta.size)
            .apply()
    }

    fun reset(ctx: Context) {
        grid = DEFAULT_GRID
        boleta = DEFAULT_BOLETA
        loaded = true
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Rectángulo de la celda n (00..99). Fila = n / 10, columna = n % 10. */
    fun cellRect(n: Int, imageW: Float, imageH: Float, p: GridParams = grid): RectF {
        val cw = (p.right - p.left) * imageW / 10f
        val ch = (p.bottom - p.top) * imageH / 10f
        val l = p.left * imageW + (n % 10) * cw
        val t = p.top * imageH + (n / 10) * ch
        return RectF(l + p.inset * cw, t + p.inset * ch, l + cw - p.inset * cw, t + ch - p.inset * ch)
    }
}
