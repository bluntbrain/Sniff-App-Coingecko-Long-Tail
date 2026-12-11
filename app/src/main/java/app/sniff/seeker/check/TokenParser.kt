package app.sniff.seeker.check

import java.time.Instant
import java.time.OffsetDateTime
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Reads the CoinGecko onchain JSON that the proxy passes through. Anything missing,
 * null or oddly shaped becomes null so the rules can say "not enough data".
 */
object TokenParser {

    /** Fields from `/tokens/{address}` or `/tokens/{address}/info`. Null if the body is unusable. */
    data class TokenPart(
        val name: String?,
        val symbol: String?,
        /** The token's picture, only if CoinGecko sent a plain https link. */
        val imageUrl: String? = null,
        val listedOnCoinGecko: Boolean?,
        val liquidityUsd: Double?,
        val volume24hUsd: Double?,
        /** Only in the info response. */
        val holderCount: Long? = null,
        val top10HolderPct: Double? = null,
        val priceUsd: Double? = null,
        val marketCapUsd: Double? = null,
        val fdvUsd: Double? = null,
        val coinId: String? = null,
        val honeypot: Honeypot? = null,
        val mintAuthority: String? = null,
        val freezeAuthority: String? = null,
        val developerAddress: String? = null,
        val developerHoldingPct: Double? = null,
        val launchpadGraduated: Boolean? = null,
        val launchpadProgressPct: Double? = null,
    )

    data class HoldersPart(
        val holders: List<Holder>,
        /** Sum of the 10 biggest wallets. Null if fewer than 10 were listed. */
        val top10Pct: Double?,
    )

    data class PoolsPart(
        /** Every pool the proxy returned, whichever side the token is on. */
        val poolCount: Int,
        /**
         * True when the token is only the second (quote) coin in every pool we got.
         * Those pools are really about the other coin, so the numbers are a rough guide.
         */
        val quoteSideOnly: Boolean,
        val liquidityUsd: Double?,
        val volume24hUsd: Double?,
        val oldestPoolCreatedAt: Instant?,
        /** Null when [quoteSideOnly]: that price is the other coin's, not this token's. */
        val topPoolPriceChange24hPct: Double?,
        /** The same pool's 1 hour change and trading. Null when [quoteSideOnly]. */
        val topPoolPriceChange1hPct: Double? = null,
        val topPoolVolume1hUsd: Double? = null,
        val topPoolVolume24hUsd: Double? = null,
        /** The address of every pool returned. Used to take pools out of the holder list. */
        val poolAddresses: Set<String> = emptySet(),
        /** The first pool where the token is the base coin, or the first pool of all. */
        val mainPoolAddress: String? = null,
        /** The biggest pool's share of the pool money in this list, in percent. */
        val biggestPoolSharePct: Double? = null,
    )

    fun parseToken(body: String): TokenPart? {
        val attrs = attributes(body) ?: return null
        return TokenPart(
            name = text(attrs, "name"),
            symbol = text(attrs, "symbol"),
            imageUrl = ChainArt.imageUrl(text(attrs, "image_url")),
            listedOnCoinGecko = when {
                !attrs.has("coingecko_coin_id") -> null
                else -> text(attrs, "coingecko_coin_id") != null
            },
            liquidityUsd = money(attrs, "total_reserve_in_usd"),
            volume24hUsd = attrs.optJSONObject("volume_usd")?.let { money(it, "h24") },
            holderCount = attrs.optJSONObject("holders")?.let { number(it, "count") }?.takeIf { it >= 0 }?.toLong(),
            top10HolderPct = attrs.optJSONObject("holders")
                ?.optJSONObject("distribution_percentage")
                ?.let { percent(it, "top_10") },
            priceUsd = money(attrs, "price_usd"),
            marketCapUsd = money(attrs, "market_cap_usd"),
            fdvUsd = money(attrs, "fdv_usd"),
            coinId = text(attrs, "coingecko_coin_id"),
            honeypot = honeypot(attrs),
            mintAuthority = text(attrs, "mint_authority")?.lowercase(),
            freezeAuthority = text(attrs, "freeze_authority")?.lowercase(),
            developerAddress = text(attrs, "developer_address"),
            developerHoldingPct = percent(attrs, "developer_holding_percentage"),
            launchpadGraduated = attrs.optJSONObject("launchpad_details")
                ?.let { if (it.isNull("completed")) null else it.opt("completed") as? Boolean },
            launchpadProgressPct = attrs.optJSONObject("launchpad_details")?.let { percent(it, "graduation_percentage") },
        )
    }

