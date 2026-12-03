package com.example.rifa

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.TreeMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Acceso único a Firebase Realtime Database, con caché en disco (la app sigue funcionando sin conexión
 * y sincroniza al reconectarse). setPersistenceEnabled debe llamarse antes de cualquier otro uso: por eso vive aquí.
 */
object CloudDb {
    val instance: FirebaseDatabase by lazy {
        FirebaseDatabase.getInstance().apply { setPersistenceEnabled(true) }
    }

    /** false si Firebase no está configurado (p. ej. falta google-services.json). */
    fun isAvailable(): Boolean = runCatching { instance }.isSuccess
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}

/**
 * Datos de UN usuario en la nube:
 *   users/{usuario}/slots/{NN}  ->  { name, method?, group? }
 *   users/{usuario}/meta/initialized -> true
 */
class CloudRepository(username: String) {
    private val root = CloudDb.instance.getReference("users").child(username)
    private val slots = root.child("slots")

    /** true mientras hay conexión con el servidor. */
    fun connected(): Flow<Boolean> = callbackFlow {
        val ref = CloudDb.instance.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Boolean::class.java) == true)
            }
            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * SUBIR PRIMERO. Si la nube de este usuario aún no fue inicializada, sube lo local (sin pisar nada que ya
     * exista allá) y deja la marca "initialized" en la misma operación. Devuelve true si subió; false si la nube
     * ya estaba inicializada (entonces la nube manda). [local] se evalúa justo antes de subir.
     */
    suspend fun uploadFirstIfNew(local: () -> Map<Int, Map<String, Any>>): Boolean {
        if (root.child("meta").child("initialized").get().await().exists()) return false
        val inCloud = slots.get().await().children.mapNotNull { it.key }.toSet()
        val updates = HashMap<String, Any?>()
        for ((n, slot) in local()) {
            if (NUMBER_LABELS[n] !in inCloud) updates["slots/${NUMBER_LABELS[n]}"] = slot
        }
        updates["meta/initialized"] = true
        root.updateChildren(updates).await()
        return true
    }

    /** Envía solo las casillas que cambiaron (varias a la vez, en una operación). Sin conexión queda en cola. */
    fun pushChanges(before: Map<Int, Map<String, Any>>, after: Map<Int, Map<String, Any>>) {
        val diff = HashMap<String, Any?>()
        for ((n, slot) in after) if (before[n] != slot) diff[NUMBER_LABELS[n]] = slot
        for (n in before.keys) if (n !in after) diff[NUMBER_LABELS[n]] = null   // null = borrar (casilla libre)
        if (diff.isEmpty()) return
        slots.updateChildren(diff).addOnFailureListener { Log.w("RifaSync", "No se pudo enviar el cambio", it) }
    }

    /** Escucha en tiempo real todas las casillas del usuario: emite al conectar y en cada cambio (propio o remoto). */
    fun slotsFlow(): Flow<DataSnapshot> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot)
            }
            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        slots.addValueEventListener(listener)
        awaitClose { slots.removeEventListener(listener) }
    }

    companion object {
        private fun slotMap(name: String, method: PaymentMethod?, group: String?): Map<String, Any> {
            val m = HashMap<String, Any>()
            m["name"] = name
            if (method != null) m["method"] = method.name
            if (group != null) m["group"] = group
            return m
        }

        /** Los tres mapas locales como casillas de la nube. */
        fun slotsOf(
            participants: Map<Int, String>,
            payments: Map<Int, PaymentMethod>,
            groups: Map<Int, String>
        ): Map<Int, Map<String, Any>> =
            participants.mapValues { (n, name) -> slotMap(name, payments[n], groups[n]) }

        /** Casillas de la nube -> mapas locales. */
        fun parse(snapshot: DataSnapshot): RifaRepository.Data {
            val participants = TreeMap<Int, String>()
            val payments = TreeMap<Int, PaymentMethod>()
            val groups = TreeMap<Int, String>()
            for (child in snapshot.children) {
                val n = child.key?.toIntOrNull() ?: continue
                if (n !in 0..99) continue
                val name = child.child("name").getValue(String::class.java) ?: continue
                participants[n] = name
                child.child("method").getValue(String::class.java)?.let { m ->
                    runCatching { PaymentMethod.valueOf(m) }.getOrNull()?.let { payments[n] = it }
                }
                child.child("group").getValue(String::class.java)?.let { groups[n] = it }
            }
            return RifaRepository.Data(participants, payments, groups)
        }

        /** true/false = el usuario existe / no existe en la nube; null = no se pudo verificar (sin conexión o sin configurar). */
        suspend fun userExists(user: String): Boolean? = withContext(Dispatchers.IO) {
            try {
                withTimeoutOrNull(8_000) {
                    CloudDb.instance.getReference("users").child(user).child("meta").child("initialized")
                        .get().await().exists()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

        suspend fun isConfigured(): Boolean = withContext(Dispatchers.IO) { CloudDb.isAvailable() }
    }
}