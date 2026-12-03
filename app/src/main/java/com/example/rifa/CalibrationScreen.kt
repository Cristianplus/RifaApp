package com.example.rifa

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/** Herramienta de calibración (solo visible en builds debug). Guarda los valores al instante. */
@Composable
fun CalibrationScreen() {
    val ctx = LocalContext.current
    val appCtx = ctx.applicationContext
    var tab by remember { mutableIntStateOf(0) }
    var grid by remember { Calibration.ensureLoaded(ctx); mutableStateOf(Calibration.grid) }
    var boleta by remember { mutableStateOf(Calibration.boleta) }

    val preview by produceState<Bitmap?>(null, tab, grid, boleta) {
        // Si el control se sigue moviendo, esta espera se cancela y no se dibujan vistas intermedias inútiles
        delay(20)
        value = withContext(Dispatchers.Default) {
            if (tab == 0) ImageRenderer.renderBoard(appCtx, (0..99).toSet(), 720, debug = true, grid = grid)
            else ImageRenderer.renderBoleta(appCtx, 88, 720, boleta)
        }
    }

    fun setGrid(g: GridParams) { grid = g; Calibration.grid = g; Calibration.save(ctx) }
    fun setBoleta(b: BoletaParams) { boleta = b; Calibration.boleta = b; Calibration.save(ctx) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            preview?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tab == 0) Button(onClick = { tab = 0 }) { Text("Tabla") } else OutlinedButton(onClick = { tab = 0 }) { Text("Tabla") }
                if (tab == 1) Button(onClick = { tab = 1 }) { Text("Boleta") } else OutlinedButton(onClick = { tab = 1 }) { Text("Boleta") }
                OutlinedButton(onClick = {
                    Calibration.reset(ctx); grid = Calibration.grid; boleta = Calibration.boleta
                }) { Text("Restaurar") }
            }
            if (tab == 0) {
                ParamRow("izquierda", grid.left, 0f..0.5f) { setGrid(grid.copy(left = it)) }
                ParamRow( "arriba", grid.top, 0f..0.5f) { setGrid(grid.copy(top = it)) }
                ParamRow("derecha", grid.right, 0.5f..1f) { setGrid(grid.copy(right = it)) }
                ParamRow("abajo", grid.bottom, 0.5f..1f) { setGrid(grid.copy(bottom = it)) }
                ParamRow("tamaño", grid.inset, 0f..0.15f) { setGrid(grid.copy(inset = it)) }
            } else {
                ParamRow("horizontal", boleta.x, 0f..1f) { setBoleta(boleta.copy(x = it)) }
                ParamRow("vertical", boleta.y, 0f..1f) { setBoleta(boleta.copy(y = it)) }
                ParamRow("tamaño", boleta.size, 0.02f..0.3f) { setBoleta(boleta.copy(size = it)) }
            }
            SelectionContainer {
                Text(
                    String.format(
                        Locale.US,
                        "",
                        grid.left, grid.top, grid.right, grid.bottom, grid.inset, boleta.x, boleta.y, boleta.size
                    ),
                    fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ParamRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    fun r(v: Float) = ((v * 1000f).roundToInt() / 1000f).coerceIn(range.start, range.endInclusive)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(String.format(Locale.US, "%s %.3f", label, value), fontSize = 12.sp, modifier = Modifier.width(92.dp))
        TextButton(onClick = { onChange(r(value - 0.001f)) }) { Text("−") }
        Slider(value = value, onValueChange = { onChange(r(it)) }, valueRange = range, modifier = Modifier.weight(1f))
        TextButton(onClick = { onChange(r(value + 0.001f)) }) { Text("+") }
    }
}
