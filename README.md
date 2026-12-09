<p align="center">
  <img src="design/assets/banners/sniff-banner.jpg" alt="Sniff. Before you ape, sniff it." width="100%">
</p>

# Sniff

**Before you ape, sniff it.**

Sniff is a safety check for Solana tokens. Give it a token and it answers with a friendly verdict: **Looks normal**, **Careful** or **Looks dangerous**, with the reasons in plain words. The data comes from the CoinGecko API.

The goal is Share to Check: see a token in a post, tap Share, pick Sniff. Today you paste the token address instead.

It is being built for the CoinGecko Long Tail hackathon.

> **Status:** the app builds and can check a token from a pasted address. It has not been run on a phone yet. Most of the design below (share sheet, Dip Check, safer alternatives, watchlist) is not built. See "What works today".

## What works today

In the Android app:

- **Paste and check.** Paste a Solana token address on the home screen and tap Check.
- **A rule-based verdict.** Looks normal, Careful or Looks dangerous, with two to four reasons. Fixed rules decide it, not a model. The rules are in [`VerdictRules.kt`](app/src/main/java/app/sniff/seeker/check/VerdictRules.kt).
- **What the rules look at:** how much money is in the token's trading pools, how old the oldest pool we can see is, how much traded in the last day, a big price fall in the last day, and whether CoinGecko lists the token.
- **Right pools only.** A token's pool list also includes pools where it is just the second coin. Sniff judges from pools where the token is the main coin, and adds a note if it had to fall back.
- **Honest gaps.** If a number is missing the reason says "Not enough data", and a token with missing liquidity or age data is never marked Looks normal.
- **Friendly errors** for a bad address, a token CoinGecko doesn't know, no internet and too many requests.
- **Wallet connect (optional).** Connect a Solana wallet, sign a short sign-in message, disconnect. Checking tokens does not need it. It uses Solana mainnet-beta for wallet connect and message signing only. The app makes no transactions and never touches funds.
- **Light and dark**, following the phone.

Behind it:

- **A small proxy** in [`proxy/`](proxy/README.md) holds the CoinGecko key. The app only talks to the proxy and has no key in it.

What the rules do not check yet: who holds the token, whether the contract can mint or freeze, or anything about the team. A Looks normal verdict means the basics above look fine. It does not mean the token is safe.

### Verified, and not

| | |
| --- | --- |
| Builds | `./gradlew assembleDebug` makes a debug APK (about 12.7 MB) |
| Unit tests | 65 pass: the rules, the JSON parsing, the error paths against a fake proxy on localhost, and the wallet flow against a fake wallet |
| Screens | Rendered to images on a computer and looked at, in light and dark |
| Not done | The app has not been installed on a phone or emulator |
| Parser | Checked against the shape of real responses fetched by hand from the live proxy (token, info and pools for Wrapped SOL), kept as test fixtures |
| Not done | The app itself has not called the live proxy yet. That needs a phone or emulator |
| Not done | Wallet connect has not been tried with a real wallet app |

## The problem

You're scrolling X or Telegram. Someone posts a new token and says it's going to 100x. Today you either buy blind, or copy the address, open three websites and check by hand. Most people buy blind.

## How it will work

This is the full design. Only the verdict and reasons exist today, from a pasted address.

1. **Share.** Tap Share on a post, link or token address and pick Sniff.
2. **Loading.** Sniff finds the token, checks liquidity and holders, and compares it with tokens like it.
3. **Verdict.** One line: Looks normal, Careful or Looks dangerous.
4. **Why.** Four short reasons: how old the token is, how much liquidity is in the pool, how much the top wallets hold, and whether the price already pumped.
5. **Dip Check.** What happened to tokens that looked like this one.
6. **Next step.** Watch it (get an alert later) or Buy via wallet.

## Dip Check

Not built yet.

Dip Check answers one question: how often did similar tokens fall 70% within a week?

It compares the token with similar Solana tokens and shows the answer as ten paw prints. Eight filled paws means it happened 8 out of 10 times.

## Safer alternatives

<p align="center">
  <img src="design/assets/banners/sniff-safer-alternatives.jpg" alt="A dangerous token on the left, three safer ones on the right" width="100%">
</p>

Not built yet.

