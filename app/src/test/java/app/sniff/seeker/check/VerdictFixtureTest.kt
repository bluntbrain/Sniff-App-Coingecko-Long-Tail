package app.sniff.seeker.check

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The four tokens the verdict rebuild was checked against. Every file under
 * src/test/resources/live/verdict is a whole response saved from the live proxy on
 * 10 December 2026 at about 14:40 UTC. Nothing in them was edited.
 */
class VerdictFixtureTest {
    private val now = Instant.parse("2026-12-10T14:40:00Z")

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/verdict/$name")) { "missing fixture $name" }
            .bufferedReader().use { it.readText() }

    private fun report(name: String, network: String, address: String): TokenReport {
        val facts = TokenParser.facts(
            address,
            TokenParser.parseToken(live("$name-info.json")),
            TokenParser.parseToken(live("$name-token.json")),
            TokenParser.parsePools(live("$name-pools.json"), address, network),
            TokenParser.parseHolders(live("$name-top_holders.json")),
            TokenParser.parsePoolDetail(live("$name-pool.json")),
        ).copy(network = network)
        return VerdictRules.judge(facts, now)
    }

    private fun TokenReport.lines() = reasons.map { "${it.tone}: ${it.text}" }

    @Test
    fun `cirBTC on Arc is danger and names the pool-excluded concentration and the 85 percent wallet`() {
        val report = report("cirbtc", "arc", "0x171a4217b86a807a64eb94757db6849fb4bdbaa0")
        // The raw number CoinGecko gives, pools and all. The old rules read this and said "Looks normal".
        assertEquals(98.8313, report.facts.top10HolderPct!!, 0.0001)
        // The main pool is third in the holder list with 4.07%. It is taken out before anything is added up.
        val spread = VerdictRules.concentration(report.facts)!!
        assertEquals(1, spread.poolsExcluded)
        assertEquals(94.7594, spread.top10ExPoolsPct, 0.0001)
        assertEquals(85.0208, spread.biggestWallet!!.percentage, 0.0001)

        assertEquals(Verdict.DANGER, report.verdict)
        assertEquals(
            "2 red flags in 10 of 12 checks. One is enough. Not run: mint and freeze control and developer wallet.",
            report.headline,
        )
        assertEquals(
            listOf(
                "BAD: Top 10 wallets excluding identified pools: 94.8%. A few wallets could crash the price by selling.",
                "BAD: One wallet that isn't an identified pool holds 85%. It could crash the price alone.",
                "WARN: CoinGecko has no honeypot result and no mint or freeze data for this token, so no contract check ran.",
                "WARN: CoinGecko doesn't say whether the liquidity in its main pool is locked.",
                "WARN: One pool holds 97.9% of its liquidity.",
                "UNKNOWN: CoinGecko has no mint or freeze data for this token.",
                "UNKNOWN: CoinGecko doesn't name a developer wallet for this token.",
                "GOOD: About \$6.4M sits in its trading pools.",
                "GOOD: Its pools hold about 3.4% of its \$189.7M market cap.",
                "GOOD: No price crash in the last day.",
                "GOOD: CoinGecko lists this contract.",
                "GOOD: About 100% of its supply is already in circulation.",
            ),
            report.lines(),
        )
        assertEquals(
            listOf("Exchange and team wallets can't be excluded, so they are still counted.", VerdictRules.NOT_CHECKED_NOTE),
            report.notes,
        )
    }

    @Test
    fun `TWO on Solana passes and says the honeypot check did not run`() {
        val report = report("two", "solana", "7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump")
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals("No red flags in 12 of 13 checks. Not run: honeypot.", report.headline)
        assertEquals(
            listOf(
                "UNKNOWN: CoinGecko has no honeypot result for this token.",
                "GOOD: Top 10 wallets excluding identified pools: 18.6%. It's fairly spread out.",
                "GOOD: The biggest wallet that isn't an identified pool holds 3.7%.",
                "GOOD: Nobody can mint more of it or freeze it.",
                "GOOD: About \$72.5K sits in its trading pools.",
                "GOOD: Its pools hold about 3.8% of its \$1.9M market cap.",
                "GOOD: 100% of the liquidity in its main pool is locked.",
                "GOOD: No price crash in the last day.",
                "GOOD: CoinGecko lists this contract.",
                "GOOD: The developer's wallet holds 0% of it.",
                "GOOD: Its liquidity is spread over more than one pool, and the oldest opened about 1 day ago.",
                "GOOD: About 100% of its supply is already in circulation.",
                "GOOD: It graduated from its launchpad.",
            ),
            report.lines(),
        )
        assertEquals(listOf("Exchange and team wallets can't be excluded on Solana, so they are still counted.", VerdictRules.NOT_CHECKED_NOTE), report.notes)
    }