    /** CoinGecko sends true, false, "yes", "no" or "unknown". A missing field is null, not "no". */
    private fun honeypot(attrs: JSONObject): Honeypot? {
        if (!attrs.has("is_honeypot") || attrs.isNull("is_honeypot")) return null
        return when (attrs.opt("is_honeypot").toString().trim().lowercase()) {
            "true", "yes" -> Honeypot.YES
            "false", "no" -> Honeypot.NO
            else -> Honeypot.UNKNOWN
        }
    }

    /**
     * Reads `/pools/{pool}`: the share of the pool's liquidity that is locked.
     * [readable] is false when the body is not a pool at all.
     */
    data class PoolDetail(val readable: Boolean, val lockedLiquidityPct: Double?)

    fun parsePoolDetail(body: String): PoolDetail {
        val attrs = attributes(body) ?: return PoolDetail(readable = false, lockedLiquidityPct = null)
        return PoolDetail(readable = true, lockedLiquidityPct = percent(attrs, "locked_liquidity_percentage"))
    }

    /**
     * Reads the proxy's `/api/search` answer. Returns the best-ranked coin whose ticker is
     * exactly [symbol], or a result with none. Null if the body is unusable.
     */
    fun parseTickerSearch(body: String, symbol: String): TickerSearch? {
        val coins = try {
            JSONObject(body).optJSONArray("coins") ?: return null
        } catch (e: JSONException) {
            return null
        }
        val wanted = plainTicker(symbol)
        val same = (0 until coins.length()).mapNotNull { i ->
            val coin = coins.optJSONObject(i) ?: return@mapNotNull null
            val id = text(coin, "id") ?: return@mapNotNull null
            val rank = number(coin, "market_cap_rank")?.toInt()?.takeIf { it > 0 } ?: return@mapNotNull null
            if (text(coin, "symbol")?.let(::plainTicker) != wanted) return@mapNotNull null
            ListedCoin(id = id, name = text(coin, "name"), rank = rank)
        }.minByOrNull { it.rank }
        return TickerSearch(same)
    }

    /** Reads the proxy's `/api/coins/{id}` answer. Null if the body is unusable. */
    fun parseCoinPage(body: String): CoinPage? {
        val coin = try {
            JSONObject(body)
        } catch (e: JSONException) {
            return null
        }
        if (text(coin, "id") == null) return null
        val list = coin.optJSONArray("categories")
        val categories = if (list == null) emptyList() else (0 until list.length()).mapNotNull { i -> (list.opt(i) as? String)?.takeIf { it.isNotBlank() } }
        return CoinPage(rank = number(coin, "market_cap_rank")?.toInt()?.takeIf { it > 0 }, categories = categories)
    }

    /** Reads the proxy's `/api/coins/list` answer into a set of coin ids. Null if the body is unusable. */
    fun parseCoinIds(body: String): Set<String>? {
        val ids = try {
            JSONObject(body).optJSONArray("ids") ?: return null
        } catch (e: JSONException) {
            return null
        }
        return (0 until ids.length()).mapNotNullTo(HashSet(ids.length() * 2)) { i -> (ids.opt(i) as? String)?.takeIf { it.isNotEmpty() } }
    }

    /**
     * Reads one page of the proxy's `/api/exchanges` answer: exchange id to its trust score rank,
     * null where CoinGecko gives the exchange no rank. Null if the body is unusable.
     */
    fun parseExchanges(body: String): Map<String, Int?>? {
        val list = try {
            JSONObject(body).optJSONArray("exchanges") ?: return null
        } catch (e: JSONException) {
            return null
        }
        val out = HashMap<String, Int?>()
        for (i in 0 until list.length()) {
            val exchange = list.optJSONObject(i) ?: continue
            val id = text(exchange, "id") ?: continue
            out[id] = number(exchange, "trust_score_rank")?.toInt()?.takeIf { it > 0 }
        }
        return out
    }

