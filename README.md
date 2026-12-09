<p align="center">
  <img src="design/assets/banners/sniff-banner.jpg" alt="Sniff. Before you ape, sniff it." width="100%">
</p>

# Sniff

**Before you ape, sniff it.**

Sniff is a Share to Check app for Solana tokens. You see a token in a post, tap Share, pick Sniff from the Android share sheet, and get a friendly verdict in about three seconds: **Looks normal**, **Careful** or **Looks dangerous**, with the reasons in plain words. The data comes from CoinGecko.

It is being built for the CoinGecko Long Tail hackathon.

> **Status:** design is done and the Android project is set up from the Solana Mobile template. The app logic is not built yet. Every token, number and post in the screens below is sample data.

## The problem

You're scrolling X or Telegram. Someone posts a new token and says it's going to 100x. Today you either buy blind, or copy the address, open three websites and check by hand. Most people buy blind.

## How it works

1. **Share.** Tap Share on a post, link or token address and pick Sniff.
2. **Loading.** Sniff finds the token, checks liquidity and holders, and compares it with tokens like it.
3. **Verdict.** One line: Looks normal, Careful or Looks dangerous.
4. **Why.** Four short reasons: how old the token is, how much liquidity is in the pool, how much the top wallets hold, and whether the price already pumped.
5. **Dip Check.** What happened to tokens that looked like this one.
6. **Next step.** Watch it (get an alert later) or Buy via wallet.

## Dip Check

Dip Check answers one question: how often did similar tokens fall 70% within a week?

It compares the token with similar Solana tokens and shows the answer as ten paw prints. Eight filled paws means it happened 8 out of 10 times.

## Safer alternatives

<p align="center">
  <img src="design/assets/banners/sniff-safer-alternatives.jpg" alt="A dangerous token on the left, three safer ones on the right" width="100%">
</p>

When a token comes back Careful or Looks dangerous, Sniff doesn't stop at "no". It shows two or three similar tokens, from the same category or story, that carry much less risk. Each one has its own verdict chip, age, liquidity and a one-line reason it is safer.

Tap **Check this one** to open a **Why it's safer** screen that puts the two tokens side by side.

Safer isn't the same as safe. Sniff gives a quick read on risk. It is not financial advice.

## Screens

All nine screens, in light and dark. Sample data throughout.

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

## The plan

- An Android app in Kotlin and Jetpack Compose, started from the Solana Mobile Seeker template.
- CoinGecko API for token age, liquidity, holders and price history.
- Mobile Wallet Adapter for the Buy via wallet step.
- An Android share target, so Sniff shows up in the share sheet of any app.

## Run the app

The Android project started from the Solana Mobile Kotlin template. Today it has one screen: connect a wallet, sign a short sign-in message, disconnect. It uses the Biscuit design and follows the phone's light or dark mode. The verdict screens are not built yet.

```bash
./gradlew assembleDebug
```

What to install, how to run it on a Seeker or an emulator, and where keys go: see [docs/SETUP.md](docs/SETUP.md).

**Build verified.** `./gradlew assembleDebug` builds a debug APK (about 12.6 MB) and the 19 unit tests pass. The wallet flow is tested against a fake wallet only. It has not been run on a device or with a real wallet app yet.

## Repo layout

```
README.md
NOTICE                credits for the template and fonts
settings.gradle.kts   Android project (Gradle) at the repo root
build.gradle.kts
gradle/  gradlew
app/                  the Android app module, package app.sniff.seeker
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