    @Test
    fun `CLAUDIA on Solana passes and says the honeypot check did not run`() {
        val report = report("claudia", "solana", "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM")
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals("No red flags in 12 of 13 checks. Not run: honeypot.", report.headline)
        assertEquals(
            listOf(
                "UNKNOWN: CoinGecko has no honeypot result for this token.",
                "GOOD: Top 10 wallets excluding identified pools: 18.3%. It's fairly spread out.",
                "GOOD: The biggest wallet that isn't an identified pool holds 4.5%.",
                "GOOD: Nobody can mint more of it or freeze it.",
                "GOOD: About \$369.2K sits in its trading pools.",
                "GOOD: Its pools hold about 2.9% of its \$12.6M market cap.",
                "GOOD: 100% of the liquidity in its main pool is locked.",
                "GOOD: No price crash in the last day.",
                "GOOD: CoinGecko lists this contract.",
                "GOOD: The developer's wallet holds 0% of it.",
                "GOOD: Its liquidity is spread over more than one pool, and the oldest opened about 2 months ago.",
                "GOOD: About 100% of its supply is already in circulation.",
                "GOOD: It graduated from its launchpad.",
            ),
            report.lines(),
        )
        assertEquals(listOf("Exchange and team wallets can't be excluded on Solana, so they are still counted.", VerdictRules.NOT_CHECKED_NOTE), report.notes)
    }

    @Test
    fun `TripleT on Solana passes and says the honeypot check did not run`() {
        val report = report("triplet", "solana", "J8PSdNP3QewKq2Z1JJJFDMaqF7KcaiJhR7gbr5KZpump")
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals("No red flags in 12 of 13 checks. Not run: honeypot.", report.headline)
        assertEquals(
            listOf(
                "UNKNOWN: CoinGecko has no honeypot result for this token.",
                "GOOD: Top 10 wallets excluding identified pools: 19%. It's fairly spread out.",
                "GOOD: The biggest wallet that isn't an identified pool holds 3.3%.",
                "GOOD: Nobody can mint more of it or freeze it.",
                "GOOD: About \$173.1K sits in its trading pools.",
                "GOOD: Its pools hold about 7.8% of its \$2.2M market cap.",
                "GOOD: 99.8% of the liquidity in its main pool is locked.",
                "GOOD: No price crash in the last day.",
                "GOOD: CoinGecko lists this contract.",
                "GOOD: The developer's wallet holds 0% of it.",
                "GOOD: Its liquidity is spread over more than one pool, and the oldest opened about 9 months ago.",
                "GOOD: About 100% of its supply is already in circulation.",
                "GOOD: It graduated from its launchpad.",
            ),
            report.lines(),
        )
        assertEquals(listOf("Exchange and team wallets can't be excluded on Solana, so they are still counted.", VerdictRules.NOT_CHECKED_NOTE), report.notes)
    }

    @Test
    fun `on Solana the pool is found in the holder list by its address and left out`() {
        val report = report("two", "solana", "7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump")
        val spread = VerdictRules.concentration(report.facts)!!
        assertEquals(1, spread.poolsExcluded)
        assertEquals(23.4479, report.facts.top10HolderPct!!, 0.0001)
        assertEquals(18.5764, spread.top10ExPoolsPct, 0.0001)
        assertTrue(report.facts.topHolders.first().address in report.facts.poolAddresses)
    }

    @Test
    fun `the real coin search answer finds a ranked coin with the same ticker and ignores near misses`() {
        val body = live("search-bonk.json")
        val bonk = TokenParser.parseTickerSearch(body, "Bonk")!!.sameTicker!!
        assertEquals("bonk", bonk.id)
        assertEquals("Bonk", bonk.name)
        assertEquals(bonk, TokenParser.parseTickerSearch(body, "\$BONK")!!.sameTicker)
        // "BABYBONK" and "DOBO" are in the same answer. Neither is the ticker "BON".
        assertEquals(TickerSearch(null), TokenParser.parseTickerSearch(body, "BON"))
    }
}
