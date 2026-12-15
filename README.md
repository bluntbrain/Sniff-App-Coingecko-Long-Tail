<p align="center">
  <img src="design/assets/banners/sniff-banner.jpg" alt="Sniff. Before you ape, sniff it." width="100%">
</p>

# Sniff

**Before you ape, sniff it.**

Sniff is a safety check for crypto tokens on Solana, Ethereum and the other chains CoinGecko's on-chain data covers. Give it a token and it answers with a verdict: **Pass**, **Caution** or **Danger**, with the reason for each check in plain words. The data comes from the CoinGecko API.

Share a post or link with a token address to Sniff, scan a QR code, or paste the address.

It is being built for the CoinGecko Long Tail hackathon.

> **Status:** the app builds and every feature under "What works today" is in the code with unit tests. It has passed one automated run on an emulator, and has not been run on a real phone yet. See "Verified, and not" for exactly what has been checked.

## Install

**Download the APK:** [sniff-release-1.0.apk](https://sniff-api.netlify.app/sniff-release-1.0.apk) (5,145,374 bytes). The same file is committed in the repo at `proxy/public/sniff-release-1.0.apk`.

The GitHub release asset at v1.0.0 still holds the earlier 1.0 build (5,112,606 bytes, SHA-256 `680ed012a466f2e2e6e43e78c2761116e6020e3f4e1906cb4a6f5f95d5030396`). The link above is the current build; use it until that asset is replaced.

| | |
| --- | --- |
| App | `app.sniff.seeker`, version 1.1 (versionCode 3) |
| Size | 5,145,374 bytes |
| APK SHA-256 | `02a7862de9377fd0788160e5b03d32a200663bd34d4201bc2bd3944fc453563b` |
| Signing certificate SHA-256 | `60ebfb9a9ba6f710a042dec597c0ac6b4bb910f5107c31d3c3c5e2b46724bb54` |

To check the file you downloaded:

```bash
sha256sum sniff-release-1.0.apk
```

If you have a debug build of Sniff installed, uninstall it first. The release is signed with a new key, so Android will not install it over a debug build.

This is the shrunk release build. Its signature verifies and it has been run on an emulator, not yet on a real phone. It carries the rebuilt verdict (Pass, Caution, Danger, with waived and not-run shown as their own states) and the share fix, so a bare X post link resolves to its token. The address fixes, the exchange-ticker scope on the venue check and the example-token swap are in the code on master, not in this APK.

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
| `/onchain/networks/{network}/tokens/{address}` | Price, market cap, fully diluted value, 24h volume and total pool money |
| `/onchain/networks/{network}/tokens/{address}/info` | Name, symbol, holder count, the honeypot flag, mint and freeze authority, the developer wallet and its share, launchpad status, and whether CoinGecko lists the token |
| `/onchain/networks/{network}/tokens/{address}/pools` | The pool addresses (taken out of the holder list), each pool's money and age, and the 1h and 24h price moves |
| `/onchain/networks/{network}/tokens/{address}/top_holders` | The 10 biggest wallets, on the chains CoinGecko has holder data for |
| `/onchain/networks/{network}/pools/{pool}` | How much of the main pool's liquidity is locked |
| `/search` | For a token CoinGecko does not list: whether a ranked coin already uses its ticker |
| `/onchain/search/pools` | Finds which chain a pasted address is a token on, across every network in one call |
| `/onchain/networks/{network}/trending_pools` | The Explore list, with token names and pictures through `include=base_token` |
| `/onchain/pools/megafilter` | "Tokens with stronger basics": pools that already meet a set of pool minimums |
| `/onchain/networks` | The list of chains Sniff accepts and offers in the Explore filter |

Fixed rules in [`VerdictRules.kt`](app/src/main/java/app/sniff/seeker/check/VerdictRules.kt) turn those numbers into the verdict. No model decides it. A full check is five calls, or six for a token CoinGecko does not list.

## How Solana Mobile is used

- The Android project started from Solana Mobile's [kotlin-compose-minimal](https://templates.solanamobile.com/templates/mobile/kotlin-compose-minimal) template.
- Wallet connect uses Solana Mobile's `seeker-connect` library (Mobile Wallet Adapter underneath): connect a wallet, sign a short sign-in message, disconnect. The code is in [`wallet/`](app/src/main/java/app/sniff/seeker/wallet).
- The app identifies itself to wallets as "Sniff" at `https://sniff.bluntbrain.com`, on Solana mainnet-beta.
- **Wallet scan in the source build (1.2.0).** Connect to see native SOL and positive token balances from both Solana token programs. Sniff checks each mint using the same rules as a pasted address. Tap a verdict count to filter, a queued row to check it next, or a finished row to see its report. Signing is optional.
- The wallet screen sends the public address to Solana RPC. Only token mints go to the CoinGecko proxy for the scan. The list is held in memory. The proxy has a request budget, so large wallets take several minutes. Keep the wallet screen open to let the queue finish.
- It is sign-only. Sniff never builds, requests or sends a transaction and never touches funds. Checking tokens works without a wallet.
- It is built for the Seeker: share a post to Sniff from any app, scan a QR code, haptics on every result.
- What has been checked: connect and sign in passed on an Android emulator with Solana Mobile's mock wallet ([`e2e-emulator.yml`](.github/workflows/e2e-emulator.yml)). It has not been run on a real Seeker or with a real wallet app.

## Built for this hackathon

Sniff is a new project, not an existing one. The first commit is from 9 December 2026 and everything in this repo was built after 1 December: the app, the rules, the proxy, the design system and the tests. The only thing it started from is the Solana Mobile template named above.

## What works today

In the Android app:

- **Paste and check.** Paste a token address on the home screen and tap Check. Sniff works out the chain from the address (see "Which chains work").
- **Try an example.** A link on the home screen, "Try an example", runs a live check on one example token: Claudia on Solana, `2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM`. It is an example only, not a recommendation and not a token Sniff endorses. It was picked on 11 December 2026 because the live check on it came back Pass with 15 of 16 checks run and no caution, so a first look shows a full result. The verdict is worked out from live data every time, so it can change. The address lives in one place, [`Example.kt`](app/src/main/java/app/sniff/seeker/check/Example.kt).
- **A rule-based verdict: Pass, Caution or Danger.** Fixed rules decide it, not a model. Each check ends as a red flag, a caution, clear or not run, and every one is shown with its reason. The rules are in [`VerdictRules.kt`](app/src/main/java/app/sniff/seeker/check/VerdictRules.kt).
  - **Danger** is any single red flag. Nothing is averaged. The red flags: CoinGecko marks it a honeypot; someone can still mint or freeze, unless that is waived for a stablecoin (see below); the top 10 wallets excluding identified pools hold over 50%; one wallet that is not an identified pool holds over 30%; under $10K in its pools, or no pool at all; pool money under 2% of market cap, unless that is waived for a top 200 coin (see below); none of the main pool's liquidity is locked, unless that is waived for a top 200 stablecoin (see below); a fall of 50% or more in a day on at least $10K of trading; CoinGecko does not list the contract and a ranked coin already uses its ticker; CoinGecko has delisted the coin and it still traded in the last day.
  - **Caution** names its reason: top 10 excluding pools between 25% and 50%, or one wallet between 15% and 30%; the developer's wallet holds 5% or more, or is one of the biggest holders; locked liquidity unknown or under 90%; one pool holds over 95% of the liquidity, or the oldest pool is under 24 hours old; market cap under half of fully diluted value; no honeypot result and no mint or freeze data; a launchpad token that has not graduated; a 50% fall on thin trading; supply up more than 10% over the 30 day chart; more than half of the exchange volume on venues outside CoinGecko's top 50 by trust rank, or a top ticker CoinGecko marks stale or anomalous; a delisted coin with no trading seen. A main check that could not run (who holds it, pool money) is a Caution too.
  - **Pass** reads like "No red flags in 15 of 16 checks. Not run: honeypot. No source: community reports." The count is worked out from the rows on screen, never typed in. It is only given when there is no red flag and no caution and the main checks ran. It never says the token is safe.
- **What the rules look at:** how much money is in the token's trading pools, how old the oldest pool we can see is, how much of the supply the 10 biggest wallets hold, how much traded in the last day, a big price fall in the last day, and whether CoinGecko lists the token.
- **Three checks for a coin CoinGecko lists.** They need the coin's id (`coingecko_coin_id`), so on a token with no coin behind it all three read "Not run" with that reason.
  - *Delisted while still trading* is its own row and a red flag: the coin's id is in CoinGecko's list of coins it no longer lists (`/coins/list?status=inactive`) and the token traded in the last day. It is separate from the listing check, because never listed and delisted are different facts. A delisted coin with no trading seen is a caution, never clear. If the list cannot be read the row is not run.
  - *Supply up more than 10%* is a caution. Supply is market cap divided by price at the first and last usable points of CoinGecko's 30 day chart, and the row says it is implied that way and is not CoinGecko's official circulating supply. The row gives the real span (a young coin has fewer days). Fewer than two points with both a price and a market cap above zero, or a failed call, is not run.
  - *Trading venues* is one row with two halves, and a caution if either fires. The ticker half: the exchange ticker with the most volume is marked `is_stale` or `is_anomaly`. The venue half: more than half of the exchange volume sits on exchanges ranked below 50 by `trust_score_rank` in `/exchanges`, or with no rank. Per-ticker trust scores are null in CoinGecko's answers today, so the exchange list is the only rank used. That list ranks DEXes as well, so being in it does not make a venue an exchange: a ticker whose pair is written as contract addresses is a DEX pool and is skipped for both halves, because the pool money, pool age and locked liquidity checks already cover it. A venue not in the list is left out of the ratio too. A coin whose only tickers are DEX pools gets "Not run" on this row. With no exchange volume, the venue half does not run and the row says only the ticker half ran.
  - The two lists (delisted coins, exchanges) are fetched at most once a day and kept in memory and in the app's cache folder. They are never fetched per check. A listed coin costs two more calls per check than before: its tickers and its chart.
- **Verdict checklist.** Numbered checks are grouped by outcome. A green tick means a check passed. A red flag marks a risk, an amber triangle marks a caution and a yellow dash means the check could not run. Key figures are bold. The link and address copy action share one row.
- **Community reports: no source.** The result screen shows a separate “No source” notice after the numbered checklist. CoinGecko removed its community data in August 2026 and nothing replaced it. Neither number in “N of M checks” includes this notice.
- **Right pools only.** A token's pool list also includes pools where it is just the second coin. Sniff judges from pools where the token is the main coin, and adds a note if it had to fall back.
- **Honest gaps.** A check with no data is shown as "Not run" and named under the verdict. Unknown is never read as a pass: a honeypot result of "unknown" is not a "no", a missing market cap is not zero, and a chain with no holder data gets no holder number.
- **Who holds it.** The card reads "Top 10 wallets excluding identified pools: X%". A wallet is left out when its address is one of the pools CoinGecko returns for the token, or CoinGecko labels it "LP". The sum is over the 10 wallets CoinGecko lists, so with one pool left out it covers nine. Exchange and team wallets cannot be told apart, on Solana or anywhere else, so they are still counted, and the card says so. If CoinGecko gives a top 10 figure but no wallet list, the pools cannot be taken out and the check is marked not run.
- **Three waivers, and no others.** A waived fact is one that would be a red flag on an ordinary token and is not counted on this one. The checklist groups these checks under “Waived” with a slash and an explanation for each. The line under the verdict names each waiver. All three read CoinGecko's own coin page (`/api/coins/{id}` on the proxy), not a list of names, tickers or addresses.
  - *Pool money under 2% of market cap* is waived when CoinGecko lists the token, ranks the coin in its top 200 by market cap (`market_cap_rank`), and the token has at least $250K in its pools. Such a coin trades mostly on exchanges, so its on-chain pools are always small next to its market cap. Rank is used because it does not drift as the market moves. On 10 December 2026 that put Tether (#3), USDC (#4), Pepe (#49), Bonk (#161), IOTA (#193) and dogwifhat (#198) inside the line, and ENS (#201), Kamino (#205) and Compound (#214) outside it. All three parts must be known to be true: with no listing, no rank or no pool money figure the token is not treated as big, and the red flag fires. Wrapped coins such as Wrapped Bitcoin have no rank on CoinGecko, so nothing is waived for them. If the market cap or the pool money is missing there is no ratio at all, so that check is named as not run.
  - *Mint or freeze control* is waived when CoinGecko's coin page has `Stablecoins` in its `categories`. An issuer that can mint and freeze is how a stablecoin works. A token CoinGecko has not put in that category gets no waiver, whatever it is called.
  - *None of the main pool's liquidity being locked* is waived only when both of the above hold: the coin passes the same top 200 test and CoinGecko has it in `Stablecoins`. A stablecoin that big is traded by many market makers who do not lock what they add. For every other token, a top 200 coin that is not a stablecoin included, it stays a red flag. Partly locked or unknown stays a caution for everyone.
  - Nothing else is excused: concentration, honeypot, thin pools and the rest fire as on any token. So in the saved test data Wrapped BTC on Ethereum is still Danger (ten wallets that are not identified pools hold 54.4%, one of them 31%). USDC on Solana is Caution: its three waived facts are shown as waived, and two cautions about who holds it remain. Without CoinGecko's classification the same data is Danger.
- **The numbers.** Price, market cap, 24h volume and liquidity, a link to the token's page on CoinGecko (or GeckoTerminal, CoinGecko's on-chain site, for a token it does not list) and a button that copies the address.
- **Dip check.** Says whether the token is dipping and by how much, from the last hour and last day of its biggest pool, and whether trading is busier or quieter than usual. It describes what happened. It does not predict anything and never changes the verdict.
- **Tokens with stronger basics.** Under a Caution or Danger verdict, up to three tappable tokens. Sniff asks CoinGecko's megafilter for pools on the token's own chain that meet a set of pool minimums (at least $50K in the pool, at least 30 days old, at least $1K traded in a day, no fall of 50% or more, top 10 wallets under 50%, listed on CoinGecko, not a known honeypot), takes them in trending order, checks those pool minimums on the answer itself and shows the three with the biggest pools. If that call fails or has nothing, it falls back to trending pools. They are not tokens similar to the one you checked, and the card never calls them safe. Tap one to run the full check on it.
- **Explore.** A list of tokens from CoinGecko's trending pools, with name, symbol, price, 24h change and chain, and a chain filter that opens with Solana, Ethereum, Base, BNB Chain, Polygon and Arbitrum and then lists every other chain by name. Each row shows the token's picture from CoinGecko's own image link (cached in memory and on disk by Coil), or a circle with the symbol's first letters when there is no picture or it fails to load. Eleven chains have an icon bundled in the app (Solana, Ethereum, Base, BNB Chain, Polygon, Arbitrum, Optimism, Avalanche, Tron, TON, Sui); every other chain gets a plain circle with its initials, because CoinGecko's network list has no logos. Tapping one runs the normal check. Trending is not a verdict, and the page says so. It has not been seen running on a device or emulator.
- **Share to check.** Share text or a link from another app and pick Sniff. It finds the first Solana or 0x address in the text and checks it.
- **Scan a QR code.** The camera reads a QR code on the phone (CameraX and ZXing, no picture leaves the device). Camera permission is asked for when you open the scan screen, with a way forward if you say no.
- **One plain sentence.** After the rules decide the verdict, the proxy writes one sentence about it with a language model. It is labelled as AI-written, it never changes the verdict, and the app drops it if it argues with the verdict or fails to arrive, and shows its own line instead.
- **Onboarding.** Three full-screen slides the first time the app opens, with Skip and Get started. Shown once.
- **Haptics.** A light click on taps, a double tick when a wallet connects, a sign-in works or a QR code is read, a triple buzz on errors, and a verdict buzz that gets stronger from Pass to Caution to Danger. Silent if touch feedback is off in the phone's settings.
- **Tap the puppy.** On the home screen, tap Sniff to play one of five silent reactions. The next tap advances to the next one. A quick extra tap queues one more. Pasting an address or checking a token immediately takes priority. With Android animations turned off, a tap shows the corresponding still pose for one second.
- **Motion.** Sniff plays a short reaction on paste, on successful signing and before a verdict. Idle and loading videos loop. All videos and stills ship with the app in light and dark versions. Buttons squash when pressed, result cards slide in, and Danger gives a short shake. With animations removed in the phone's settings, the app shows stills and skips transition delays.
- **Friendly errors** for a bad address, a token CoinGecko doesn't know, shared text with no address, no internet and too many requests.
- **Wallet connect (optional).** Connect a Solana wallet, sign a short sign-in message, disconnect. Checking tokens does not need it. It uses Solana mainnet-beta for wallet connect and message signing only. The app makes no transactions and never touches funds.
- **Light and dark**, following the phone.

Behind it:

- **A small proxy** in [`proxy/`](proxy/README.md) holds the CoinGecko and OpenRouter keys. The app only talks to the proxy and has no key in it.

What the rules cannot check, because CoinGecko's data does not have it: buy and sell taxes, upgradeable (proxy) contracts, sniper or bundled launch wallets, and anything about the team. The result screen says this under the reasons.

Rules in the spec that are not built: community reports, because there is no source for them (see above). It is shown as "no source" and never as checked. Three that used to be on this list are built now: delisted while still trading, supply growth, and trading venues. They are covered by unit tests on saved live answers and drawn in [`docs/screenshots/checks/`](docs/screenshots/checks/README.md); they have not been seen running on a phone or emulator. The 90-day drawdown rule only fires with under $10K of liquidity, which is already a red flag by itself, so it changes no verdict.

A Pass means no red flag in the checks that ran. It does not mean the token is safe.

### Verified, and not

| | |
| --- | --- |
| Builds | `./gradlew assembleDebug` makes a debug APK (about 20.6 MB) |
| Unit tests | 243 pass (36 more, the screenshot renders, are skipped unless asked for): a layout test that measures the entry screen fits without scrolling, the rules, chain detection, the local address pre-check (with a count proving junk and Bitcoin input send no request), the result token row, the per-chain coverage notes, the Explore list and its chain filter, the JSON parsing, holders, dip check, alternatives, address finding, QR decoding from a drawn QR picture, the explanation sentence, the error paths against a fake proxy on localhost, and the wallet flow against a fake wallet |
| Real data | The parsers and the rules are tested against real responses saved from the live proxy: Bonk, Pepe, Wrapped BTC, USDT on Tron and trending pools, plus cirBTC on Arc, TWO, CLAUDIA and TripleT on Solana, USDT on Ethereum and USDC on Solana with their main pool's page, and one coin search answer. Their verdicts and reason lines are asserted in [`VerdictFixtureTest.kt`](app/src/test/java/app/sniff/seeker/check/VerdictFixtureTest.kt) |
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
| A Bitcoin wallet address (`1...`, `3...`, `bc1q...`, `bc1p...`) | Not checked, and worked out on the phone with no request sent. Sniff says it is a Bitcoin wallet address. CoinGecko's on-chain data has no Bitcoin network (it lists 222 networks and Bitcoin is not one), and Bitcoin has no token contracts or pools to read. A Bitcoin-backed token such as WBTC on Ethereum is checked like any other token. |
| Text that is not an address (`hello123`, a word, a cut-off paste) | Caught on the phone, with no request sent. Sniff says it does not look like a token address and what one looks like: 32 to 44 base58 characters on Solana, `0x` plus 40 hex characters on EVM chains. The check is loose on purpose so it never turns away a real address from another chain: anything with a separator (`. : _ -`), only digits, a `0x` hex start, or 25 characters or more still goes to the search. |
| An address with no pool anywhere | "Not enough data to check this", with the reason. No verdict is shown. |

What each chain gets:

| Part of the check | Where it works | Where it is missing |
| --- | --- | --- |
| Pool money, pool age, trading, 24h price fall, CoinGecko listing | Every chain | Nowhere, if the token has a pool |
| Dip check | Every chain | Only when the token has no pool, and the card says so |
| Top holders | The 21 chains CoinGecko documents for holders: Solana, Ethereum, Base, BNB Chain, Polygon, Arbitrum, Optimism, Avalanche, Stable, Robinhood, Linea, Arc, Monad, Unichain, ZkSync, World Chain, HyperEVM, TON, Sui, Ronin, Bittensor | Every other chain (Tron, for example). The card says "Top holders aren't in CoinGecko's data for this chain", the holder list is not requested, and the verdict is not marked down for it. |
| Tokens with stronger basics | Every chain, from that chain's own pools | CoinGecko's megafilter may return nothing on small chains, and then trending pools are used |

The verdict card names the chain and says how many checks ran and which did not. The wallet connect flow is still Solana only.

Checked against the live proxy from a computer on 10 Dec 2026, with the app's own check code: Bonk and Wrapped SOL (Solana), PEPE and LayerZero (Ethereum), USDT (Tron, no holder data), an address that is a token on seven chains (the app asked which), WBTC (found on two chains), and a Bitcoin address (explained, not checked). None of this has been seen running on a phone or emulator.

## The problem

You're scrolling X or Telegram. Someone posts a new token and says it's going to 100x. Today you either buy blind, or copy the address, open three websites and check by hand. Most people buy blind.

## How it will work

This is the full design. Steps 1, 3 and 4 exist today. Dip Check exists in a simpler form (see below). Watch and Buy are not built.

1. **Share.** Tap Share on a post, link or token address and pick Sniff.
2. **Loading.** Sniff finds the token, checks liquidity and holders, and compares it with tokens like it.
3. **Verdict.** One word: Pass, Caution or Danger.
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

In the design, when a token comes back Caution or Danger, Sniff doesn't stop at "no". It shows two or three similar tokens, from the same category or story, that carry much less risk. Each one has its own verdict chip, age, liquidity and a one-line reason it is safer.

Tap **Check this one** to open a **Why it's safer** screen that puts the two tokens side by side.

Safer isn't the same as safe. Sniff gives a quick read on risk. It is not financial advice.

## Design mockups

These are the design mockups, not screenshots of the app. All nine screens, in light and dark. Every token, number and post in them is sample data.

![All screens, light mode](design/previews/all-screens-light.png)

![All screens, dark mode](design/previews/all-screens-dark.png)

These previews were drawn before the verdict words changed to Pass, Caution and Danger, so they show the older words.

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
| Primary | `#2d5bd7` | `#3a6be8` |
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
