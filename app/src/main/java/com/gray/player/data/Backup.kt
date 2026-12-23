package com.gray.player.data

import android.content.Context
import android.content.SharedPreferences
import com.gray.player.Settings
import org.json.JSONArray
import org.json.JSONObject

/**
 * Settings, favorites, history and share addresses as one file, for a new phone or before removing the app.
 * Passwords stay out: they are only readable on the phone that saved them.
 */
object Backup {
    private val names = listOf("settings", "store", "positions", "network")

    private fun prefs(context: Context, name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun write(context: Context): String {
        val out = JSONObject().put("aether", 1)
        for (name in names) {
            val all = JSONObject()
            prefs(context, name).all.forEach { (k, v) ->
                when {
                    name == "network" && k != "smb" -> Unit
                    name == "network" -> all.put(k, typed(withoutPasswords(v as String)))
                    v != null -> all.put(k, typed(v))
                }
            }
            out.put(name, all)
        }
        return out.toString()
    }

    /** Replaces everything saved; the app has to start again afterwards. Throws, with nothing changed, when [text] isn't a backup. */
    fun read(context: Context, text: String) {
        val json = JSONObject(text)
        require(json.optInt("aether") == 1) { "Not an Aether backup" }
        val parsed = names.filter(json::has).associateWith { name ->
            val all = json.getJSONObject(name)
            all.keys().asSequence().associateWith { all.getJSONArray(it) }
        }
        parsed.forEach { (name, values) ->
            val edit = prefs(context, name).edit().clear()
            values.forEach { (k, v) -> edit.put(k, v) }
            edit.commit() // the app is closed right after this
        }
    }

    // JSON can't tell 1 from 1.0, but the settings must come back as the type they were.
    private fun typed(v: Any): JSONArray = when (v) {
        is Boolean -> JSONArray().put("b").put(v)
        is Int -> JSONArray().put("i").put(v)
        is Long -> JSONArray().put("l").put(v)
        is Float -> JSONArray().put("f").put(v.toDouble())
        is Set<*> -> JSONArray().put("set").put(JSONArray(v))
        else -> JSONArray().put("s").put(v.toString())
    }

    private fun SharedPreferences.Editor.put(key: String, v: JSONArray) = when (v.getString(0)) {
        "b" -> putBoolean(key, v.getBoolean(1))
        "i" -> putInt(key, v.getInt(1))
        "l" -> putLong(key, v.getLong(1))
        "f" -> putFloat(key, v.getDouble(1).toFloat())
        "set" -> v.getJSONArray(1).let { a -> putStringSet(key, (0 until a.length()).map(a::getString).toSet()) }
        else -> putString(key, v.getString(1))
    }

    private fun withoutPasswords(smb: String): String {
        val list = JSONArray(smb)
        for (i in 0 until list.length()) list.getJSONObject(i).let { if (it.optString("password").isNotEmpty()) it.put("password", "").put("lost", true) }
        return list.toString()
    }
}
