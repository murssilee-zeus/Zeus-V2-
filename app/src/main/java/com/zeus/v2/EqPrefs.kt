package com.zeus.v2

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

object EqPrefs {
    private const val PREFS = "zeus_eq_cfg"
    private const val KEY = "config_v1"
    private const val NAMED_KEY = "named_presets_v1"

    /** Cambia al importar, para que la lista en pantalla se vuelva a leer. */
    var namedRevision by mutableIntStateOf(0)
        private set

    /** Archivo exportado: el estado actual mas toda la lista de "Mis configuraciones". */
    fun exportJson(context: Context, current: EqSettings): String {
        val out = JSONObject(current.toJson())
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(NAMED_KEY, "{}") ?: "{}"
        out.put("namedPresets", JSONObject(raw))
        return out.toString()
    }

    /** Suma las configuraciones del archivo a las que ya existen. Devuelve cuantas trajo. */
    fun importNamed(context: Context, json: String): Int {
        val incoming = JSONObject(json).optJSONObject("namedPresets") ?: return 0
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val root = JSONObject(prefs.getString(NAMED_KEY, "{}") ?: "{}")
        val keys = incoming.keys()
        var count = 0
        while (keys.hasNext()) {
            val name = keys.next()
            root.put(name, incoming.getString(name))
            count++
        }
        prefs.edit().putString(NAMED_KEY, root.toString()).apply()
        namedRevision++
        return count
    }

    fun save(context: Context, settings: EqSettings) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, settings.toJson()).apply()
        } catch (e: Throwable) {
            Log.e("ZeusPrefs", "save: ${Log.getStackTraceString(e)}")
        }
    }

    fun saveNamed(context: Context, name: String, settings: EqSettings) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val root = JSONObject(prefs.getString(NAMED_KEY, "{}") ?: "{}")
            root.put(name.trim(), settings.toJson())
            prefs.edit().putString(NAMED_KEY, root.toString()).apply()
        } catch (e: Throwable) { Log.e("ZeusPrefs", "saveNamed: ${Log.getStackTraceString(e)}") }
    }

    fun loadNamed(context: Context, name: String): EqSettings? = try {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val root = JSONObject(prefs.getString(NAMED_KEY, "{}") ?: "{}")
        if (!root.has(name)) null else EqSettings.fromJson(root.getString(name))
    } catch (e: Throwable) { Log.e("ZeusPrefs", "loadNamed: ${Log.getStackTraceString(e)}"); null }

    fun listNamed(context: Context): List<String> = try {
        val root = JSONObject(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(NAMED_KEY, "{}") ?: "{}")
        buildList { val keys = root.keys(); while (keys.hasNext()) add(keys.next()) }.sorted()
    } catch (_: Throwable) { emptyList() }

    fun deleteNamed(context: Context, name: String) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val root = JSONObject(prefs.getString(NAMED_KEY, "{}") ?: "{}")
            root.remove(name)
            prefs.edit().putString(NAMED_KEY, root.toString()).apply()
        } catch (e: Throwable) { Log.e("ZeusPrefs", "deleteNamed: ${Log.getStackTraceString(e)}") }
    }

    fun load(context: Context): EqSettings? {
        return try {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, null) ?: return null
            EqSettings.fromJson(raw)
        } catch (e: Throwable) {
            Log.e("ZeusPrefs", "load: ${Log.getStackTraceString(e)}")
            null
        }
    }
}
