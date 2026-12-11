# Result screen renders

These pictures were drawn before the delisted, supply growth and trading venue checks existed, so they
show 12 or 13 checks. The current rows are in [`../checks/`](../checks/README.md).

## cirBTC, before and after the verdict rebuild

Both pictures are the real result screen drawn by the app's own code in the screenshot
test (Robolectric and Roborazzi, 360 x 1500 dp). They are not from an emulator or a phone.
Both use the same saved answers from the live proxy for cirBTC on Arc
(`0x171a4217b86a807a64eb94757db6849fb4bdbaa0`), captured on 10 December 2026 at about
14:40 UTC, in `app/src/test/resources/live/verdict/`.

| File | Code it was drawn by | What it says |
| --- | --- | --- |
| `verdict-cirbtc-before.png` | commit `f1d6c72`, the last one before the rebuild | Looks normal |
| `verdict-cirbtc-after.png` | master, test `resultDangerCirBtcTop` in `ScreenshotTest.kt` | Danger |

The "before" picture was made by checking out `f1d6c72` and adding one test there that
feeds the same saved answers to that commit's checker and result screen. That test is not
in the repo, because the old code is gone from master.

To draw the "after" picture again:

    ./gradlew testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest.resultDangerCirBtcTop'

It is written to `app/build/screenshots/verdict-cirbtc-after.png`.

## The waived state

Drawn the same way, by master, from answers saved from the live proxy on 10 December 2026
(the coin pages and all of Bonk at about 15:15 UTC, USDC on Solana at about 15:03 UTC).

| File | Test in `ScreenshotTest.kt` | What it says |
| --- | --- | --- |
| `verdict-bonk-ratio-waived.png` | `resultWaivedRatioBonk` | Caution. One boxed row: "Waived: pool money against market cap, not counted". Pools $1.3M, 0.8% of a $165.6M market cap, CoinGecko rank #161 |
| `verdict-usdc-solana-stablecoin-waived.png` | `resultWaivedStablecoinUsdcSolana` | Caution, two cautions and no red flags. Three boxed rows: mint and freeze control waived as a stablecoin, the market cap ratio waived at rank #4, and unlocked liquidity waived as a top 200 stablecoin. The picture ends partway through the third box |

A waived row is a hollow ring in a boxed row. A check that did not run is a grey dot. Only a
check that came back clear is green.
