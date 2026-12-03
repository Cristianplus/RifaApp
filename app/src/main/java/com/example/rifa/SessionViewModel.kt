package com.example.rifa

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    /** Leyendo la sesión guardada (unos milisegundos, en segundo plano). */
    data object Loading : SessionState
    data object LoggedOut : SessionState
    data class LoggedIn(val user: String) : SessionState
}

class SessionViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SessionRepository(app)
    @Volatile private var users: List<String> = emptyList()

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = repo.load()
            users = loaded.users
            // Sesión recordada: si hay un usuario activo válido, se entra directo a la app
            _state.value = loaded.active?.takeIf { it in loaded.users }
                ?.let { SessionState.LoggedIn(it) } ?: SessionState.LoggedOut
        }
    }

    /** Devuelve un mensaje de error o null si el usuario es válido (ya normalizado a minúsculas). */
    private fun validate(user: String): String? = when {
        user.isEmpty() -> "Escribe un usuario"
        !user.all { it in 'a'..'z' || it in '0'..'9' } -> "Solo letras y números, sin espacios ni símbolos"
        user.length !in MIN_LENGTH..MAX_LENGTH -> "El usuario debe tener entre $MIN_LENGTH y $MAX_LENGTH caracteres"
        else -> null
    }

    /** Inicia sesión. Devuelve un mensaje de error o null si entró. */
    suspend fun login(raw: String): String? {
        val user = raw.trim().lowercase()
        validate(user)?.let { return it }
        if (user in users) {            // ya está en este teléfono: entra sin necesitar internet
            enter(user)
            return null
        }
        // No está en este teléfono: puede haberse creado en otro dispositivo (existe en la nube)
        return when (CloudRepository.userExists(user)) {
            true -> {
                addLocal(user)
                enter(user)
                null
            }
            false -> "Ese usuario no existe. Usa «Crear nuevo usuario»"
            null ->
                if (CloudRepository.isConfigured()) "No se pudo verificar el usuario. Revisa tu conexión a internet"
                else "Ese usuario no existe. Usa «Crear nuevo usuario»"
        }
    }

    /** Crea un usuario nuevo (con datos vacíos) y entra con él. Devuelve un mensaje de error o null. */
    suspend fun register(raw: String): String? {
        val user = raw.trim().lowercase()
        validate(user)?.let { return it }
        if (user in users) return "Ese usuario ya existe"
        // También se revisa la nube, para no duplicar un usuario creado en otro teléfono
        when (CloudRepository.userExists(user)) {
            true -> return "Ese usuario ya existe"
            null -> if (CloudRepository.isConfigured()) {
                return "Necesitas conexión a internet para crear un usuario nuevo (así no se duplican)"
            }
            false -> Unit
        }
        addLocal(user)
        enter(user)
        return null
    }

    private fun addLocal(user: String) {
        users = users + user
        repo.saveUsers(users)
    }

    /** Cierra la sesión. NO borra datos de ningún usuario. */
    fun logout() {
        repo.saveActive(null)
        _state.value = SessionState.LoggedOut
    }

    private fun enter(user: String) {
        repo.saveActive(user)
        _state.value = SessionState.LoggedIn(user)
    }

    companion object {
        const val MIN_LENGTH = 3
        const val MAX_LENGTH = 20
    }
}