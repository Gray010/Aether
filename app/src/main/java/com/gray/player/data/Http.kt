package com.gray.player.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One small request; [read] gets the open connection. Throws with the server's own words when it refuses. Call off the main thread. */
internal fun <T> http(url: String, headers: Map<String, String> = emptyMap(), body: String? = null, read: (HttpURLConnection) -> T): T {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Aether v2")
        headers.forEach(c::setRequestProperty)
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        if (c.responseCode !in 200..299) throw HttpError(c.responseCode, c.errorStream?.use { it.reader().readText().take(300) }.orEmpty())
        return read(c)
    } finally {
        c.disconnect()
    }
}

internal fun HttpURLConnection.text() = inputStream.use { it.reader().readText() }

internal class HttpError(val code: Int, val answer: String) : IOException("The server answered $code")