    /**
     * Reads the proxy's `/api/coins/{id}/market_chart` answer. Supply at a point is market cap divided
     * by price. Only points where both are above zero are used. Null when fewer than two such points.
     */
    fun parseSupplyTrend(body: String): SupplyTrend? {
        val (prices, caps) = try {
            val chart = JSONObject(body)
            (chart.optJSONArray("prices") ?: return null) to (chart.optJSONArray("market_caps") ?: return null)
        } catch (e: JSONException) {
            return null
        }
        // (time, supply) for every point that has both numbers.
        val points = (0 until minOf(prices.length(), caps.length())).mapNotNull { i ->
            val price = prices.optJSONArray(i) ?: return@mapNotNull null
            val cap = caps.optJSONArray(i) ?: return@mapNotNull null
            val at = price.optDouble(0)
            val p = price.optDouble(1)
            val c = cap.optDouble(1)
            if (!at.isFinite() || at != cap.optDouble(0) || !p.isFinite() || !c.isFinite() || p <= 0 || c <= 0) null else at to c / p
        }
        if (points.size < 2) return null
        val first = points.first()
        val last = points.last()
        if (last.first <= first.first) return null
        return SupplyTrend(first.second, last.second, Math.round((last.first - first.first) / 86_400_000.0))
    }

    /** A pair side that is a contract address and not a ticker symbol. That is how a DEX ticker is written. */
    fun isContractAddress(side: String?): Boolean = side != null && side.length >= 30

    /**
     * Reads the proxy's `/api/coins/{id}/tickers` answer. [exchangeRanks] is CoinGecko's exchange list
     * (id to trust score rank), or null when it could not be read: then no venue is ranked.
     * Null if the body is unusable.
     */
    fun parseTickers(body: String, exchangeRanks: Map<String, Int?>?, lowRankAbove: Int): TickerMarkets? {
        val tickers = try {
            JSONObject(body).optJSONArray("tickers") ?: return null
        } catch (e: JSONException) {
            return null
        }
        var top: TopTicker? = null
        var topVolume = 0.0
        var exchangeVolume = 0.0
        var lowRankVolume = 0.0
        var count = 0
        for (i in 0 until minOf(tickers.length(), 100)) {
            val ticker = tickers.optJSONObject(i) ?: continue
            count++
            val market = ticker.optJSONObject("market")
            val volume = ticker.optJSONObject("converted_volume")?.let { money(it, "usd") } ?: continue
            // A pair written as contract addresses is a DEX pool. It is skipped for both halves:
            // the pool checks already cover it, and CoinGecko's volume for a broken pool can dwarf everything else.
            if (isContractAddress(text(ticker, "base")) || isContractAddress(text(ticker, "target"))) continue
            if (volume > topVolume) {
                topVolume = volume
                top = TopTicker(
                    market = market?.let { text(it, "name") ?: text(it, "identifier") } ?: "an unnamed market",
                    // Only a real true counts. A missing flag is not read as stale.
                    stale = ticker.opt("is_stale") == true,
                    anomaly = ticker.opt("is_anomaly") == true,
                )
            }
            val venue = market?.let { text(it, "identifier") } ?: continue
            if (exchangeRanks == null || !exchangeRanks.containsKey(venue)) continue
            exchangeVolume += volume
            val rank = exchangeRanks[venue]
            if (rank == null || rank > lowRankAbove) lowRankVolume += volume
        }
        return TickerMarkets(
            tickerCount = count,
            top = top,
            exchangeVolumeUsd = if (exchangeRanks == null) null else exchangeVolume,
            lowRankVolumeUsd = if (exchangeRanks == null) null else lowRankVolume,
        )
    }

    /** "$WIF" and "wif" are the same ticker. */
    fun plainTicker(symbol: String): String = symbol.trim().removePrefix("$").lowercase()

