# Setup

What you need to run the Sniff Android app on your side.

## What to install

| Thing | Version | Notes |
| --- | --- | --- |
| Android Studio | Latest stable | It needs to support Android Gradle Plugin 9.3.2, which this project uses. |
| JDK | 21 | The Gradle daemon is pinned to Java 21 in `gradle/gradle-daemon-jvm.properties`. Android Studio's bundled JDK works if it is 21; otherwise Gradle can download one for you. |
| Android SDK | Platform 37, Build-Tools 36.0.0 | `compileSdk` and `targetSdk` are 37. Android Studio and the Gradle build both install missing pieces once the licences are accepted. |
| A device | Android 8.0 or newer | A Solana Seeker, another Android phone, or an emulator. `minSdk` is 26. |
| A wallet app | Any wallet that supports Mobile Wallet Adapter | On a Seeker the built-in Seed Vault Wallet works. On another phone or an emulator, install a Mobile Wallet Adapter wallet such as Phantom or Solflare and set it up first. |

You don't need to install Gradle. The wrapper (`./gradlew`) downloads Gradle 9.7.1 on first run.

## Run it

**From Android Studio**

1. Open the repository root (the folder with `settings.gradle.kts`).
2. Let Gradle sync finish.
3. Pick your device and press Run.

**From a terminal**

```bash
./gradlew assembleDebug
```

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The first build downloads Gradle, the Android Gradle Plugin and the libraries, so it needs internet access and takes a few minutes.

## What you should see

The Sniff home screen: a box for a token address with Check, Paste and Scan QR code buttons, and a wallet button at the top right.

## Keys and secrets

The app holds no key and needs none to build or run.

Token data comes from the Sniff proxy at `https://sniff-api.netlify.app` (code in `proxy/`). The CoinGecko and OpenRouter keys live only in the proxy's environment variables on Netlify. Never put it in the app, in `local.properties` that gets committed, or anywhere in git.

`local.properties`, `.env` files, keystores and signing keys are all listed in `.gitignore`. Please keep them there.

## Checking a token

- **Home.** Paste a token address from any chain CoinGecko covers and tap Check. `Chain.kt` works out the chain. Pasting a link keeps only the address inside it.
- **Share.** From another app, share text or a link and pick Sniff ("Sniff this token"). `AddressFinder.kt` finds the first 32-byte Solana address or 0x address in the text.
- **Scan.** Scan QR code opens the back camera. Frames are decoded on the phone with ZXing. The camera permission is asked for on that screen only.
- **Data.** The app makes four calls to the proxy for the address: token info, token totals, its pools and its top holders. Then it asks for the main pool's own page (locked liquidity) and, for a token CoinGecko does not list, a coin search for its ticker. It never calls CoinGecko directly.
- **Verdict.** `app/src/main/java/app/sniff/seeker/check/VerdictRules.kt` turns the numbers into Pass, Caution or Danger, with one reason per check. Any single red flag is Danger, and a check with no data is named as not run. The thresholds are constants at the top of that file.
- **Missing data.** A missing number becomes a "Not enough data" reason, never a pass.
- **Dip check.** `DipCheck.kt` describes the last hour and day of the token's biggest pool. It does not affect the verdict.
- **Alternatives.** After a Caution or Danger verdict the app asks the proxy's megafilter route for Solana pools that meet a set of pool minimums, falls back to trending pools if that fails, and shows up to three whose pool passes the rules (`Alternatives.kt`).
- **Sentence.** After the verdict, the app posts the verdict word and the reason texts to `/api/explain` and shows the sentence that comes back, labelled as AI-written. `Explainer.kt` drops it if the call fails or the sentence argues with the verdict.
- **Errors.** A bad address, an unknown token, shared text with no address, no internet and rate limits each get a plain message on the home screen.

## End-to-end run on an emulator

`.github/workflows/e2e-emulator.yml` runs only when someone presses Run workflow. It builds the app and Solana Mobile's mock wallet, starts an emulator, and `e2e/drive.py` taps through connect, sign in and two token checks against the live proxy, saving screenshots, a screen recording and the log as the `sniff-e2e` artifact.

