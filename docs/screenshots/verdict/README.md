# cirBTC result screen, before and after the verdict rebuild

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
