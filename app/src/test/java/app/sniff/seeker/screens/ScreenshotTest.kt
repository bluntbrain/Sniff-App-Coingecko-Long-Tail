package app.sniff.seeker.screens

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import app.sniff.seeker.CheckUiState
import app.sniff.seeker.ExploreUiState
import app.sniff.seeker.check.CheckOutcome
import app.sniff.seeker.check.Explore
import app.sniff.seeker.check.Networks
import app.sniff.seeker.check.ProxyClient
import app.sniff.seeker.check.ProxyResponse
import app.sniff.seeker.check.TokenChecker
import app.sniff.seeker.ui.ExploreScreen
import app.sniff.seeker.ui.HomeScreen
import app.sniff.seeker.ui.OnboardingScreen
import app.sniff.seeker.ui.ResultScreen
import app.sniff.seeker.ui.theme.SniffTheme
import coil3.asImage
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws the app's real screens to PNG files on a computer, with Robolectric and Roborazzi.
 * No phone or emulator is involved, so this shows layout, colours and words, not behaviour.
 *
 * It only runs when asked:  ./gradlew testDebugUnitTest -Pscreenshots
 * The files land in app/build/screenshots/.
 *
 * Limits: the mascot is drawn as its still poster, because a video cannot play here. Data
 * on the Explore and result screens comes from the real answers saved in src/test/resources/live.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class ScreenshotTest {
    @Before
    fun setUp() {
        assumeTrue("Run with -Pscreenshots to draw screenshots", System.getProperty("sniff.screenshots") == "true")
        // No animations: every screen is drawn in its settled state, and the mascot as its poster.
        Settings.Global.putFloat(
            ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")).bufferedReader().use { it.readText() }

    private fun shot(name: String, dark: Boolean, content: @Composable () -> Unit) =
        captureRoboImage("build/screenshots/$name.png") { SniffTheme(darkTheme = dark) { content() } }

    @Composable
    private fun Home() = HomeScreen(
        state = CheckUiState(),
        walletAddress = null,
        onInputChange = {},
        onPaste = {},
        onScan = {},
        onExplore = {},
        onTryExample = {},
        onPickNetwork = {},
        onCheck = {},
        onOpenWallet = {},
        onOpenAttribution = {},
    )

    @Test
    fun homeLight() = shot("1-home-light", dark = false) { Home() }

    @Test
    fun homeDark() = shot("2-home-dark", dark = true) { Home() }

    @Test
    @Config(sdk = [35], qualifiers = SMALL)
    fun homeSmallLight() = shot("home-360x640-light", dark = false) { Home() }

    @Test
    @Config(sdk = [35], qualifiers = SMALL)
    fun homeSmallDark() = shot("home-360x640-dark", dark = true) { Home() }

    /** The smallest case: a 360x640 phone with its status and navigation bars taken off. */
    @Test
    @Config(sdk = [35], qualifiers = SMALLEST)
    fun homeSmallestLight() = shot("home-360x568-light", dark = false) { Home() }

    @Test
    @Config(sdk = [35], qualifiers = SMALLEST)
    fun homeSmallestDark() = shot("home-360x568-dark", dark = true) { Home() }

    @Test
    @Config(sdk = [35], qualifiers = WIDE)
    fun homeWideLight() = shot("home-412x915-light", dark = false) { Home() }

    @Test
    @Config(sdk = [35], qualifiers = WIDE)
    fun homeWideDark() = shot("home-412x915-dark", dark = true) { Home() }

    @Composable
    private fun HomeWith(state: CheckUiState, keyboardUp: Boolean) =
        HomeScreen(state, null, {}, {}, {}, {}, {}, {}, {}, {}, {}, keyboardUp = keyboardUp)

    private val bitcoinState = CheckUiState(
        input = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh",
        problem = app.sniff.seeker.check.CheckMessages.bitcoinAddress(),
    )

    @Test
    fun addressBitcoinLight() = shot("address-bitcoin-light", dark = false) { HomeWith(bitcoinState, keyboardUp = false) }

    @Test
    fun addressBitcoinDark() = shot("address-bitcoin-dark", dark = true) { HomeWith(bitcoinState, keyboardUp = false) }

    /** The layout the phone uses while the keyboard is up. The keyboard itself is not drawn here: 340dp is the space it leaves. */
    @Test
    @Config(sdk = [35], qualifiers = "w360dp-h340dp-xhdpi")
    fun addressBitcoinKeyboardUp() = shot("address-bitcoin-keyboard-up", dark = false) { HomeWith(bitcoinState, keyboardUp = true) }

    private val junkState = CheckUiState(input = "hello123", problem = app.sniff.seeker.check.CheckMessages.badAddress())

    @Test
    fun addressJunkLight() = shot("address-junk-light", dark = false) { HomeWith(junkState, keyboardUp = false) }

    @Test
    fun addressJunkDark() = shot("address-junk-dark", dark = true) { HomeWith(junkState, keyboardUp = false) }

    /**
     * The result screen's token row. The real picture cannot be fetched here (CoinGecko's
     * image host is not reachable from this machine), so "with image" hands Coil a stand-in
     * picture drawn in this test for the token's real link. It shows the layout with a
     * picture loaded. It is not the token's logo. "Fallback" makes every picture fail to
     * load, which is what a phone shows when the host cannot be reached.
     */
    private fun tokenRowShot(name: String, withImage: Boolean, dark: Boolean) {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val standIn = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            canvas.drawColor(android.graphics.Color.rgb(0x2E, 0x8B, 0x8B))
            paint.color = android.graphics.Color.rgb(0xFF, 0xD1, 0x66)
            canvas.drawCircle(48f, 48f, 26f, paint)
            paint.color = android.graphics.Color.rgb(0x2E, 0x8B, 0x8B)
            canvas.drawCircle(48f, 48f, 12f, paint)
        }
        val engine = coil3.test.FakeImageLoaderEngine.Builder().apply {
            if (withImage) intercept({ it is String && it.startsWith("https://coin-images.coingecko.com/") }, standIn.asImage())
        }.build()
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(context).components { add(engine) }.coroutineContext(kotlin.coroutines.EmptyCoroutineContext).build(),
        )
        try {
            // The same full set of saved real answers as the checks renders, so the verdict is the real one.
            checksShot(name, "solana", "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM", "claudia", "claudia-2", dark)
        } finally {
            coil3.SingletonImageLoader.reset()
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = VERDICT_TOP)
    fun tokenRowWithImageLight() = tokenRowShot("token-row-image-light", withImage = true, dark = false)

    @Test
    @Config(sdk = [35], qualifiers = VERDICT_TOP)
    fun tokenRowWithImageDark() = tokenRowShot("token-row-image-dark", withImage = true, dark = true)

    @Test
    @Config(sdk = [35], qualifiers = VERDICT_TOP)
    fun tokenRowFallbackLight() = tokenRowShot("token-row-fallback-light", withImage = false, dark = false)

    @Test
    @Config(sdk = [35], qualifiers = VERDICT_TOP)
    fun tokenRowFallbackDark() = tokenRowShot("token-row-fallback-dark", withImage = false, dark = true)

    @Test
    fun onboardingLight() = shot("3-onboarding-light", dark = false) { OnboardingScreen(onDone = {}) }

    @Test
    fun onboardingDark() = shot("3-onboarding-dark", dark = true) { OnboardingScreen(onDone = {}) }

    @Composable
    private fun ExploreOn(network: String, file: String) {
        val networks = Explore.orderNetworks(Networks.learn(live("networks.json")))
        val tokens = Explore.parse(live(file), network)
        ExploreScreen(
            state = ExploreUiState(tokens = tokens, network = network, networks = networks),
            checking = false,
            checkProblem = null,
            onPick = {},
            onSelectNetwork = {},
            onRefresh = {},
            onBack = {},
            onOpenAttribution = {},
        )
    }

    // Token pictures cannot be fetched here, so these show the fallback circles with initials.
    @Test
    fun exploreWithChainFilter() = shot("4-explore-chain-filter", dark = false) { ExploreOn("eth", "eth-trending-pools.json") }

    @Test
    fun exploreDark() = shot("4-explore-chain-filter-dark", dark = true) { ExploreOn("eth", "eth-trending-pools.json") }

    /** USDT on Tron, judged by the app's own checker from the saved real answers. Tron has no holder data. */
    @Test
    @Config(sdk = [35], qualifiers = TALL)
    fun resultOnTronWithoutHolders() {
        val address = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"
        val base = "/api/onchain/networks/tron/tokens/$address"
        val files = mapOf(
            "$base/info" to live("tron-usdt-info.json"),
            base to live("tron-usdt-token.json"),
            "$base/pools" to live("tron-usdt-pools.json"),
        )
        val client = ProxyClient { path, _ -> files[path]?.let { ProxyResponse(200, it) } ?: ProxyResponse(404, "{}") }
        val outcome = runBlocking {
            TokenChecker(client, now = { Instant.parse("2026-12-10T02:00:00Z") }).checkOn("tron", address)
        }
        val report = (outcome as CheckOutcome.Found).report
        shot("5-result-tron-no-holders", dark = false) {
            ResultScreen(report = report, onBack = {}, onOpenAttribution = {})
        }
    }

    /** One of the four tokens the verdict rebuild was checked on, from the saved real answers. */
    private fun verdictShot(name: String, network: String, address: String, prefix: String, dark: Boolean = false) {
        val base = "/api/onchain/networks/$network/tokens/$address"
        val files = mapOf(
            "$base/info" to live("verdict/$prefix-info.json"),
            base to live("verdict/$prefix-token.json"),
            "$base/pools" to live("verdict/$prefix-pools.json"),
            "$base/top_holders" to live("verdict/$prefix-top_holders.json"),
        )
        val poolPage = live("verdict/$prefix-pool.json")
        val coinPage = live("verdict/$prefix-coin.json")
        val client = ProxyClient { path, _ ->
            when {
                path in files -> ProxyResponse(200, files.getValue(path))
                path.startsWith("/api/onchain/networks/$network/pools/") -> ProxyResponse(200, poolPage)
                // Only the coin page itself. These sets were saved before the tickers and chart were used.
                path.startsWith("/api/coins/") && path.count { it == '/' } == 3 && path != "/api/coins/list" -> ProxyResponse(200, coinPage)
                else -> ProxyResponse(404, "{}")
            }
        }
        val outcome = runBlocking {
            TokenChecker(client, now = { Instant.parse("2026-12-10T14:40:00Z") }).checkOn(network, address)
        }
        val report = (outcome as CheckOutcome.Found).report
        shot(name, dark) { ResultScreen(report = report, onBack = {}, onOpenAttribution = {}) }
    }

    @Test
    @Config(sdk = [35], qualifiers = VERY_TALL)
    fun resultDangerCirBtc() = verdictShot("6-result-danger-cirbtc", "arc", "0x171a4217b86a807a64eb94757db6849fb4bdbaa0", "cirbtc")

    @Test
    @Config(sdk = [35], qualifiers = VERY_TALL)
    fun resultDangerCirBtcDark() =
        verdictShot("6-result-danger-cirbtc-dark", "arc", "0x171a4217b86a807a64eb94757db6849fb4bdbaa0", "cirbtc", dark = true)

    /** The top of the same screen: the verdict card and the first reasons. Kept in docs/screenshots/verdict. */
    @Test
    @Config(sdk = [35], qualifiers = VERDICT_TOP)
    fun resultDangerCirBtcTop() = verdictShot("verdict-cirbtc-after", "arc", "0x171a4217b86a807a64eb94757db6849fb4bdbaa0", "cirbtc")

    /** The pool-to-market-cap share waived for a top 200 coin. Kept in docs/screenshots/verdict. */
    @Test
    @Config(sdk = [35], qualifiers = VERDICT_TOP)
    fun resultWaivedRatioBonk() =
        verdictShot("verdict-bonk-ratio-waived", "solana", "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263", "bonk")

    /** Mint and freeze, unlocked liquidity and the ratio waived for a top-ranked stablecoin. Kept in docs/screenshots/verdict. */
    @Test
    @Config(sdk = [35], qualifiers = VERDICT_TOP)
    fun resultWaivedStablecoinUsdcSolana() =
        verdictShot("verdict-usdc-solana-stablecoin-waived", "solana", "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", "usdc-solana")

    /**
     * The whole result screen with the delisted, supply growth and trading venue rows and the community
     * reports row, from the full sets saved on 11 December 2026. Kept in docs/screenshots/checks.
     */
    private fun checksShot(name: String, network: String, address: String, prefix: String, coinId: String, dark: Boolean) {
        val base = "/api/onchain/networks/$network/tokens/$address"
        val coin = "/api/coins/$coinId"
        val files = mapOf(
            "$base/info" to "info", base to "token", "$base/pools" to "pools", "$base/top_holders" to "top_holders",
            coin to "coin", "$coin/tickers" to "tickers", "$coin/market_chart" to "chart",
        ).mapValues { live("checks/$prefix-${it.value}.json") }
        val poolPage = live("checks/$prefix-pool.json")
        val client = ProxyClient { path, query ->
            when {
                path in files -> ProxyResponse(200, files.getValue(path))
                path.startsWith("/api/onchain/networks/$network/pools/") -> ProxyResponse(200, poolPage)
                path == "/api/coins/list" -> ProxyResponse(200, live("checks/inactive-coins.json"))
                path == "/api/exchanges" && query["page"] in setOf("1", "2", "3", "4") -> ProxyResponse(200, live("checks/exchanges-${query["page"]}.json"))
                else -> ProxyResponse(404, "{}")
            }
        }
        val outcome = runBlocking {
            TokenChecker(client, now = { Instant.parse("2026-12-11T01:50:00Z") }).checkOn(network, address)
        }
        val report = (outcome as CheckOutcome.Found).report
        shot(name, dark) { ResultScreen(report = report, onBack = {}, onOpenAttribution = {}) }
    }

    private val usdc = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    private val claudia = "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM"

    @Test
    @Config(sdk = [35], qualifiers = VERY_TALL)
    fun checksUsdcSolanaLight() = checksShot("checks-usdc-solana-light", "solana", usdc, "usdc-solana", "usd-coin", dark = false)

    @Test
    @Config(sdk = [35], qualifiers = VERY_TALL)
    fun checksUsdcSolanaDark() = checksShot("checks-usdc-solana-dark", "solana", usdc, "usdc-solana", "usd-coin", dark = true)

    @Test
    @Config(sdk = [35], qualifiers = VERY_TALL)
    fun checksClaudiaLight() = checksShot("checks-claudia-light", "solana", claudia, "claudia", "claudia-2", dark = false)

    @Test
    @Config(sdk = [35], qualifiers = VERY_TALL)
    fun checksClaudiaDark() = checksShot("checks-claudia-dark", "solana", claudia, "claudia", "claudia-2", dark = true)

    @Test
    @Config(sdk = [35], qualifiers = VERY_TALL)
    fun resultPassClaudia() = verdictShot("7-result-pass-claudia", "solana", "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM", "claudia")
}

private const val PHONE = "w360dp-h800dp-xxhdpi"
private const val TALL = "w360dp-h2300dp-xxhdpi"
private const val VERDICT_TOP = "w360dp-h1500dp-xxhdpi"
private const val VERY_TALL = "w360dp-h3400dp-xxhdpi"
private const val SMALL = "w360dp-h640dp-xxhdpi"
private const val WIDE = "w412dp-h915dp-420dpi"
private const val SMALLEST = "w360dp-h568dp-xxhdpi"
