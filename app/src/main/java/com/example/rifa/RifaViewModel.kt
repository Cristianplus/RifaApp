package com.example.rifa

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.TreeMap
import java.util.UUID

class RifaViewModel(app: Application, username: String) : AndroidViewModel(app) {
    // Los datos de este ViewModel son SOLO de [username]
    private val repo = RifaRepository(app, prefsNameFor(username))

    // Nube de ESTE usuario (null si Firebase no está configurado: la app sigue funcionando solo con datos locales)
    @Volatile private var cloud: CloudRepository? = null
    private var syncJob: Job? = null
    private val _participants = MutableStateFlow<Map<Int, String>>(emptyMap())
    val participants: StateFlow<Map<Int, String>> = _participants

    private val _payments = MutableStateFlow<Map<Int, PaymentMethod>>(emptyMap())
    val payments: StateFlow<Map<Int, PaymentMethod>> = _payments
    private val _groups = MutableStateFlow<Map<Int, String>>(emptyMap())
    val groups: StateFlow<Map<Int, String>> = _groups

    /** true cuando los datos guardados ya se leyeron (la lectura de disco se hace en segundo plano). */
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready

    /** Aviso de "hay cambios por guardar": los avisos seguidos se juntan y se escribe en segundo plano. */
    private val saveSignal = Channel<Unit>(Channel.CONFLATED)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val data = repo.loadAll()
            _participants.value = data.participants
            _payments.value = data.payments
            _groups.value = data.groups
            cloud = runCatching { CloudRepository(username) }
                .onFailure { Log.w(TAG, "Nube no disponible: la app funciona solo con datos locales", it) }
                .getOrNull()
            _ready.value = true
            while (true) {
                saveSignal.receive()
                writeAll()
            }
        }
    }

    private fun writeAll() = repo.saveAll(_participants.value, _payments.value, _groups.value)

    /** Actualiza el estado en memoria al instante y pide guardarlo en segundo plano. */
    private fun commit(
        participants: Map<Int, String>? = null,
        payments: Map<Int, PaymentMethod>? = null,
        groups: Map<Int, String>? = null
    ) {
        val before = currentSlots()
        if (participants != null) _participants.value = participants
        if (payments != null) _payments.value = payments
        if (groups != null) _groups.value = groups
        saveSignal.trySend(Unit)
        // Envío inmediato a la nube (solo las casillas que cambiaron); sin conexión queda en cola y se envía al reconectar
        cloud?.pushChanges(before, currentSlots())
    }

    private fun currentSlots() =
        CloudRepository.slotsOf(_participants.value, _payments.value, _groups.value)

    // ---------------------------------------------------------------- sincronización en tiempo real

    /** Activa la sincronización (idempotente). Llamar al entrar a la app con una sesión. */
    fun startSync() {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch(Dispatchers.IO) {
            _ready.first { it }                       // primero siempre se cargan los datos locales
            val c = cloud ?: return@launch

            // 1) Primera vez de este perfil en este teléfono: SUBIR PRIMERO lo local, ANTES de escuchar la nube.
            //    Así una nube vacía nunca puede sobrescribir ni borrar lo que ya hay en el teléfono.
            if (!repo.isCloudLinked()) {
                c.connected().first { it }            // espera a tener conexión
                while (true) {
                    try {
                        linkWithCloud(c)
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "No se pudo vincular con la nube; se reintenta", e)
                        delay(RETRY_MS)
                    }
                }
            }

            // 2) Escucha en tiempo real: cada cambio de otro teléfono (o propio) actualiza el tablero, la lista y CUENTAS
            while (isActive) {
                try {
                    c.slotsFlow().conflate().collect { applyRemote(CloudRepository.parse(it)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Se perdió la escucha de la nube; se reintenta", e)
                    delay(RETRY_MS)
                }
            }
        }
    }

    /** Detiene la escucha (al cerrar sesión o salir). Los datos locales y de la nube no se tocan. */
    fun stopSync() {
        syncJob?.cancel()
        syncJob = null
    }

    private suspend fun linkWithCloud(c: CloudRepository) {
        val uploaded = c.uploadFirstIfNew { currentSlots() }
        // Si la nube ya estaba inicializada (otro teléfono subió primero), manda la nube; se guarda copia de lo local
        if (!uploaded) repo.backupBeforeCloud()
        repo.setCloudLinked()
    }

    /** Aplica el estado que llegó de la nube (sin volver a enviarlo) y lo deja guardado también en el teléfono. */
    private fun applyRemote(d: RifaRepository.Data) {
        if (d.participants == _participants.value && d.payments == _payments.value && d.groups == _groups.value) return
        _participants.value = d.participants
        _payments.value = d.payments
        _groups.value = d.groups
        saveSignal.trySend(Unit)
    }

    /** Devuelve un mensaje de error o null si es válido. [original] = número que se está editando. */
    fun validate(numberText: String, name: String, original: Int?): String? {
        val n = numberText.toIntOrNull() ?: return "Ingresa un número entre 00 y 99"
        if (n !in 0..99) return "El número debe estar entre 00 y 99"
        val owner = _participants.value[n]
        if (owner != null && n != original) return "El %02d ya está asignado a $owner".format(n)
        if (name.isBlank()) return "Ingresa el nombre del participante"
        return null
    }

    fun save(original: Int?, number: Int, name: String) {
        if (!_ready.value) return
        val m = TreeMap(_participants.value)
        val p = _payments.value.toMutableMap()
        val g = _groups.value.toMutableMap()
        if (original != null) {
            m.remove(original)
            p.remove(original)?.let { p[number] = it }
            g.remove(original)?.let { g[number] = it }
        } else {
            p.remove(number)
            g.remove(number)
        }
        m[number] = name.trim()
        commit(m, p, g)
    }

    fun delete(number: Int) {
        if (!_ready.value) return
        val m = TreeMap(_participants.value)
        m.remove(number)
        commit(m, _payments.value - number, _groups.value - number)
    }

    /** Valida el formulario de AGREGAR con uno o varios números. */
    fun validateMany(numberTexts: List<String>, name: String): String? {
        if (name.isBlank()) return "Ingresa el nombre del participante"
        val nums = numberTexts.filter { it.isNotBlank() }
        if (nums.isEmpty()) return "Ingresa al menos un número entre 00 y 99"
        val seen = mutableSetOf<Int>()
        for (t in nums) {
            val n = t.toIntOrNull()
            if (n == null || n !in 0..99) return "Cada número debe estar entre 00 y 99"
            if (!seen.add(n)) return "El %02d está repetido en el formulario".format(n)
            val owner = _participants.value[n]
            if (owner != null) return "El %02d ya está asignado a $owner".format(n)
        }
        return null
    }

    /** Guarda todos los números con el mismo nombre y el mismo identificador de reserva. */
    fun saveMany(numbers: List<Int>, name: String) {
        if (!_ready.value) return
        val m = TreeMap(_participants.value)
        val p = _payments.value.toMutableMap()
        val g = _groups.value.toMutableMap()
        val groupId = UUID.randomUUID().toString()
        numbers.forEach { n ->
            m[n] = name.trim()
            p.remove(n)
            g[n] = groupId
        }
        commit(m, p, g)
    }

    /** Solo si la casilla tiene participante. */
    fun markPaid(number: Int, method: PaymentMethod) {
        if (!_ready.value) return
        if (!_participants.value.containsKey(number)) return
        commit(payments = _payments.value + (number to method))
    }

    fun markPending(number: Int) {
        if (!_ready.value) return
        commit(payments = _payments.value - number)
    }

    private companion object {
        const val TAG = "RifaSync"
        const val RETRY_MS = 10_000L
    }

    override fun onCleared() {
        // Si quedó una escritura pendiente (p. ej., se cerró la app justo después de editar), se completa aquí.
        if (_ready.value && saveSignal.tryReceive().isSuccess) writeAll()
    }
}

/** Números de la misma reserva que [number] (incluido él). Sin reserva registrada, solo [number]. */
fun reservationOf(number: Int, groups: Map<Int, String>, participants: Map<Int, String>): List<Int> {
    val g = groups[number] ?: return listOf(number)
    return groups.filter { it.value == g && participants.containsKey(it.key) }.keys.sorted()
}