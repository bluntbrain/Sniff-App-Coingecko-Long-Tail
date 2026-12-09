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
        val listedOnCoinGecko: Boolean?,
        val liquidityUsd: Double?,
        val volume24hUsd: Double?,
    )

    data class PoolsPart(
        val poolCount: Int,
        val liquidityUsd: Double?,
        val volume24hUsd: Double?,
        val oldestPoolCreatedAt: Instant?,
        val topPoolPriceChange24hPct: Double?,
    )

    fun parseToken(body: String): TokenPart? {
        val attrs = attributes(body) ?: return null
        return TokenPart(
            name = text(attrs, "name"),
            symbol = text(attrs, "symbol"),
            listedOnCoinGecko = when {
                !attrs.has("coingecko_coin_id") -> null
                else -> text(attrs, "coingecko_coin_id") != null
            },
            liquidityUsd = money(attrs, "total_reserve_in_usd"),
            volume24hUsd = attrs.optJSONObject("volume_usd")?.let { money(it, "h24") },
        )
    }

    fun parsePools(body: String): PoolsPart? {
        val pools: JSONArray = try {
            JSONObject(body).optJSONArray("data") ?: return null
        } catch (e: JSONException) {
            return null
        }
        val attrs = (0 until pools.length()).mapNotNull { pools.optJSONObject(it)?.optJSONObject("attributes") }
        val reserves = attrs.mapNotNull { money(it, "reserve_in_usd") }
        val volumes = attrs.mapNotNull { a -> a.optJSONObject("volume_usd")?.let { money(it, "h24") } }
        return PoolsPart(
            poolCount = pools.length(),
            liquidityUsd = reserves.takeIf { it.isNotEmpty() }?.sum(),
            volume24hUsd = volumes.takeIf { it.isNotEmpty() }?.sum(),
            oldestPoolCreatedAt = attrs.mapNotNull { instant(it, "pool_created_at") }.minOrNull(),
            topPoolPriceChange24hPct = attrs.firstOrNull()
                ?.optJSONObject("price_change_percentage")
                ?.let { number(it, "h24") },
        )
    }

    /** Puts the pieces together. The token's own totals win over sums of the pools we saw. */
    fun facts(address: String, info: TokenPart?, token: TokenPart?, pools: PoolsPart?) = TokenFacts(
        address = address,
        name = info?.name ?: token?.name,
        symbol = info?.symbol ?: token?.symbol,
        listedOnCoinGecko = info?.listedOnCoinGecko ?: token?.listedOnCoinGecko,
        liquidityUsd = token?.liquidityUsd ?: pools?.liquidityUsd,
        volume24hUsd = token?.volume24hUsd ?: pools?.volume24hUsd,
        poolCount = pools?.poolCount,
        oldestPoolCreatedAt = pools?.oldestPoolCreatedAt,
        priceChange24hPct = pools?.topPoolPriceChange24hPct,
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

    private fun instant(obj: JSONObject, key: String): Instant? {
        val raw = text(obj, key) ?: return null
        return try {
            OffsetDateTime.parse(raw).toInstant()
        } catch (e: Exception) {
            null
        }
    }
}
