package com.gray.player.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** A newer version on the project's releases page. */
data class Release(val name: String, val url: String, val sha256: String?, val size: Long)

sealed interface UpdateState {
    data object None : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val fraction: Float) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Looks for a newer release on GitHub, downloads it and hands it to Android, which asks before installing. */
class Updater(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val version: String get() = info.versionName.orEmpty()
    /** The Play Store build leaves updates to the store. */
    val supported = context.declares(android.Manifest.permission.REQUEST_INSTALL_PACKAGES)

    /** At start: once a day, and silent unless there is something. */
    fun checkDaily() {
        if (supported && System.currentTimeMillis() - prefs.getLong("checked", 0) > 24 * 60 * 60_000L) check(quiet = true)
    }

    fun check(quiet: Boolean = false) {
        if (_state.value is UpdateState.Checking || _state.value is UpdateState.Downloading) return
        if (!quiet) _state.value = UpdateState.Checking
        scope.launch {
            val found = runCatching { newer(http(LATEST) { it.text() }, info.longVersionCode, Build.SUPPORTED_ABIS.toList()) }
            if (found.isSuccess) prefs.edit { putLong("checked", System.currentTimeMillis()) }
            _state.value = found.fold(
                { if (it != null) UpdateState.Available(it) else if (quiet) UpdateState.None else UpdateState.UpToDate },
                { if (quiet) UpdateState.None else UpdateState.Failed("Couldn't check: ${it.message}") },
            )
        }
    }

    fun install(release: Release) {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Downloading(release, 0f)
        scope.launch {
            _state.value = runCatching { open(download(release)) }.fold(
                { UpdateState.Available(release) }, // stays on offer in case the install is cancelled
                { UpdateState.Failed("Couldn't update: ${it.message}") },
            )
        }
    }

    private fun download(release: Release): File {
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, "${release.name}.apk")
        val hash = MessageDigest.getInstance("SHA-256")
        http(release.url) { c ->
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(128 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        hash.update(buffer, 0, n)
                        done += n
                        _state.value = UpdateState.Downloading(release, (done.toFloat() / release.size).coerceIn(0f, 1f))
                    }
                }
            }
        }
        val got = hash.digest().joinToString("") { "%02x".format(it) }
        check(release.sha256 == null || got == release.sha256) { "the download is damaged" }
        return file
    }

    private fun open(apk: File) = context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", apk), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private companion object {
        const val LATEST = "https://api.github.com/repos/Gray010/Aether/releases/latest"
    }
}

/** The release in GitHub's answer, if it is newer than [current] and has an APK for one of this phone's [abis]. */
internal fun newer(json: String, current: Long, abis: List<String>): Release? {
    val o = JSONObject(json)
    val tag = o.getString("tag_name")
    val number = tag.substringAfterLast('.').toLongOrNull() ?: return null
    if (number <= current) return null
    val assets = o.getJSONArray("assets").let { a -> (0 until a.length()).map(a::getJSONObject) }
    // The plain name is the arm64 build, as it always was; the others say which processor they are for.
    val asset = abis.firstNotNullOfOrNull { abi ->
        assets.firstOrNull { it.getString("name") == if (abi == "arm64-v8a") "aether-$number.apk" else "aether-$number-$abi.apk" }
    } ?: return null
    return Release(tag.removePrefix("v"), asset.getString("browser_download_url"), asset.optString("digest").removePrefix("sha256:").ifEmpty { null }, asset.getLong("size"))
}
