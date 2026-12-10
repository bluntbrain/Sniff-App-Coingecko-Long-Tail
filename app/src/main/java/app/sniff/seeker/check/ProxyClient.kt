package app.sniff.seeker.check

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ProxyResponse(val status: Int, val body: String)

/** A call to the Sniff proxy. Throws [IOException] when the network fails. */
fun interface ProxyClient {
    @Throws(IOException::class)
    fun get(path: String, query: Map<String, String>): ProxyResponse

    /** Sends a small JSON body. Only the explanation sentence uses this. */
    @Throws(IOException::class)
    fun post(path: String, jsonBody: String): ProxyResponse = throw IOException("post is not supported")

    /** The same, giving up after [timeoutMs] to connect and again to read. */
    @Throws(IOException::class)
    fun post(path: String, jsonBody: String, timeoutMs: Int): ProxyResponse = post(path, jsonBody)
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
        return call(URL(baseUrl.trimEnd('/') + path + if (qs.isEmpty()) "" else "?$qs"), null, timeoutMs)
    }

    override fun post(path: String, jsonBody: String): ProxyResponse = post(path, jsonBody, timeoutMs)

    override fun post(path: String, jsonBody: String, timeoutMs: Int): ProxyResponse {
        require(path.startsWith("/api/")) { "only proxy /api/ routes are allowed" }
        return call(URL(baseUrl.trimEnd('/') + path), jsonBody.toByteArray(Charsets.UTF_8), timeoutMs)
    }

    private fun call(url: URL, body: ByteArray?, timeoutMs: Int): ProxyResponse {
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = if (body == null) "GET" else "POST"
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                val bytes = input.readNBytesCompat(MAX_BODY_BYTES)
                String(bytes, Charsets.UTF_8)
            }.orEmpty()
            return ProxyResponse(status, text)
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
