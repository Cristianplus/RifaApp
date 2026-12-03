package com.example.rifa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(
    user: String,
    showCalibrate: Boolean,
    onCuentas: () -> Unit,
    onCalibrar: () -> Unit,
    onLogout: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text(
            "Usuario: $user",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 12.dp)
        )
        NavigationDrawerItem(label = { Text("CUENTAS") }, selected = false, onClick = onCuentas)
        if (showCalibrate) {
            NavigationDrawerItem(label = { Text("CALIBRAR") }, selected = false, onClick = onCalibrar)
        }
        NavigationDrawerItem(label = { Text("CERRAR SESIÓN") }, selected = false, onClick = onLogout)
    }
}