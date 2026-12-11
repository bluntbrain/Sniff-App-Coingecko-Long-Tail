package app.sniff.seeker.check

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The two daily reference lists: fetched once a day at most, never once per check. */
class ReferenceDataTest {
    private var now = Instant.parse("2026-12-11T02:00:00Z")

    private class Fake(var up: Boolean = true, var failPage: Int? = null, var throws: Boolean = false) : ProxyClient {
        val asked = mutableListOf<String>()
        override fun get(path: String, query: Map<String, String>): ProxyResponse {
            asked += path + (query["page"]?.let { "?page=$it" } ?: "")
            if (throws) throw IOException("down")
            if (!up) return ProxyResponse(503, """{"error":"upstream"}""")
            if (path == ReferenceData.COIN_LIST_PATH) return ProxyResponse(200, """{"ids":["dead-coin","gone"]}""")
            val page = query.getValue("page").toInt()
            if (page == failPage) return ProxyResponse(429, "{}")
            // Two full pages and a short third one.
            val size = if (page < 3) ReferenceData.EXCHANGES_PER_PAGE else 2
            val items = (1..size).joinToString(",") { """{"id":"ex-$page-$it","name":"x","trust_score":5,"trust_score_rank":${if (it == 2) "null" else "${(page - 1) * 250 + it}"}}""" }
            return ProxyResponse(200, """{"exchanges":[$items]}""")
        }
    }

    private class MemoryStore : ReferenceStore {
        val saved = mutableMapOf<String, SavedReference>()
        override fun read(name: String) = saved[name]
        override fun write(name: String, saved: SavedReference) {
            this.saved[name] = saved
        }
    }

    @Test
    fun `each list is fetched once and then answered from memory for a day`() {
        val client = Fake()
        val data = ReferenceData(client, { now })
        repeat(50) {
            assertEquals(setOf("dead-coin", "gone"), data.inactiveCoinIds())
            assertEquals(502, data.exchangeRanks()!!.size)
        }
        assertEquals(listOf("/api/coins/list", "/api/exchanges?page=1", "/api/exchanges?page=2", "/api/exchanges?page=3"), client.asked)
        assertEquals(1, data.exchangeRanks()!!["ex-1-1"])
        assertEquals(251, data.exchangeRanks()!!["ex-2-1"])
        assertNull(data.exchangeRanks()!!.getValue("ex-1-2"))

        // 23 hours 59 minutes on: still the same copy. A minute later it is a day old and fetched again.
        now = now.plus(Duration.ofHours(23).plusMinutes(59))
        data.inactiveCoinIds(); data.exchangeRanks()
        assertEquals(4, client.asked.size)
        now = now.plus(Duration.ofMinutes(1))
        data.inactiveCoinIds(); data.exchangeRanks()
        assertEquals(8, client.asked.size)
    }

    @Test
    fun `a list that cannot be fetched is null, and is not asked for again for a minute`() {
        val client = Fake(up = false)
        val data = ReferenceData(client, { now })
        repeat(20) {
            assertNull(data.inactiveCoinIds())
            assertNull(data.exchangeRanks())
        }
        assertEquals(listOf("/api/coins/list", "/api/exchanges?page=1"), client.asked)
        // After the minute it is tried again, and a good answer is kept.
        now = now.plus(ReferenceData.RETRY_AFTER)
        client.up = true
        assertEquals(2, data.inactiveCoinIds()!!.size)
        assertEquals(502, data.exchangeRanks()!!.size)
        assertEquals(6, client.asked.size)
        // A dropped connection is the same as a refused call.
        val down = ReferenceData(Fake(throws = true), { now })
        assertNull(down.inactiveCoinIds())
        assertNull(down.exchangeRanks())
    }

    @Test
    fun `half an exchange list is not a list`() {
        val client = Fake(failPage = 2)
        val store = MemoryStore()
        assertNull(ReferenceData(client, { now }, store).exchangeRanks())
        assertEquals(listOf("/api/exchanges?page=1", "/api/exchanges?page=2"), client.asked)
        assertNull(store.saved["exchanges"])
    }

    @Test
    fun `a saved copy is used after a restart, until it is a day old`() {
        val store = MemoryStore()
        val first = Fake()
        ReferenceData(first, { now }, store).apply { inactiveCoinIds(); exchangeRanks() }
        assertEquals(4, first.asked.size)
        assertEquals(setOf("inactive-coins", "exchanges"), store.saved.keys)

        // A new app start an hour later: nothing is fetched.
        now = now.plus(Duration.ofHours(1))
        val second = Fake()
        val restarted = ReferenceData(second, { now }, store)
        assertEquals(setOf("dead-coin", "gone"), restarted.inactiveCoinIds())
        assertEquals(502, restarted.exchangeRanks()!!.size)
        assertNull(restarted.exchangeRanks()!!.getValue("ex-3-2"))
        assertEquals(emptyList<String>(), second.asked)

        // A day after the fetch the copy is too old. If the proxy is down then, the list is unknown, not stale.
        now = now.plus(Duration.ofHours(23))
        val third = Fake(up = false)
        assertNull(ReferenceData(third, { now }, store).inactiveCoinIds())
        assertEquals(listOf("/api/coins/list"), third.asked)
    }

    @Test
    fun `the disk store keeps a list and its fetch time, and a broken or missing file is just no copy`() {
        val dir = Files.createTempDirectory("sniff-reference").toFile()
        try {
            val store = DiskReferenceStore { dir }
            assertNull(store.read("exchanges"))
            val saved = SavedReference("""{"exchanges":[]}""" + "\nsecond line", now)
            store.write("exchanges", saved)
            assertEquals(saved, store.read("exchanges"))
            assertEquals(listOf("sniff-reference-exchanges.json"), dir.list()!!.toList())
            File(dir, "sniff-reference-inactive-coins.json").writeText("garbage with no time line")
            assertNull(store.read("inactive-coins"))
            // No folder yet, as before the app has started: nothing is read or written, and nothing throws.
            val none = DiskReferenceStore { null }
            none.write("exchanges", saved)
            assertNull(none.read("exchanges"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