    /** Reads `/tokens/{address}/top_holders`. Null if the body is unusable or lists nobody. */
    fun parseHolders(body: String): HoldersPart? {
        val list = try {
            attributes(body)?.optJSONArray("holders") ?: return null
        } catch (e: JSONException) {
            return null
        }
        val holders = (0 until list.length()).mapNotNull { i ->
            val item = list.optJSONObject(i) ?: return@mapNotNull null
            val address = text(item, "address") ?: return@mapNotNull null
            val pct = percent(item, "percentage") ?: return@mapNotNull null
            Holder(rank = item.optInt("rank", i + 1), address = address, label = text(item, "label"), percentage = pct)
        }.sortedByDescending { it.percentage }
        if (holders.isEmpty()) return null
        return HoldersPart(
            holders = holders,
            top10Pct = holders.takeIf { it.size >= 10 }?.take(10)?.sumOf { it.percentage }?.coerceAtMost(100.0),
        )
    }

    /**
     * A token's pool list also holds pools where it is the quote coin, for example
     * "MONERO / SOL" in the list for SOL. Those describe the other coin. So we judge from
     * pools where [address] is the base token, and only fall back to all pools if there are none.
     */
    fun parsePools(body: String, address: String, network: String = Networks.SOLANA): PoolsPart? {
        val data: JSONArray = try {
            JSONObject(body).optJSONArray("data") ?: return null
        } catch (e: JSONException) {
            return null
        }
        val pools = (0 until data.length()).mapNotNull { data.optJSONObject(it) }
        // Hex addresses are written in lower case in these ids, whatever capitals were pasted.
        val wanted = "${network}_$address"
        val asBase = pools.filter { baseTokenId(it).equals(wanted, ignoreCase = address.startsWith("0x")) }
        val quoteSideOnly = asBase.isEmpty() && pools.isNotEmpty()
        val attrs = (if (quoteSideOnly) pools else asBase).mapNotNull { it.optJSONObject("attributes") }

        val reserves = attrs.mapNotNull { money(it, "reserve_in_usd") }
        val top = attrs.firstOrNull()?.takeIf { !quoteSideOnly }
        val topChange = top?.optJSONObject("price_change_percentage")
        val topVolume = top?.optJSONObject("volume_usd")
        val volumes = attrs.mapNotNull { a -> a.optJSONObject("volume_usd")?.let { money(it, "h24") } }
        return PoolsPart(
            poolCount = data.length(),
            quoteSideOnly = quoteSideOnly,
            liquidityUsd = reserves.takeIf { it.isNotEmpty() }?.sum(),
            volume24hUsd = volumes.takeIf { it.isNotEmpty() }?.sum(),
            oldestPoolCreatedAt = attrs.mapNotNull { instant(it, "pool_created_at") }.minOrNull(),
            topPoolPriceChange24hPct = topChange?.let { number(it, "h24") },
            topPoolPriceChange1hPct = topChange?.let { number(it, "h1") },
            topPoolVolume1hUsd = topVolume?.let { money(it, "h1") },
            topPoolVolume24hUsd = topVolume?.let { money(it, "h24") },
            poolAddresses = pools.mapNotNull { p -> p.optJSONObject("attributes")?.let { text(it, "address") } }.toSet(),
            mainPoolAddress = attrs.firstOrNull()?.let { text(it, "address") },
            biggestPoolSharePct = reserves.sum().takeIf { it > 0 }?.let { reserves.max() / it * 100 },
        )
    }

    /** One pool from a pool list such as trending pools. */
    data class PoolItem(
        val baseAddress: String,
        /** The first half of a pool name like "BONK / SOL". */
        val baseName: String?,
        val liquidityUsd: Double?,
        val volume24hUsd: Double?,
        val createdAt: Instant?,
        val priceChange24hPct: Double?,
    )

    /** Reads any list of pools. Pools whose base token is not on [network] are skipped. */
    fun parsePoolList(body: String, network: String = Networks.SOLANA): List<PoolItem> {
        val data: JSONArray = try {
            JSONObject(body).optJSONArray("data") ?: return emptyList()
        } catch (e: JSONException) {
            return emptyList()
        }
        return (0 until data.length()).mapNotNull { i ->
            val pool = data.optJSONObject(i) ?: return@mapNotNull null
            val base = baseTokenId(pool)?.takeIf { it.startsWith("${network}_") }?.removePrefix("${network}_")
                ?: return@mapNotNull null
            val attrs = pool.optJSONObject("attributes") ?: return@mapNotNull null
            PoolItem(
                baseAddress = base,
                baseName = text(attrs, "name")?.substringBefore(" / ")?.trim()?.takeIf { it.isNotEmpty() },
                liquidityUsd = money(attrs, "reserve_in_usd"),
                volume24hUsd = attrs.optJSONObject("volume_usd")?.let { money(it, "h24") },
                createdAt = instant(attrs, "pool_created_at"),
                priceChange24hPct = attrs.optJSONObject("price_change_percentage")?.let { number(it, "h24") },
            )
        }
    }

