# The delisted, supply growth and trading venue rows

Four pictures of the real result screen, drawn by the app's own code in the screenshot test
(Robolectric and Roborazzi, 360 dp wide, cropped under the "The numbers" card). They are not
from an emulator or a phone.

They use whole answers saved from the live proxy on 11 December 2026 at about 01:44 to 01:49 UTC,
in `app/src/test/resources/live/checks/`. Nothing in those files was edited.

| File | Token | What it shows |
| --- | --- | --- |
| `checks-usdc-solana-light.png`, `checks-usdc-solana-dark.png` | USDC on Solana | Caution. "3 cautions and no red flags in 12 of 15 checks", up from 9 of 12. The trading venue row is a caution: the ticker CoinGecko reports the most volume for is a DEX pool it marks stale and anomalous. Delisted and supply growth are clear. Community reports reads "Not run: no source" and is not in the count. |
| `checks-claudia-light.png`, `checks-claudia-dark.png` | Claudia on Solana | Pass. "No red flags in 15 of 16 checks" (it has a launchpad row too). All three new rows are clear. |

There is no picture of the delisted red flag or of supply growing over 10%: none of the saved
tokens has either, and a made-up answer would not be a real render. Those branches are covered by
`ListedCoinChecksTest`.

To draw them again:

    ./gradlew testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest.checks*'

They are written to `app/build/screenshots/`.
