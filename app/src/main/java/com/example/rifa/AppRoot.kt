package com.example.rifa

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.DisposableEffect

/** Crea el ViewModel de datos de UN usuario concreto (cada usuario tiene su propio archivo de datos). */
private class RifaViewModelFactory(private val app: Application, private val user: String) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = RifaViewModel(app, user) as T
}

/** Decide qué se ve: nada (cargando), el login, o la app del usuario con sesión iniciada. */
@Composable
fun AppRoot(resetSignal: Int) {
    val session: SessionViewModel = viewModel()
    val state by session.state.collectAsState()

    when (val s = state) {
        SessionState.Loading -> Unit   // pantalla negra unos milisegundos
        SessionState.LoggedOut -> LoginScreen(session)
        is SessionState.LoggedIn -> {
            val app = LocalContext.current.applicationContext as Application
            // key por usuario: cada perfil usa su propio ViewModel y su propio archivo; nunca se mezclan
            val vm: RifaViewModel = viewModel(key = "rifa_${s.user}", factory = RifaViewModelFactory(app, s.user))
            // Sincronización en tiempo real: se activa al entrar y se detiene al cerrar sesión / salir
            DisposableEffect(vm) {
                vm.startSync()
                onDispose { vm.stopSync() }
            }
            RifaApp(vm, resetSignal, user = s.user, onLogout = session::logout)
        }
    }
}