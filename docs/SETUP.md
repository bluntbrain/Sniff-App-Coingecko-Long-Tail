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

Nothing in the app needs a key today.

When the CoinGecko calls are added, the app will need a CoinGecko API key. Keep it out of git:

- Put it in `local.properties` at the repository root, for example `COINGECKO_API_KEY=your-key`, or set it as an environment variable with the same name.
- `local.properties`, `.env` files, keystores and signing keys are all listed in `.gitignore`. Please keep them there.

## Wallet connect and sign in

The first screen is the Sniff connect screen, in the Biscuit design, light or dark to match the phone.

- **Identity.** Wallets see the app as "Sniff", `https://sniff.bluntbrain.com`, icon `images/app-icon.png`. It is set in `app/src/main/java/app/sniff/seeker/wallet/SniffIdentity.kt`.
- **Connect.** Opens the wallet with Mobile Wallet Adapter (through Seeker Connect) and shows the short address.
- **Sign in.** Asks the wallet to sign a short text message with a random nonce and the time. It holds no secrets and moves no funds. The signature is only shown on screen for now. Nothing checks it on a server yet.
- **Relaunch.** The wallet's auth token is saved in app-private storage, so the connection comes back when the app reopens.
- **Disconnect.** Clears the saved token.
- **Problems.** No wallet app, a declined request and a failed connection each get a plain message on screen.

The chain is set to `solana:devnet`. Connecting and signing a message do not depend on it. Switch it to mainnet when Buy via wallet is added.

## Things still to do

- There is no Digital Asset Links file on sniff.bluntbrain.com, so wallets show the identity as unverified.
- The launcher icon has no monochrome (themed) layer yet.
- There is no release signing config. Debug builds are signed with the default debug key.

## Build status

`./gradlew assembleDebug` builds cleanly and the 19 unit tests pass (`./gradlew testDebugUnitTest`).

| | |
| --- | --- |
| Output | `app/build/outputs/apk/debug/app-debug.apk` (about 12.6 MB, not committed) |
| Application id | `app.sniff.seeker` |
| App name and icon | Sniff, with the puppy launcher icon |
| Built with | JDK 21, Gradle 9.7.1, Android Gradle Plugin 9.3.2, SDK Platform 37, Build-Tools 36.0.0 |

What the tests cover: the sign-in message text, the friendly error messages, and the connect, sign in, decline, no wallet, disconnect and relaunch flow, run against a fake wallet.

What is not verified: the app has not been installed on a device or an emulator. Nobody has seen the connect screen drawn on a phone, and connect and sign in have not been tried with a real wallet app. That first run on a Seeker or an emulator is still to do.

The first build needs internet access to `dl.google.com`, `services.gradle.org` and Maven Central.
