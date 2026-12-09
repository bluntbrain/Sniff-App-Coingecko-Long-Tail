package app.sniff.seeker.check

/** Small samples in the shape of CoinGecko's onchain API, as passed through by the proxy. */
object Fixtures {
    const val ADDRESS = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"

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
            "name":"Bonk / SOL","pool_created_at":"2023-01-05T10:00:00Z","reserve_in_usd":"3000000.5",
            "volume_usd":{"h24":"5000000"},"price_change_percentage":{"h24":"-3.2"}},
            "relationships":{"base_token":{"data":{"id":"solana_$ADDRESS","type":"token"}}}},
          {"id":"solana_pool2","type":"pool","attributes":{
            "name":"Bonk / USDC","pool_created_at":"2022-12-25T08:30:00Z","reserve_in_usd":"1200000",
            "volume_usd":{"h24":"3900000.1"},"price_change_percentage":{"h24":"-2.9"}},
            "relationships":{"base_token":{"data":{"id":"solana_$ADDRESS","type":"token"}}}}
        ]}
    """.trimIndent()

    const val POOLS_EMPTY = """{"data":[]}"""
}