Run 4 passed every step (9 December 2026, commit 6447586, API 34 emulator, [run 48387721092](https://github.com/bluntbrain/Sniff-App-Coingecko-Long-Tail/actions/runs/48387721092)). The driver's log shows:

- **Wallet.** The app opened, connected to the mock wallet (the wallet showed the Sniff identity), signed the sign-in message, and showed "Wallet connected" and "You're signed in".
- **Token checks through the live proxy.** Wrapped SOL and Bonk each gave a verdict screen (both Looks normal, under the rules of that time) with the CoinGecko attribution.
- **Share to check.** Text with a link holding Bonk's address, sent to the app as a share, opened a verdict screen.

The run saved 17 screenshots, a screen recording and the device log in the `sniff-e2e` artifact. The claims above come from what the driver read on screen. Look at the screenshots before relying on how anything looks.

Earlier runs failed for test-machine reasons (emulator disk space, typing too fast, a "System UI isn't responding" dialog), each fixed in the workflow or driver.

- **Not shown by any run:** the camera scan, alternatives, the explanation sentence, a real wallet app, a real phone, or anything on mainnet beyond signing a message with a throwaway key.

## Wallet connect and sign in

The wallet screen opens from the button at the top right of the home screen. It is optional: checking tokens does not need a wallet.

- **Identity.** Wallets see the app as "Sniff", `https://sniff.bluntbrain.com`, icon `images/app-icon.png`. It is set in `app/src/main/java/app/sniff/seeker/wallet/SniffIdentity.kt`.
- **Connect.** Opens the wallet with Mobile Wallet Adapter (through Seeker Connect) and shows the short address.
- **Wallet scan.** Opening the connected screen reads native SOL with `getBalance` and token accounts with `getTokenAccountsByOwner` for both the original Token Program and Token-2022. It sums positive balances by mint and shows SOL separately. Zero-decimal tokens may include collectibles. Staked positions and compressed assets are outside these queries.
- **Data flow.** Only Solana RPC receives the wallet address. The existing token checker requests market data by mint. Reports stay in memory while this screen is open. Back from a report preserves the list. Leaving the wallet clears the scan. Refresh reads current balances and runs a new scan.
- **Limits.** The public mainnet RPC is for testing. Use a dedicated RPC service at production scale and keep any credentials off the device. The proxy allows 30 requests per minute per IP. Scans run one token at a time and pause between batches. Failed requests and unknown tokens have separate states. A missing program response shows a warning even if the other program returns no holdings.
- **Sign in.** Asks the wallet to sign a short text message with a random nonce and the time. It holds no secrets and moves no funds. The signature is only shown on screen for now. Nothing checks it on a server yet.
- **Relaunch.** The wallet's auth token is saved in app-private storage, so the connection comes back when the app reopens.
- **Disconnect.** Clears the saved token.
- **Problems.** No wallet app, a declined request and a failed connection each get a plain message on screen.

The wallet chain is Solana mainnet (mainnet-beta, `solana:mainnet`). The app uses the wallet only to connect and to sign a text message. It never builds, requests or sends a transaction, and never moves funds. A unit test fails if a transaction call is added.

The [Android association file](https://sniff.bluntbrain.com/.well-known/assetlinks.json) is hosted on the identity site separately from the API. Preserve both the production package and the separately signed QA package (`app.sniff.seeker.preview`) when deploying the site. The debug certificate is outside that association. To check a build, compare the package from `aapt2 dump badging` and the SHA-256 fingerprint from `apksigner verify --print-certs` to the same statement on the live site.

## Things still to do

- The launcher icon has no monochrome (themed) layer yet.

## How to record the demo video

The demo video is recorded by the same emulator workflow, so it can be made again at any time.

1. On GitHub, open Actions, pick "E2E emulator", press Run workflow, and set mode to `demo`.
2. When the run finishes green, the video is live at `https://sniff-api.netlify.app/sniff-demo.mp4` a minute or so later. It is also in the `sniff-e2e` artifact as `sniff-demo.mp4`.
3. `video-report.txt` in the same artifact, and the run's summary page, give the video's length, size and a check that it is not black.

What it records, in order: Sniff opening on the entry screen, one tap on "Try an example" and the real verdict (the example token is now CLAUDIA; the video recorded before that change shows BONK) with its reasons, a scroll to "Data by CoinGecko API", Explore with the chain filter switched to Ethereum, then connect and sign in with Solana Mobile's mock wallet. Token checks go through the live proxy. The script is [`e2e/demo.py`](../e2e/demo.py), with a pause on each screen; change the `pause(...)` numbers to slow it down or speed it up. The recording stops by itself at 175 seconds.

Setup that is not worth watching (setting a screen lock, unlocking the mock wallet, dismissing the first-run slides) happens before the recording starts.

Animations are off by default, so the mascot is a still picture in the video. Tick "animations" when starting the run to leave them on and show the looping mascot videos; taps are less predictable that way and the run may need a retry.

A demo run that passes every step publishes its own video: it commits `proxy/public/sniff-demo.mp4` and `proxy/public/sniff-demo-report.txt` to master, and the site then serves it at `https://sniff-api.netlify.app/sniff-demo.mp4`. A video over 20 MB is re-encoded smaller first, at the same length. A failed run publishes nothing; its recording is still in the artifact.

## Signed release build

The release build is shrunk and must be signed with the release key. The key and its password are never in the repo. Tell Gradle where they are in `local.properties` (gitignored):

```
sniff.release.storeFile=/path/to/sniff-release.jks
sniff.release.keyAlias=sniff
sniff.release.storePasswordFile=/path/to/password.txt
```

or with the environment variables `SNIFF_RELEASE_STORE_FILE`, `SNIFF_RELEASE_KEY_ALIAS` and `SNIFF_RELEASE_STORE_PASSWORD` (or `SNIFF_RELEASE_STORE_PASSWORD_FILE`).

```bash
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/app-release.apk`. Without the keystore the build stops with a message; it never makes an unsigned APK. Check the signature with `apksigner verify --print-certs`.

The [public build 9 APK](https://sniff-api.netlify.app/sniff.apk) uses the release variant with application ID `app.sniff.seeker.preview` and the separate preview signing key. It matches the app code at `ffdf526` with only the application ID changed in the build configuration. To reproduce that variant, use a local copy with the preview application ID in `app/build.gradle.kts` and supply the preview keystore through the signing settings above. Keep the namespace `app.sniff.seeker`. The original `app.sniff.seeker` package requires the original signing key for in-place updates.

The two builds installed side by side on an Android 16 emulator. Build 9 returned a verdict for a shared token and signed in using Solana Mobile Fake Wallet. Debug builds use the default debug key.

## Build status

`./gradlew assembleDebug` builds cleanly and the 243 unit tests pass (`./gradlew testDebugUnitTest`).

| | |
| --- | --- |
| Output | `app/build/outputs/apk/debug/app-debug.apk` (about 20.6 MB, not committed) |
| Application id | `app.sniff.seeker` |
| App name and icon | Sniff, with the puppy launcher icon |
| Built with | JDK 21, Gradle 9.7.1, Android Gradle Plugin 9.3.2, SDK Platform 37, Build-Tools 36.0.0 |

What the tests cover: the verdict rules, the JSON parsing (including real responses saved from the live proxy), holders, the dip check, alternatives, finding an address in shared text, decoding a drawn QR code, the explanation sentence, the real HTTP client and checker against a fake proxy on localhost (bad address, not found, rate limit, server error, offline), the sign-in message, and the wallet flow against a fake wallet.

What is not verified: nothing has run on a real phone. The share sheet, the camera scan and its permission screens, and connect and sign in with a real wallet app are untested on a device. The app's check code was run on a computer against the live proxy, not from a phone. The newer cards and the scan screen have not been looked at as rendered screens.

The first build needs internet access to `dl.google.com`, `services.gradle.org` and Maven Central.
