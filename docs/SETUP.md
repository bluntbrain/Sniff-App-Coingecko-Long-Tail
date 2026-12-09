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

The template's starter screen, renamed to Sniff: a Seeker Connect button. Connect a wallet, and you can sign a test message or disconnect. None of the Sniff screens in `design/` are built yet.

## Keys and secrets

The app holds no key and needs none to build or run.

Token data comes from the Sniff proxy at `https://sniff-api.netlify.app` (code in `proxy/`). The CoinGecko key lives only in the proxy's environment variables on Netlify. Never put it in the app, in `local.properties` that gets committed, or anywhere in git.

`local.properties`, `.env` files, keystores and signing keys are all listed in `.gitignore`. Please keep them there.

## Checking a token

- **Home.** Paste a Solana token address and tap Check.
- **Data.** The app makes three calls to the proxy for that address: token info, token totals and its pools. It never calls CoinGecko directly.
- **Verdict.** `app/src/main/java/app/sniff/seeker/check/VerdictRules.kt` turns the numbers into Looks normal, Careful or Looks dangerous with two to four reasons. The thresholds are constants at the top of that file.
- **Missing data.** A missing number becomes a "Not enough data" reason, never a pass.
- **Errors.** A bad address, an unknown token, no internet and rate limits each get a plain message on the home screen.

## Wallet connect and sign in

The wallet screen opens from the button at the top right of the home screen. It is optional: checking tokens does not need a wallet.

- **Identity.** Wallets see the app as "Sniff", `https://sniff.bluntbrain.com`, icon `images/app-icon.png`. It is set in `app/src/main/java/app/sniff/seeker/wallet/SniffIdentity.kt`.
- **Connect.** Opens the wallet with Mobile Wallet Adapter (through Seeker Connect) and shows the short address.
- **Sign in.** Asks the wallet to sign a short text message with a random nonce and the time. It holds no secrets and moves no funds. The signature is only shown on screen for now. Nothing checks it on a server yet.
- **Relaunch.** The wallet's auth token is saved in app-private storage, so the connection comes back when the app reopens.
- **Disconnect.** Clears the saved token.
- **Problems.** No wallet app, a declined request and a failed connection each get a plain message on screen.

The wallet chain is Solana mainnet (mainnet-beta, `solana:mainnet`). The app uses the wallet only to connect and to sign a text message. It never builds, requests or sends a transaction, and never moves funds. A unit test fails if a transaction call is added.

## Things still to do

- There is no Digital Asset Links file on sniff.bluntbrain.com, so wallets show the identity as unverified.
- The launcher icon has no monochrome (themed) layer yet.
- There is no release signing config. Debug builds are signed with the default debug key.

## Build status

`./gradlew assembleDebug` builds cleanly and the 65 unit tests pass (`./gradlew testDebugUnitTest`).

| | |
| --- | --- |
| Output | `app/build/outputs/apk/debug/app-debug.apk` (about 12.7 MB, not committed) |
| Application id | `app.sniff.seeker` |
| App name and icon | Sniff, with the puppy launcher icon |
| Built with | JDK 21, Gradle 9.7.1, Android Gradle Plugin 9.3.2, SDK Platform 37, Build-Tools 36.0.0 |

What the tests cover: the verdict rules, the JSON parsing, the real HTTP client and checker against a fake proxy on localhost (bad address, not found, rate limit, server error, offline), the sign-in message, and the wallet flow against a fake wallet.

What is not verified: the app has not been installed on a device or an emulator. The parser is tested against the shape of real responses fetched by hand from the live proxy, but the app itself has not called the live proxy yet. Connect and sign in have not been tried with a real wallet app. The screens were rendered to images on a computer and checked, but not seen on a phone.

The first build needs internet access to `dl.google.com`, `services.gradle.org` and Maven Central.
