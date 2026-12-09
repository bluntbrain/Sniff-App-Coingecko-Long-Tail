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

## Things still set to template defaults

- The wallet identity in `app/src/main/java/app/sniff/seeker/MainViewModel.kt` still points at `https://yourdapp.com` with `favicon.ico`. Replace it with Sniff's real site and icon before any public build.
- The launcher icon is the puppy on Biscuit cream, as an adaptive icon. There is no monochrome (themed) layer yet.
- There is no release signing config. Debug builds are signed with the default debug key.

## Build status

Verified. `./gradlew assembleDebug` builds cleanly from a fresh clone, and the unit tests pass (`./gradlew testDebugUnitTest`).

| | |
| --- | --- |
| Output | `app/build/outputs/apk/debug/app-debug.apk` (about 12 MB, not committed) |
| Application id | `app.sniff.seeker` |
| App name and icon | Sniff, with the puppy launcher icon |
| Built with | JDK 21, Gradle 9.7.1, Android Gradle Plugin 9.3.2, SDK Platform 37, Build-Tools 36.0.0 |

The build was run on Linux with the Android command-line tools. It has not been installed on a device or an emulator yet, so the wallet connect flow is untested. That first run on a Seeker or an emulator is still to do.

The first build needs internet access to `dl.google.com`, `services.gradle.org` and Maven Central.