    private fun baseTokenId(pool: JSONObject): String? =
        pool.optJSONObject("relationships")
            ?.optJSONObject("base_token")
            ?.optJSONObject("data")
            ?.let { text(it, "id") }

    /** Puts the pieces together. The token's own totals win over sums of the pools we saw. */
    fun facts(
        address: String,
        info: TokenPart?,
        token: TokenPart?,
        pools: PoolsPart?,
        holders: HoldersPart? = null,
        pool: PoolDetail? = null,
        coin: CoinPage? = null,
    ) = TokenFacts(
        address = address,
        name = info?.name ?: token?.name,
        symbol = info?.symbol ?: token?.symbol,
        imageUrl = info?.imageUrl ?: token?.imageUrl,
        listedOnCoinGecko = info?.listedOnCoinGecko ?: token?.listedOnCoinGecko,
        liquidityUsd = token?.liquidityUsd ?: pools?.liquidityUsd,
        volume24hUsd = token?.volume24hUsd ?: pools?.volume24hUsd,
        poolCount = pools?.poolCount,
        oldestPoolCreatedAt = pools?.oldestPoolCreatedAt,
        priceChange24hPct = pools?.topPoolPriceChange24hPct,
        priceChange1hPct = pools?.topPoolPriceChange1hPct,
        poolVolume1hUsd = pools?.topPoolVolume1hUsd,
        poolVolume24hUsd = pools?.topPoolVolume24hUsd,
        poolsAreQuoteSideOnly = pools?.quoteSideOnly == true,
        top10HolderPct = holders?.top10Pct ?: info?.top10HolderPct,
        holderCount = info?.holderCount,
        topHolders = holders?.holders.orEmpty().take(10),
        priceUsd = token?.priceUsd,
        marketCapUsd = token?.marketCapUsd,
        fdvUsd = token?.fdvUsd,
        coinId = info?.coinId ?: token?.coinId,
        honeypot = info?.honeypot,
        mintAuthority = info?.mintAuthority,
        freezeAuthority = info?.freezeAuthority,
        developerAddress = info?.developerAddress,
        developerHoldingPct = info?.developerHoldingPct,
        launchpadGraduated = info?.launchpadGraduated,
        launchpadProgressPct = info?.launchpadProgressPct,
        poolAddresses = pools?.poolAddresses.orEmpty(),
        mainPoolAddress = pools?.mainPoolAddress,
        biggestPoolSharePct = pools?.biggestPoolSharePct,
        lockedLiquidityPct = pool?.lockedLiquidityPct,
        mainPoolUnreadable = pools?.mainPoolAddress != null && pool?.readable != true,
        coinPage = coin,
    )

    private fun attributes(body: String): JSONObject? = try {
        JSONObject(body).optJSONObject("data")?.optJSONObject("attributes")
    } catch (e: JSONException) {
        null
    }

    private fun text(obj: JSONObject, key: String): String? {
        if (obj.isNull(key)) return null
        val value = obj.opt(key) as? String ?: return null
        return value.trim().takeIf { it.isNotEmpty() }
    }

    /** Numbers arrive as JSON numbers or as strings like "1234.56". */
    private fun number(obj: JSONObject, key: String): Double? {
        if (obj.isNull(key)) return null
        val value = obj.opt(key).toString().toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() }
    }

    private fun money(obj: JSONObject, key: String): Double? = number(obj, key)?.takeIf { it >= 0 }

    private fun percent(obj: JSONObject, key: String): Double? = number(obj, key)?.takeIf { it in 0.0..100.0 }

    private fun instant(obj: JSONObject, key: String): Instant? {
        val raw = text(obj, key) ?: return null
        return try {
            OffsetDateTime.parse(raw).toInstant()
        } catch (e: Exception) {
            null
        }
    }
}
