package com.example.rifa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import androidx.compose.material3.OutlinedTextFieldDefaults

// Se compila una sola vez (antes se creaba un Regex nuevo en cada llamada)
private val DIACRITICS = Regex("\\p{Mn}+")

/** Ignora mayúsculas, tildes y guiones: "breb" encuentra "Bre-b", "jose" encuentra "José". */
fun String.normalized(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .replace("-", "")
        .lowercase()

/**
 * Datos ya preparados de una fila del menú. Se calculan UNA vez cada vez que cambian los datos
 * (no en cada dibujo ni en cada letra que se escribe en el buscador).
 */
@Immutable
private class DrawerRow(
    val n: Int,
    val numberText: String,
    val label: String,
    val isPaid: Boolean,
    val nameKey: String?,
    val methodKey: String?
)

@Composable
fun NumbersDrawerContent(
    participants: Map<Int, String>,
    payments: Map<Int, PaymentMethod>,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onNumberClick: (Int) -> Unit
) {
    val appName = stringResource(R.string.app_name)
    val q = remember(query) { query.trim().normalized() }
    val rows = remember(participants, payments) {
        List(100) { n ->
            val name = participants[n]
            val method = payments[n]?.takeIf { name != null }
            DrawerRow(
                n = n,
                numberText = NUMBER_LABELS[n],
                label = if (name != null) "${NUMBER_LABELS[n]} - $name" else "${NUMBER_LABELS[n]} - ................................",
                isPaid = method != null,
                nameKey = name?.normalized(),
                methodKey = method?.label?.normalized()
            )
        }
    }
    val visible = remember(rows, q) {
        if (q.isEmpty()) rows
        else rows.filter {
            it.numberText.contains(q) || it.nameKey?.contains(q) == true || it.methodKey?.contains(q) == true
        }
    }

    Column(Modifier.fillMaxHeight()) {
        // Encabezado: nombre de la app + engranaje arriba a la derecha
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(appName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Configuración")
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Buscar...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
        )

        if (visible.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Sin resultados para \"${query.trim()}\"")
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                // key: cada fila se identifica por su número, así al filtrar se reutilizan en vez de recrearse
                items(visible, key = { it.n }) { row ->
                    NumberRow(row, onNumberClick)
                }
            }
        }
    }
}

@Composable
private fun NumberRow(row: DrawerRow, onNumberClick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp)
            .background(if (row.isPaid) PaidGreen else Color.Transparent)
            .border(0.5.dp, MaterialTheme.colorScheme.outline)
            .clickable { onNumberClick(row.n) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            row.label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (row.isPaid) Color.Black else Color.Unspecified,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}