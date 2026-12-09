package app.sniff.seeker.check

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ProxyResponse(val status: Int, val body: String)

/** A GET against the Sniff proxy. Throws [IOException] when the network fails. */
fun interface ProxyClient {
    @Throws(IOException::class)
    fun get(path: String, query: Map<String, String>): ProxyResponse
}

/**
 * Talks to the Sniff proxy only. The app never calls CoinGecko directly and holds no
 * API key: the proxy adds the key on the server.
 */
class HttpProxyClient(
    private val baseUrl: String = BASE_URL,
    private val timeoutMs: Int = 12_000,
) : ProxyClient {

    override fun get(path: String, query: Map<String, String>): ProxyResponse {
        require(path.startsWith("/api/")) { "only proxy /api/ routes are allowed" }
        val qs = query.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }
        val url = URL(baseUrl.trimEnd('/') + path + if (qs.isEmpty()) "" else "?$qs")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                val bytes = input.readNBytesCompat(MAX_BODY_BYTES)
                String(bytes, Charsets.UTF_8)
            }.orEmpty()
            return ProxyResponse(status, body)
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    companion object {
        const val BASE_URL = "https://sniff-api.netlify.app"
        const val MAX_BODY_BYTES = 2 * 1024 * 1024
    }
}
