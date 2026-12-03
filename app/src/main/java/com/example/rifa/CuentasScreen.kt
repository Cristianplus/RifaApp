package com.example.rifa

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

private fun money(v: Int) = "$" + String.format(Locale.US, "%,d", v)
private fun tickets(n: Int) = if (n == 1) "1 boleta pagada" else "$n boletas pagadas"

@Composable
fun CuentasScreen(participants: Map<Int, String>, payments: Map<Int, PaymentMethod>) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Se recalcula solo cuando cambian los datos (no al abrir/cerrar una tarjeta)
    val valid = remember(participants, payments) {
        payments.filterKeys { participants.containsKey(it) }.toSortedMap()
    }
    val byMethod = remember(valid) {
        PaymentMethod.entries.associateWith { m -> valid.filterValues { it == m }.keys.toList() }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PaymentMethod.entries.forEach { m ->
            val nums = byMethod.getValue(m)
            AccountCard(
                title = m.label,
                count = nums.size,
                expanded = open == m.name,
                onClick = { open = if (open == m.name) null else m.name }
            ) {
                nums.forEach { n -> Text("%02d - %s".format(n, participants[n] ?: "")) }
            }
        }
        AccountCard(
            title = "Total",
            count = valid.size,
            expanded = open == "TOTAL",
            onClick = { open = if (open == "TOTAL") null else "TOTAL" }
        ) {
            PaymentMethod.entries.forEach { m ->
                val c = byMethod.getValue(m).size
                Text("${m.label}: ${tickets(c)} · ${money(c * TICKET_PRICE)}")
            }
        }
    }
}

@Composable
private fun AccountCard(
    title: String,
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    detail: @Composable ColumnScope.() -> Unit
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(tickets(count), style = MaterialTheme.typography.bodyLarge)
            Text(
                money(count * TICKET_PRICE),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                if (count == 0) Text("Sin boletas pagadas") else detail()
            }
        }
    }
}