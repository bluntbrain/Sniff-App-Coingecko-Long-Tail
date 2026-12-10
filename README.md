<p align="center">
  <img src="design/assets/banners/sniff-banner.jpg" alt="Sniff. Before you ape, sniff it." width="100%">
</p>

# Sniff

**Before you ape, sniff it.**

Sniff is a safety check for crypto tokens on Solana, Ethereum and the other chains CoinGecko's on-chain data covers. Give it a token and it answers with a friendly verdict: **Looks normal**, **Careful** or **Looks dangerous**, with the reasons in plain words. The data comes from the CoinGecko API.

Share a post or link with a token address to Sniff, scan a QR code, or paste the address.

It is being built for the CoinGecko Long Tail hackathon.

> **Status:** the app builds and every feature under "What works today" is in the code with unit tests. It has passed one automated run on an emulator, and has not been run on a real phone yet. See "Verified, and not" for exactly what has been checked.

## Install

**Download the release APK:** [sniff-release-1.0.apk](https://github.com/bluntbrain/Sniff-App-Coingecko-Long-Tail/releases/download/v1.0.0/sniff-release-1.0.apk) from the [Sniff 1.0 release](https://github.com/bluntbrain/Sniff-App-Coingecko-Long-Tail/releases/tag/v1.0.0).

**Mirror:** [sniff-api.netlify.app/sniff-release-1.0.apk](https://sniff-api.netlify.app/sniff-release-1.0.apk), the same file.

| | |
| --- | --- |
| App | `app.sniff.seeker`, version 1.0 (versionCode 1) |
| Size | 4,656,630 bytes |
| APK SHA-256 | `a5171910465234fd8c587fd0eeaca125b300cb90164d2ff3269da73350bb635b` |
| Signing certificate SHA-256 | `60ebfb9a9ba6f710a042dec597c0ac6b4bb910f5107c31d3c3c5e2b46724bb54` |

To check the file you downloaded:

```bash
sha256sum sniff-release-1.0.apk
```

If you have a debug build of Sniff installed, uninstall it first. The release is signed with a new key, so Android will not install it over a debug build.

This is the shrunk release build. Its signature verifies, but it has not yet been installed and run on a device; the emulator run tests the debug build.

## Demo video

**Watch the demo:** [sniff-api.netlify.app/sniff-demo.mp4](https://sniff-api.netlify.app/sniff-demo.mp4) (2 minutes 36 seconds, no sound).

It is a screen recording of the real app on an Android emulator with Solana Mobile's mock wallet: the entry screen, a token check with its verdict and reasons, Explore with the chain filter, then wallet connect and the sign-in approval, ending on "You're signed in". Token checks go through the live proxy. Nothing is staged.

| | |
| --- | --- |
| Length | 155.7 seconds, 1080x2400, 30 frames a second |
| Size | 9,986,590 bytes |
| SHA-256 | `d2f7798560cdf328707f97243f5a1770812ead8c2cb9c83010703723f065f419` |

How it was recorded, and how to record it again: [docs/SETUP.md](docs/SETUP.md), "How to record the demo video".

## Screenshots

These are the app's own screens, drawn on a computer by the screenshot test (`./gradlew testDebugUnitTest -Pscreenshots`), not photos of a phone and not mockups. The mascot is a still here; on a phone it is a looping video. The result and Explore screens use real answers saved from the live proxy. Token pictures show as initials because the machine that drew them could not reach CoinGecko's image hosts.

| Home | A result (USDT on Tron) | Explore | Onboarding |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home-light.png" width="190" alt="Home screen, light"> | <img src="docs/screenshots/result-usdt-tron.png" width="190" alt="Result card for USDT on Tron"> | <img src="docs/screenshots/explore-dark.png" width="190" alt="Explore, dark, with the chain filter"> | <img src="docs/screenshots/onboarding-light.png" width="190" alt="Onboarding slide, light"> |

## How the CoinGecko API is used

All token data in Sniff comes from the CoinGecko API's on-chain (GeckoTerminal) endpoints. The app never calls CoinGecko directly and holds no key: it calls a small proxy ([`proxy/`](proxy/README.md)) that adds the key, allows only these routes, caches answers and rate-limits callers. Every screen that shows this data carries "Data by CoinGecko API".

| CoinGecko endpoint | What Sniff does with it |
| --- | --- |
| `/onchain/networks/{network}/tokens/{address}` | Price, 24h volume and the token's own numbers for the verdict |
| `/onchain/networks/{network}/tokens/{address}/info` | Name, symbol, holder count and whether CoinGecko lists the token |
| `/onchain/networks/{network}/tokens/{address}/pools` | Pool money, the oldest pool's age, 1h and 24h price moves: the verdict's main inputs and the dip check |
| `/onchain/networks/{network}/tokens/{address}/top_holders` | Share held by the 10 biggest wallets, on the chains CoinGecko has holder data for |
| `/onchain/search/pools` | Finds which chain a pasted address is a token on, across every network in one call |
| `/onchain/networks/{network}/trending_pools` | The Explore list, with token names and pictures through `include=base_token` |
| `/onchain/pools/megafilter` | "Tokens with stronger basics": pools that already meet the rules' minimums |
| `/onchain/networks` | The list of chains Sniff accepts and offers in the Explore filter |

Fixed rules in [`VerdictRules.kt`](app/src/main/java/app/sniff/seeker/check/VerdictRules.kt) turn those numbers into the verdict. No model decides it.

## How Solana Mobile is used

- The Android project started from Solana Mobile's [kotlin-compose-minimal](https://templates.solanamobile.com/templates/mobile/kotlin-compose-minimal) template.
- Wallet connect uses Solana Mobile's `seeker-connect` library (Mobile Wallet Adapter underneath): connect a wallet, sign a short sign-in message, disconnect. The code is in [`wallet/`](app/src/main/java/app/sniff/seeker/wallet).
- The app identifies itself to wallets as "Sniff" at `https://sniff.bluntbrain.com`, on Solana mainnet-beta.
- It is sign-only. Sniff never builds, requests or sends a transaction and never touches funds. Checking tokens works without a wallet.
- It is built for the Seeker: share a post to Sniff from any app, scan a QR code, haptics on every result.
- What has been checked: connect and sign in passed on an Android emulator with Solana Mobile's mock wallet ([`e2e-emulator.yml`](.github/workflows/e2e-emulator.yml)). It has not been run on a real Seeker or with a real wallet app.

## Built for this hackathon

Sniff is a new project, not an existing one. The first commit is from 9 December 2026 and everything in this repo was built after 1 December: the app, the rules, the proxy, the design system and the tests. The only thing it started from is the Solana Mobile template named above.

## What works today

In the Android app:

- **Paste and check.** Paste a token address on the home screen and tap Check. Sniff works out the chain from the address (see "Which chains work").
- **A rule-based verdict.** Looks normal, Careful or Looks dangerous, with two to four reasons. Fixed rules decide it, not a model. The rules are in [`VerdictRules.kt`](app/src/main/java/app/sniff/seeker/check/VerdictRules.kt).
- **What the rules look at:** how much money is in the token's trading pools, how old the oldest pool we can see is, how much of the supply the 10 biggest wallets hold, how much traded in the last day, a big price fall in the last day, and whether CoinGecko lists the token.
- **Right pools only.** A token's pool list also includes pools where it is just the second coin. Sniff judges from pools where the token is the main coin, and adds a note if it had to fall back.
- **Honest gaps.** If a number is missing the reason says "Not enough data", and a token with missing liquidity or age data is never marked Looks normal.
- **Who holds it.** The share held by the 10 biggest wallets, the number of holders and the top three wallets. If CoinGecko has no holder data the card says so. 50% or more in the top 10 makes the verdict Careful, and 80% or more makes it Looks dangerous.
- **One exception for big listed tokens.** If CoinGecko lists the token and it has at least $250K in its pools, top-10 concentration does not lower the verdict, because the biggest wallets of such tokens are usually trading pools and exchanges. The card still shows the number, with a note saying so. Unlisted tokens and tokens under $250K get the strict rule.
- **Dip check.** Says whether the token is dipping and by how much, from the last hour and last day of its biggest pool, and whether trading is busier or quieter than usual. It describes what happened. It does not predict anything and never changes the verdict.
- **Tokens with stronger basics.** Under a Careful or Looks dangerous verdict, up to three tappable tokens. Sniff asks CoinGecko's megafilter for pools on the token's own chain that meet the rules' own minimums (at least $50K in the pool, at least 30 days old, at least $1K traded in a day, no fall of 50% or more, top 10 wallets under 50%, listed on CoinGecko, not a known honeypot), takes them in trending order, runs the pool rules on the answer itself and shows the three with the biggest pools. If that call fails or has nothing, it falls back to trending pools. They are not tokens similar to the one you checked, and the card never calls them safe. Tap one to run the full check on it.
- **Explore.** A list of tokens from CoinGecko's trending pools, with name, symbol, price, 24h change and chain, and a chain filter that opens with Solana, Ethereum, Base, BNB Chain, Polygon and Arbitrum and then lists every other chain by name. Each row shows the token's picture from CoinGecko's own image link (cached in memory and on disk by Coil), or a circle with the symbol's first letters when there is no picture or it fails to load. Eleven chains have an icon bundled in the app (Solana, Ethereum, Base, BNB Chain, Polygon, Arbitrum, Optimism, Avalanche, Tron, TON, Sui); every other chain gets a plain circle with its initials, because CoinGecko's network list has no logos. Tapping one runs the normal check. Trending is not a verdict, and the page says so. It has not been seen running on a device or emulator.
- **Share to check.** Share text or a link from another app and pick Sniff. It finds the first Solana or 0x address in the text and checks it.
- **Scan a QR code.** The camera reads a QR code on the phone (CameraX and ZXing, no picture leaves the device). Camera permission is asked for when you open the scan screen, with a way forward if you say no.
- **One plain sentence.** After the rules decide the verdict, the proxy writes one sentence about it with a language model. It is labelled as AI-written, it never changes the verdict, and the app drops it if it argues with the verdict or fails to arrive, and shows its own line instead.
- **Onboarding.** Three full-screen slides the first time the app opens, with Skip and Get started. Shown once.
- **Haptics.** A light click on taps, a double tick when a wallet connects, a sign-in works or a QR code is read, a triple buzz on errors, and a verdict buzz that gets stronger from Looks normal to Careful to Looks dangerous. Silent if touch feedback is off in the phone's settings.
- **Motion.** The mascot plays a short silent looping video for every mood: the home screen, loading, Looks normal, Careful, Looks dangerous, not enough data, wallet connected, nothing found and errors, with a still picture as the fallback. Each has a light and a dark version with the screen's background colour painted in, so the puppy sits straight on the screen with no card around it. Buttons squash when pressed, result cards slide in one after another, the verdict card washes into its colour, and Looks dangerous gives a short shake. With animations removed in the phone's settings, nothing moves and the videos are replaced by stills.
- **Friendly errors** for a bad address, a token CoinGecko doesn't know, shared text with no address, no internet and too many requests.
- **Wallet connect (optional).** Connect a Solana wallet, sign a short sign-in message, disconnect. Checking tokens does not need it. It uses Solana mainnet-beta for wallet connect and message signing only. The app makes no transactions and never touches funds.
- **Light and dark**, following the phone.

Behind it:

- **A small proxy** in [`proxy/`](proxy/README.md) holds the CoinGecko and OpenRouter keys. The app only talks to the proxy and has no key in it.

What the rules do not check yet: whether the contract can mint or freeze, or anything about the team. A Looks normal verdict means the basics above look fine. It does not mean the token is safe.

### Verified, and not

| | |
| --- | --- |
| Builds | `./gradlew assembleDebug` makes a debug APK (about 20.6 MB) |
| Unit tests | 166 pass (17 more, the screenshot renders, are skipped unless asked for): a layout test that measures the entry screen fits without scrolling, the rules, chain detection, the per-chain coverage notes, the Explore list and its chain filter, the JSON parsing, holders, dip check, alternatives, address finding, QR decoding from a drawn QR picture, the explanation sentence, the error paths against a fake proxy on localhost, and the wallet flow against a fake wallet |
| Real data | The parsers are tested against real responses saved from the live proxy (Bonk token, info, pools, top holders, and trending pools) |
| Live proxy | The app's own check code was run on a computer against the live proxy for Wrapped SOL, Bonk and USDC. `/api/explain` was called by hand and answered |
| Screens | The home, onboarding, Explore and result screens are drawn to images on a computer by a screenshot test (see "Screenshots"). The wallet and scan screens are not in it |
| Release build | A signed, shrunk release APK builds (about 4.7 MB) and its signature verifies. It has not been installed or run anywhere, so shrinking has not been proven harmless at runtime |
| Emulator | [`e2e-emulator.yml`](.github/workflows/e2e-emulator.yml) passed once on an Android emulator: connect and sign in with Solana Mobile's mock wallet, token checks for Wrapped SOL and Bonk through the live proxy, and share to check. Details and limits in [docs/SETUP.md](docs/SETUP.md) |
| Not done | Haptics, animations, the looping videos and onboarding are not tested on a real device, and have not been seen running anywhere. Only their rules are unit tested (which buzz, which picture, when to stay still) |
| Not done | Nothing has been tried on a real phone: not the app, the camera scan or a real wallet app. The camera scan has not run on the emulator either |
| Megafilter | Checked against the live proxy from a computer on 9 December 2026: the app's own finder got three tokens back. A real response is kept as a test fixture |


## Which chains work

The verdict rules are the same on every chain. What differs is how the chain is found and which data CoinGecko has.

| You paste | What happens |
| --- | --- |
| A Solana address | Checked on Solana straight away, with the same four requests as before. |
| A `0x` address (Ethereum, Base, BNB Chain, Polygon, Arbitrum and other EVM chains) | One search across every chain finds where it is a token. On one chain, it is checked there. On several, Sniff asks which one you mean and does not guess. |
| An address from another chain CoinGecko covers (Tron, TON, Sui and so on) | The same one search finds its chain. |
| A Bitcoin wallet address (`1...`, `3...`, `bc1...`) | Not checked. Sniff says it is a Bitcoin wallet address. CoinGecko's on-chain data has no Bitcoin network (it lists 222 networks and Bitcoin is not one), and Bitcoin has no token contracts or pools to read. A Bitcoin-backed token such as WBTC on Ethereum is checked like any other token. |
| An address with no pool anywhere | "Not enough data to check this", with the reason. No verdict is shown. |

What each chain gets:

| Part of the check | Where it works | Where it is missing |
| --- | --- | --- |
| Pool money, pool age, trading, 24h price fall, CoinGecko listing | Every chain | Nowhere, if the token has a pool |
| Dip check | Every chain | Only when the token has no pool, and the card says so |
| Top holders | The 21 chains CoinGecko documents for holders: Solana, Ethereum, Base, BNB Chain, Polygon, Arbitrum, Optimism, Avalanche, Stable, Robinhood, Linea, Arc, Monad, Unichain, ZkSync, World Chain, HyperEVM, TON, Sui, Ronin, Bittensor | Every other chain (Tron, for example). The card says "Top holders aren't in CoinGecko's data for this chain", the holder list is not requested, and the verdict is not marked down for it. |
| Tokens with stronger basics | Every chain, from that chain's own pools | CoinGecko's megafilter may return nothing on small chains, and then trending pools are used |

The verdict card names the chain and says which checks ran and which had no data. The wallet connect flow is still Solana only.

Checked against the live proxy from a computer on 10 Dec 2026, with the app's own check code: Bonk and Wrapped SOL (Solana), PEPE and LayerZero (Ethereum), USDT (Tron, no holder data), an address that is a token on seven chains (the app asked which), WBTC (found on two chains), and a Bitcoin address (explained, not checked). None of this has been seen running on a phone or emulator.

## The problem

You're scrolling X or Telegram. Someone posts a new token and says it's going to 100x. Today you either buy blind, or copy the address, open three websites and check by hand. Most people buy blind.

## How it will work

This is the full design. Steps 1, 3 and 4 exist today. Dip Check exists in a simpler form (see below). Watch and Buy are not built.

1. **Share.** Tap Share on a post, link or token address and pick Sniff.
2. **Loading.** Sniff finds the token, checks liquidity and holders, and compares it with tokens like it.
3. **Verdict.** One line: Looks normal, Careful or Looks dangerous.
4. **Why.** Four short reasons: how old the token is, how much liquidity is in the pool, how much the top wallets hold, and whether the price already pumped.
5. **Dip Check.** What happened to tokens that looked like this one.
6. **Next step.** Watch it (get an alert later) or Buy via wallet.

## Dip Check

Built in a simpler form: today's dip check card shows how far the token has moved in the last hour and day. The design below, comparing with similar tokens, is not built.

The designed Dip Check answers one question: how often did similar tokens fall 70% within a week?

It compares the token with similar Solana tokens and shows the answer as ten paw prints. Eight filled paws means it happened 8 out of 10 times.

## Safer alternatives

<p align="center">
  <img src="design/assets/banners/sniff-safer-alternatives.jpg" alt="A dangerous token on the left, three safer ones on the right" width="100%">
</p>

Partly built: the app shows up to three trending tokens that pass the pool rules, as tappable cards. The design below (similar tokens, a verdict chip on each, a side-by-side screen) is not built.

In the design, when a token comes back Careful or Looks dangerous, Sniff doesn't stop at "no". It shows two or three similar tokens, from the same category or story, that carry much less risk. Each one has its own verdict chip, age, liquidity and a one-line reason it is safer.

Tap **Check this one** to open a **Why it's safer** screen that puts the two tokens side by side.

Safer isn't the same as safe. Sniff gives a quick read on risk. It is not financial advice.

## Design mockups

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

- Try everything on a real Seeker: share sheet, camera scan and a real wallet.
- Alternatives that are similar to the checked token (same category or story).
- The designed Dip Check, comparing with similar tokens.
- A watchlist, and Buy via wallet with Mobile Wallet Adapter.

## Run the app

The Android project started from the Solana Mobile Kotlin template (Kotlin and Jetpack Compose).

```bash
./gradlew testDebugUnitTest
```

```bash
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk`. The app needs no key and no `.env`. It calls the proxy at `https://sniff-api.netlify.app`.

To run your own proxy, copy [`proxy/.env.example`](proxy/.env.example) and fill in your CoinGecko key. That file holds no real keys. Steps are in [`proxy/README.md`](proxy/README.md).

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
docs/screenshots/     real renders of the app's screens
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

The onboarding pictures and the mascot videos and posters are AI-generated, made with Higgsfield tools.

The chain icons are from [web3icons](https://github.com/0xa3k5/web3icons) (MIT licence). The logos belong to their projects.

## A small promise

Sniff tells you what it sees and why. It won't tell you what to buy. 🐾