When a token comes back Careful or Looks dangerous, Sniff doesn't stop at "no". It shows two or three similar tokens, from the same category or story, that carry much less risk. Each one has its own verdict chip, age, liquidity and a one-line reason it is safer.

Tap **Check this one** to open a **Why it's safer** screen that puts the two tokens side by side.

Safer isn't the same as safe. Sniff gives a quick read on risk. It is not financial advice.

## Screens

These are the design mockups, not screenshots of the app. All nine screens, in light and dark. Every token, number and post in them is sample data.

![All screens, light mode](design/previews/all-screens-light.png)

![All screens, dark mode](design/previews/all-screens-dark.png)

A closer look:

| Share sheet | Loading | Looks dangerous | Home |
| :---: | :---: | :---: | :---: |
| <img src="design/previews/light/01-share-sheet.png" width="190" alt="Share sheet, light"> | <img src="design/previews/dark/02-loading.png" width="190" alt="Loading, dark"> | <img src="design/previews/light/05-verdict-danger.png" width="190" alt="Looks dangerous, light"> | <img src="design/previews/dark/07-home.png" width="190" alt="Home, dark"> |

| Looks normal | Careful | Safer alternative | Empty state |
| :---: | :---: | :---: | :---: |
| <img src="design/previews/dark/03-verdict-safe.png" width="190" alt="Looks normal, dark"> | <img src="design/previews/light/04-verdict-careful.png" width="190" alt="Careful, light"> | <img src="design/previews/light/06-safer-alternative.png" width="190" alt="Safer alternative, light"> | <img src="design/previews/dark/09-empty.png" width="190" alt="Empty state, dark"> |

To browse them yourself, open `design/index.html` in a browser. Add `?theme=light` or `?theme=dark` to any screen to switch mode.

## Design system: Biscuit

Warm paper, chunky sticker cards, rounded headlines and one denim-blue button colour. The colours come from the puppy's fur, so the only teal and purple on screen is the Solana pendant on his collar.

| Token | Light | Dark |
| --- | --- | --- |
| Background | `#fbf3e4` | `#1d1611` |
| Surface | `#ffffff` | `#2a2019` |
| Text | `#2b1d14` | `#f8ecdb` |
| Primary | `#2d5bd7` | `#8db0ff` |
| Safe | `#2e9e6a` | `#5fcb95` |
| Careful | `#d99512` | `#f2c04e` |
| Danger | `#d8432f` | `#f47b68` |

Headlines are set in Fredoka and body text in Nunito, both under the Open Font License. The full set of tokens, with both themes, is in [`design/tokens.css`](design/tokens.css).

## What's next

- Share to Check: an Android share target, so Sniff shows up in the share sheet of any app.
- Top holders, Dip Check and safer alternatives.
- A watchlist, and Buy via wallet with Mobile Wallet Adapter.

## Run the app

The Android project started from the Solana Mobile Kotlin template (Kotlin and Jetpack Compose).

```bash
./gradlew testDebugUnitTest
```

```bash
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk`. The app needs no key. It calls the proxy at `https://sniff-api.netlify.app`.

What to install, how to run it on a Seeker or an emulator, and where keys go: see [docs/SETUP.md](docs/SETUP.md).

## Repo layout

```
README.md
NOTICE                credits for the template and fonts
settings.gradle.kts   Android project (Gradle) at the repo root
build.gradle.kts
gradle/  gradlew
app/                  the Android app module, package app.sniff.seeker
proxy/                the Netlify proxy that holds the CoinGecko key
docs/SETUP.md         what you need to build and run
licenses/             Apache-2.0 text for the template
design/
  index.html          all nine screens side by side
  01 to 09 *.html     one file per screen, light and dark
  tokens.css          colours, type, radius and spacing for both themes
  biscuit.css         the components
  assets/mascot/      the puppy, in six poses, plus the app icon
  assets/banners/     the images used in this README
  previews/           PNG previews of every screen in both modes
  directions/         the two palette studies we chose between
  old/                the first design pass, kept for reference
```

## Credits

The Android project was started from the Solana Mobile [kotlin-compose-minimal](https://templates.solanamobile.com/templates/mobile/kotlin-compose-minimal) template, which is licensed under Apache-2.0. Details are in [NOTICE](NOTICE).

## A small promise

Sniff tells you what it sees and why. It won't tell you what to buy. 🐾
