package app.sniff.seeker.check

/** Small samples in the shape of CoinGecko's onchain API, as passed through by the proxy. */
object Fixtures {
    const val ADDRESS = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    const val POOL_1 = "6oFWm7KPLfxnwMb3z5xwBoXNSPP3JJyirAPqPSiVcnsp"
    const val POOL_2 = "3ne4mWqdYuNiYrYZC9TrA3FcfuFdErghH97vNPbjicr1"

    /** The info answer with the contract fields CoinGecko sends for a Solana token. */
    val INFO_CHECKED = """
        {"data":{"id":"solana_$ADDRESS","type":"token","attributes":{
          "address":"$ADDRESS","name":"Bonk","symbol":"Bonk","coingecko_coin_id":"bonk",
          "holders":{"count":900000,"distribution_percentage":{"top_10":"24.5","11_20":"5","21_40":"6","rest":"64.5"}},
          "mint_authority":"no","freeze_authority":"no","is_honeypot":"unknown",
          "developer_address":"9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM","developer_holding_percentage":"0.0"}}}
    """.trimIndent()

    /** The first pool is in the holder list, as CoinGecko shows it, labelled "LP". */
    val HOLDERS = """{"data":{"attributes":{"holders":[""" +
        (listOf("""{"rank":1,"address":"$POOL_1","label":"LP","percentage":"6.5"}""") +
            (2..10).map { """{"rank":$it,"address":"Wallet${it}1111111111111111111111111111111111","label":null,"percentage":"2.0"}""" })
            .joinToString(",") + "]}}}"

    val POOL_PAGE = """
        {"data":{"id":"solana_$POOL_1","type":"pool","attributes":{
          "address":"$POOL_1","name":"Bonk / SOL","reserve_in_usd":"3000000.5","locked_liquidity_percentage":"99.5"}}}
    """.trimIndent()

    val POOL_PAGE_LOCK_UNKNOWN = """
        {"data":{"id":"solana_$POOL_1","type":"pool","attributes":{"address":"$POOL_1","locked_liquidity_percentage":null}}}
    """.trimIndent()

    val INFO_UNLISTED_BONK = """
        {"data":{"type":"token","attributes":{"address":"$ADDRESS","name":"Bonk Inu","symbol":"BONK","coingecko_coin_id":null}}}
    """.trimIndent()

    val INFO = """
        {"data":{"id":"solana_$ADDRESS","type":"token","attributes":{
          "address":"$ADDRESS","name":"Bonk","symbol":"Bonk","image_url":"https://example.com/bonk.png",
          "coingecko_coin_id":"bonk","websites":["https://example.com"],"description":"A dog coin."}}}
    """.trimIndent()

    val INFO_UNLISTED = """
        {"data":{"type":"token","attributes":{"address":"$ADDRESS","name":"Moon Pup","symbol":"MPUP","coingecko_coin_id":null}}}
    """.trimIndent()

    val TOKEN = """
        {"data":{"id":"solana_$ADDRESS","type":"token","attributes":{
          "address":"$ADDRESS","name":"Bonk","symbol":"Bonk","decimals":5,
          "coingecko_coin_id":"bonk","price_usd":"0.0000123",
          "fdv_usd":"1100000000","total_reserve_in_usd":"4200000.55","volume_usd":{"h24":"8900000.1"},
          "market_cap_usd":null}}}
    """.trimIndent()

    val POOLS = """
        {"data":[
          {"id":"solana_pool1","type":"pool","attributes":{
            "address":"$POOL_1","name":"Bonk / SOL","pool_created_at":"2023-01-05T10:00:00Z","reserve_in_usd":"3000000.5",
            "volume_usd":{"h24":"5000000"},"price_change_percentage":{"h24":"-3.2"}},
            "relationships":{"base_token":{"data":{"id":"solana_$ADDRESS","type":"token"}}}},
          {"id":"solana_pool2","type":"pool","attributes":{
            "address":"$POOL_2","name":"Bonk / USDC","pool_created_at":"2022-12-25T08:30:00Z","reserve_in_usd":"1200000",
            "volume_usd":{"h24":"3900000.1"},"price_change_percentage":{"h24":"-2.9"}},
            "relationships":{"base_token":{"data":{"id":"solana_$ADDRESS","type":"token"}}}}
        ]}
    """.trimIndent()

    const val POOLS_EMPTY = """{"data":[]}"""
}
