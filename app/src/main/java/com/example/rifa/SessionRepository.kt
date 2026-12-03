package com.example.rifa

import android.content.Context
import org.json.JSONArray

/** Lista de usuarios y sesión activa. Archivo propio ("session"): no toca los datos de ningún perfil. */
class SessionRepository(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    class Loaded(val users: List<String>, val active: String?)

    /**
     * Lee usuarios y sesión (fuera del hilo principal).
     * Primera vez con esta versión: crea a admin123 y deja su sesión iniciada, para que la app abra igual que antes.
     */
    fun load(): Loaded {
        if (!prefs.contains(KEY_USERS)) {
            saveUsers(listOf(ADMIN_USER))
            saveActive(ADMIN_USER)
            return Loaded(listOf(ADMIN_USER), ADMIN_USER)
        }
        val arr = JSONArray(prefs.getString(KEY_USERS, "[]") ?: "[]")
        val users = List(arr.length()) { arr.getString(it) }
        return Loaded(users, prefs.getString(KEY_ACTIVE, null))
    }

    fun saveUsers(users: List<String>) {
        val arr = JSONArray()
        users.forEach { arr.put(it) }
        prefs.edit().putString(KEY_USERS, arr.toString()).apply()
    }

    /** null = sin sesión (cerrar sesión). */
    fun saveActive(user: String?) {
        val e = prefs.edit()
        if (user == null) e.remove(KEY_ACTIVE) else e.putString(KEY_ACTIVE, user)
        e.apply()
    }

    private companion object {
        const val KEY_USERS = "users"
        const val KEY_ACTIVE = "active"
    }
}