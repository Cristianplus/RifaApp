package com.example.rifa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/** Inicio de sesión solo con usuario alfanumérico (sin contraseña) y opción de crear un usuario nuevo. */
@Composable
fun LoginScreen(session: SessionViewModel) {
    val appName = stringResource(R.string.app_name)
    var creating by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }   // mientras se verifica el usuario en la nube
    val scope = rememberCoroutineScope()

    fun submit() {
        if (busy) return
        busy = true
        scope.launch {
            error = if (creating) session.register(text) else session.login(text)
            busy = false
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(appName, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(8.dp))
        Text(if (creating) "Crear nuevo usuario" else "Inicia sesión", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                // Solo letras (A-Z) y números; cualquier otro carácter se descarta al escribir
                text = v.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
                    .take(SessionViewModel.MAX_LENGTH)
                error = null
            },
            label = { Text(if (creating) "Nuevo usuario" else "Usuario") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth()
        )
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))

        Button(onClick = { submit() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (creating) "Crear usuario" else "Ingresar")
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { creating = !creating; error = null },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (creating) "Ya tengo usuario" else "Crear nuevo usuario")
        }
    }
}