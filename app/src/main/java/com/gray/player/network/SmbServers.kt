package com.gray.player.network

import android.content.Context
import androidx.core.content.edit
import com.gray.player.data.Secrets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A saved SMB share, e.g. a NAS folder. An empty user means guest access. */
data class SmbServer(
    val id: String = UUID.randomUUID().toString(),
    val host: String,
    val share: String,
    val user: String = "",
    val domain: String = "",
    val password: String = "",
    /** The saved password can't be read any more, e.g. on a new phone: it has to be typed again. */
    val passwordLost: Boolean = false,
) {
    val label get() = "$host/$share"
}

/** Saved servers. Passwords are encrypted with a key that never leaves the phone's keystore. */
class SmbServers(context: Context) {
    private val prefs = context.getSharedPreferences("network", Context.MODE_PRIVATE)
    private val _servers = MutableStateFlow(load())
    val servers: StateFlow<List<SmbServer>> = _servers.asStateFlow()

    fun save(server: SmbServer) {
        _servers.update { list -> list.filter { it.id != server.id } + server }
        persist()
    }

    fun remove(id: String) {
        _servers.update { list -> list.filter { it.id != id } }
        persist()
    }

    private fun persist() {
        val json = JSONArray(
            _servers.value.map {
                JSONObject().put("id", it.id).put("host", it.host).put("share", it.share).put("user", it.user)
                    .put("domain", it.domain).put("password", if (it.password.isEmpty()) "" else Secrets.encrypt(it.password)).put("lost", it.passwordLost)
            },
        )
        prefs.edit { putString("smb", json.toString()) }
    }

    private fun load(): List<SmbServer> = runCatching {
        val array = JSONArray(prefs.getString("smb", "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val password = o.optString("password").let { if (it.isEmpty()) "" else Secrets.decrypt(it) }
            SmbServer(
                o.getString("id"), o.getString("host"), o.getString("share"), o.optString("user"), o.optString("domain"),
                password.orEmpty(), passwordLost = password == null || o.optBoolean("lost"),
            )
        }
    }.getOrDefault(emptyList())
}
