package com.example.rifa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList

// ---------------------------------------------------------------- TABLERO
@Composable
fun BoardScreen(participants: Map<Int, String>, onAdd: () -> Unit) {
    // applicationContext: el dibujado en segundo plano no retiene la Activity
    val appCtx = LocalContext.current.applicationContext
    val keys = remember(participants) { participants.keys.toSet() }
    // Se genera ya como ImageBitmap: no se vuelve a envolver en cada recomposición
    val bitmap by produceState<ImageBitmap?>(null, keys) {
        value = withContext(Dispatchers.Default) { ImageRenderer.renderBoard(appCtx, keys).asImageBitmap() }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            bitmap?.let {
                Image(it, contentDescription = "Tablero", modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.FillWidth)
            }
        }
        FloatingActionButton(
            onClick = onAdd,
            shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "Agregar número")
        }
    }
}

@Composable
fun ShareFab(modifier: Modifier, onClick: () -> Unit) {
    FloatingActionButton(onClick = onClick, shape = CircleShape, modifier = modifier) {
        Icon(Icons.Default.Share, contentDescription = "Compartir")
    }
}

// ---------------------------------------------------------------- FORMULARIO (AGREGAR / EDITAR)
@Composable
fun FormScreen(vm: RifaViewModel, originalNumber: Int?, buttonText: String, onDone: (Int) -> Unit) {
    val current = vm.participants.value
    val isEdit = originalNumber != null
    val numbers = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf(originalNumber?.let { "%02d".format(it) } ?: "") }
    var name by rememberSaveable { mutableStateOf(originalNumber?.let { current[it] } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            numbers.forEachIndexed { i, text ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { numbers[i] = it.filter(Char::isDigit).take(2) },
                        label = { Text(if (i == 0) "Número (00 - 99)" else "Número adicional") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    if (!isEdit) {
                        if (i == 0) {
                            IconButton(onClick = { numbers.add("") }) {
                                Icon(Icons.Default.Add, contentDescription = "Añadir otro número")
                            }
                        } else {
                            IconButton(onClick = { numbers.removeAt(i) }) {
                                Icon(Icons.Default.Close, contentDescription = "Quitar número")
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nombre del participante") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
        Button(onClick = {
            if (isEdit) {
                error = vm.validate(numbers[0], name, originalNumber)
                if (error == null) {
                    val saved = numbers[0].toInt()
                    vm.save(originalNumber, saved, name)
                    onDone(saved)
                }
            } else {
                error = vm.validateMany(numbers, name)
                if (error == null) {
                    val nums = numbers.filter { it.isNotBlank() }.map { it.toInt() }
                    vm.saveMany(nums, name)
                    onDone(nums.first())
                }
            }
        }) { Text(buttonText) }
    }
}

// ---------------------------------------------------------------- BOLETA
@Composable
fun TicketScreen(
    participants: Map<Int, String>,
    payments: Map<Int, PaymentMethod>,
    number: Int,
    reservation: List<Int>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkPaid: (PaymentMethod) -> Unit,
    onMarkPending: () -> Unit
) {
    val ctx = LocalContext.current          // Activity: solo para abrir WhatsApp
    val appCtx = ctx.applicationContext     // para dibujar en segundo plano sin retener la Activity
    val scope = rememberCoroutineScope()
    val bitmap by produceState<ImageBitmap?>(null, number) {
        value = withContext(Dispatchers.Default) { ImageRenderer.renderBoleta(appCtx, number).asImageBitmap() }
    }
    var confirm by remember { mutableStateOf(false) }
    var pickMethod by remember { mutableStateOf(false) }
    val taken = participants.containsKey(number)
    val method = payments[number]
    val isPaid = taken && method != null

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
            bitmap?.let {
                Image(it, contentDescription = "Boleta", modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.FillWidth)
            }
            Text(
                participants[number]?.let {
                    "Participante: $it" + if (isPaid) " (PAGADA · ${method!!.label})" else " (PENDIENTE)"
                } ?: "Casilla libre",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp)
            )

            if (reservation.size > 1) {
                Text(
                    "Esta reserva incluye ${reservation.size} boletas (${reservation.joinToString { "%02d".format(it) }}). Al compartir se envían todas.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (taken) {
                if (isPaid) {
                    OutlinedButton(
                        onClick = onMarkPending,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Marcar como pendiente") }
                } else {
                    Button(
                        onClick = { pickMethod = true },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) { Text("Marcar como pagada") }
                }
            } else {
                Text(
                    "Registra primero al comprador (botón Editar) para habilitar el pago.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onEdit, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Edit, null); Spacer(Modifier.height(0.dp)); Text("  Editar")
                }
                Button(
                    onClick = { confirm = true }, enabled = taken, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Icon(Icons.Default.Delete, null); Text("  Eliminar") }
            }
        }
        ShareFab(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            scope.launch {
                // Cada boleta se dibuja y se guarda en segundo plano, una a la vez
                shareToWhatsApp(ctx, reservation.map { n -> "boleta_%02d".format(n) to { ImageRenderer.renderBoleta(appCtx, n) } })
            }
        }
    }

    if (pickMethod) {
        AlertDialog(
            onDismissRequest = { pickMethod = false },
            title = { Text("Método de pago") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        Button(
                            onClick = { pickMethod = false; onMarkPaid(m) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(m.label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickMethod = false }) { Text("Cancelar") } }
        )
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Eliminar reserva") },
            text = { Text("¿Liberar el %02d (${participants[number] ?: ""})?".format(number)) },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } }
        )
    }
}
