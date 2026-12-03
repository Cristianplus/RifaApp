package com.example.rifa

/** Usuario principal: es el dueño de TODOS los datos que la app ya tenía antes de existir el inicio de sesión. */
const val ADMIN_USER = "admin123"

/**
 * Archivo de datos de cada usuario (SharedPreferences).
 * - admin123 usa el archivo de siempre ("rifa"): sus datos NO se copian ni se mueven.
 * - Cualquier otro usuario tiene su propio archivo ("rifa_<usuario>"), totalmente separado.
 */
fun prefsNameFor(user: String): String = if (user == ADMIN_USER) "rifa" else "rifa_$user"