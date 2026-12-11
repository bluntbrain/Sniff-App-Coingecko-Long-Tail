package app.sniff.seeker.check

import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** A saved copy of one reference list and when it was fetched. */
data class SavedReference(val body: String, val at: Instant)

/** Where reference lists are kept between app starts. Reading and writing may fail quietly. */
interface ReferenceStore {
    fun read(name: String): SavedReference?
    fun write(name: String, saved: SavedReference)
}

/** Where the app's cache folder is put once it is known. Null in tests and before the app has started. */
object ReferenceFiles {
    @Volatile
    var dir: File? = null
}

/** Keeps each list as one file: the fetch time on the first line, the body after it. */
class DiskReferenceStore(private val dir: () -> File?) : ReferenceStore {
    override fun read(name: String): SavedReference? = try {
        val text = file(name)?.takeIf { it.isFile }?.readText()
        val cut = text?.indexOf('\n') ?: -1
        if (text == null || cut <= 0) null
        else text.substring(0, cut).toLongOrNull()?.let { SavedReference(text.substring(cut + 1), Instant.ofEpochMilli(it)) }
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

    override fun write(name: String, saved: SavedReference) {
        try {
            val target = file(name) ?: return
            val temp = File(target.parentFile, target.name + ".tmp")
            temp.writeText("${saved.at.toEpochMilli()}\n${saved.body}")
            if (!temp.renameTo(target)) temp.delete()
        } catch (e: IOException) {
            // A list that could not be saved is simply fetched again next time.
        } catch (e: SecurityException) {
        }
    }

    private fun file(name: String): File? = dir()?.let { File(it, "sniff-reference-$name.json") }
}

/**
 * CoinGecko's two reference lists: the coins it no longer lists, and its exchanges with their trust
 * score rank. They are big and change slowly, so each is fetched at most once a day and then answered
 * from memory or from [store]. They are never fetched per check.
 *
 * A list that cannot be read comes back as null, and the check that needs it does not run. A failed
 * fetch is not tried again for [RETRY_AFTER].
 */
class ReferenceData(
    private val client: ProxyClient,
    private val now: () -> Instant = Instant::now,
    private val store: ReferenceStore? = null,
) {
    private inner class Slot<T : Any>(val name: String, val parse: (String) -> T?, val fetch: () -> String?) {
        private var value: T? = null
        private var at: Instant? = null
        private var failedAt: Instant? = null

        @Synchronized
        fun get(): T? {
            val time = now()
            value?.let { if (fresh(at, time)) return it }
            // The copy on disk, if it is still inside the day.
            store?.read(name)?.takeIf { fresh(it.at, time) }?.let { saved ->
                parse(saved.body)?.let { parsed ->
                    value = parsed
                    at = saved.at
                    return parsed
                }
            }
            failedAt?.let { if (Duration.between(it, time) < RETRY_AFTER) return null }
            val body = try {
                fetch()
            } catch (e: IOException) {
                null
            }
            val parsed = body?.let(parse)
            if (body == null || parsed == null) {
                failedAt = time
                value = null
                return null
            }
            value = parsed
            at = time
            failedAt = null
            store?.write(name, SavedReference(body, time))
            return parsed
        }

        private fun fresh(then: Instant?, time: Instant): Boolean =
            then != null && !then.isAfter(time) && Duration.between(then, time) < KEEP_FOR
    }

    private val inactive = Slot("inactive-coins", TokenParser::parseCoinIds) {
        client.get(COIN_LIST_PATH, mapOf("status" to "inactive")).let { if (it.status == 200) it.body else null }
    }

    private val exchanges = Slot("exchanges", TokenParser::parseExchanges, ::fetchExchanges)

    /** Ids of the coins CoinGecko no longer lists. Null when the list could not be read. Blocks: call off the main thread. */
    fun inactiveCoinIds(): Set<String>? = inactive.get()

    /** Exchange id to trust score rank, null for an exchange with no rank. Null when the list could not be read. Blocks. */
    fun exchangeRanks(): Map<String, Int?>? = exchanges.get()

    /** Every page of the exchange list, joined into one body. Null if any page fails: half a list would misrank venues. */
    private fun fetchExchanges(): String? {
        val all = JSONArray()
        for (page in 1..MAX_EXCHANGE_PAGES) {
            val response = client.get(EXCHANGES_PATH, mapOf("page" to page.toString()))
            if (response.status != 200) return null
            val ranks = TokenParser.parseExchanges(response.body) ?: return null
            for ((id, rank) in ranks) all.put(JSONObject().put("id", id).put("trust_score_rank", rank ?: JSONObject.NULL))
            if (ranks.size < EXCHANGES_PER_PAGE) return JSONObject().put("exchanges", all).toString()
        }
        // Still full after the last page the proxy allows: the list is not complete, so it is not used.
        return null
    }

    companion object {
        val KEEP_FOR: Duration = Duration.ofHours(24)
        val RETRY_AFTER: Duration = Duration.ofMinutes(1)
        const val COIN_LIST_PATH = "/api/coins/list"
        const val EXCHANGES_PATH = "/api/exchanges"
        const val EXCHANGES_PER_PAGE = 250
        const val MAX_EXCHANGE_PAGES = 8
    }
}
