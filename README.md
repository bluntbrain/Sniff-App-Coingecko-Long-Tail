# Sniff

**Share to Check: a 3-second safety verdict on any Solana token, before you buy.**

## The problem

You're scrolling X or Telegram. Someone posts a new Solana token: "this is going to 100x". Your hands itch to buy.

Today you have two options:

- Buy blind.
- Copy the address, open three websites, and check by hand.

Most people buy blind.

## The idea

1. Tap **Share** on the post or link.
2. Pick **Sniff** from your phone's share menu.
3. In about 3 seconds, get one clean verdict card.

No copy-pasting. No tabs. You never leave the app you were in for long.

## The verdict card

Built on CoinGecko data, the card shows four things:

**1. A verdict in one line**

| Colour | Verdict |
| --- | --- |
| 🟢 Green | Looks normal |
| 🟡 Yellow | Careful |
| 🔴 Red | Looks dangerous |

**2. Why, in plain words**

- How old the token is
- How much real trading liquidity it has
- How concentrated the holders are
- Whether the price has already pumped

**3. A history line (Dip Check)**

What happened to tokens that looked like this one. For example:

> Tokens like this fell 70% within a week, 8 out of 10 times.

**4. Two buttons**

- **Watch it** — alert me later
- **Buy** — via the wallet

## How it works

```
Share a post or link
        │
        ▼
Find the token address in the shared text
        │
        ▼
Pull token data from CoinGecko
(age, liquidity, holders, price history)
        │
        ▼
Score the signals  ──►  Green / Yellow / Red
        │
        ▼
Dip Check: compare against similar past tokens
        │
        ▼
Verdict card  ──►  Watch it  |  Buy
```

## Why long-tail tokens

Big tokens are already well covered. The risk is in the long tail: tokens that are hours or days old, with thin liquidity and a handful of wallets holding most of the supply. That's where people lose money, and that's where a fast check helps most.

## Status

Idea stage. No code yet — this README is the starting point.

## Disclaimer

Sniff gives a quick read on risk. It isn't financial advice, and a green verdict doesn't mean a token is safe.
