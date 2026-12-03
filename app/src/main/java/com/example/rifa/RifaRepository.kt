package com.example.rifa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.TreeMap

/**
 * Persistencia local simple: JSON en SharedPreferences.
 * Mapas número -> nombre, número -> método de pago y número -> reserva.
 * El formato guardado no cambia: los datos existentes se siguen leyendo igual.
 * Ambos métodos hacen entrada/salida de disco: llámalos FUERA del hilo principal.
 */
class RifaRepository(context: Context, prefsName: String) {
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    /** Todo el estado guardado. */
    class Data(
        val participants: Map<Int, String>,
        val payments: Map<Int, PaymentMethod>,
        val groups: Map<Int, String>
    )

    fun loadAll(): Data {
        val participants = TreeMap<Int, String>()
        val arr = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            participants[o.getInt("number")] = o.getString("name")
        }

        val payments = TreeMap<Int, PaymentMethod>()
        val payArr = JSONArray(prefs.getString(KEY_PAYMENTS, "[]") ?: "[]")
        for (i in 0 until payArr.length()) {
            val o = payArr.getJSONObject(i)
            val m = runCatching { PaymentMethod.valueOf(o.getString("method")) }.getOrNull() ?: continue
            payments[o.getInt("number")] = m
        }

        val groups = TreeMap<Int, String>()
        val groupArr = JSONArray(prefs.getString(KEY_GROUPS, "[]") ?: "[]")
        for (i in 0 until groupArr.length()) {
            val o = groupArr.getJSONObject(i)
            groups[o.getInt("number")] = o.getString("group")
        }
        return Data(participants, payments, groups)
    }

    /** Guarda los tres mapas con una sola escritura (antes eran hasta tres por cada acción). */
    fun saveAll(participants: Map<Int, String>, payments: Map<Int, PaymentMethod>, groups: Map<Int, String>) {
        val arr = JSONArray()
        participants.forEach { (n, name) -> arr.put(JSONObject().put("number", n).put("name", name)) }
        val payArr = JSONArray()
        payments.forEach { (n, m) -> payArr.put(JSONObject().put("number", n).put("method", m.name)) }
        val groupArr = JSONArray()
        groups.forEach { (n, id) -> groupArr.put(JSONObject().put("number", n).put("group", id)) }
        prefs.edit()
            .putString(KEY, arr.toString())
            .putString(KEY_PAYMENTS, payArr.toString())
            .putString(KEY_GROUPS, groupArr.toString())
            .apply()
    }

    /** ¿Este perfil ya se vinculó con la nube en este teléfono? La primera vez se sube lo local; después manda la nube. */
    fun isCloudLinked(): Boolean = prefs.getBoolean(KEY_LINKED, false)

    fun setCloudLinked() {
        prefs.edit().putBoolean(KEY_LINKED, true).apply()
    }

    /** Copia de seguridad de lo local por si la nube (que manda) trae algo distinto. Se guarda una sola vez. */
    fun backupBeforeCloud() {
        if (prefs.contains(KEY_BACKUP_PARTICIPANTS)) return
        val participants = prefs.getString(KEY, null) ?: return
        prefs.edit()
            .putString(KEY_BACKUP_PARTICIPANTS, participants)
            .putString(KEY_BACKUP_PAYMENTS, prefs.getString(KEY_PAYMENTS, "[]"))
            .putString(KEY_BACKUP_GROUPS, prefs.getString(KEY_GROUPS, "[]"))
            .apply()
    }

    private companion object {
        const val KEY = "participants"
        const val KEY_PAYMENTS = "payments"
        const val KEY_GROUPS = "groups"
        const val KEY_LINKED = "cloud_linked"
        const val KEY_BACKUP_PARTICIPANTS = "backup_participants"
        const val KEY_BACKUP_PAYMENTS = "backup_payments"
        const val KEY_BACKUP_GROUPS = "backup_groups"
    }

}
