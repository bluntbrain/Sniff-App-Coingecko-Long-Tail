# Sniff API proxy

A small Netlify Function that sits between the Sniff Android app and the paid APIs.
The app never holds the CoinGecko or OpenRouter keys. They live only in Netlify
environment variables.

Plain Node 18+, no npm dependencies, one function file.

## Files

| File | What it is |
| --- | --- |
| `netlify/functions/api.js` | The proxy |
| `netlify.toml` | Sends `/api/*` to the function |
| `public/index.html` | Placeholder page so the site has something to publish |
| `.env.example` | Variable names only, no values |
| `test.mjs` | Local checks with a fake fetch, no network |

## Environment variables

| Name | Needed | What it does |
| --- | --- | --- |
| `COINGECKO_API_KEY` | Yes | CoinGecko Pro key, sent upstream as `x-cg-pro-api-key` |
| `OPENROUTER_API_KEY` | No | Turns on `POST /api/explain` and `POST /api/resolve`. Without it those routes return 503 |
| `OPENROUTER_MODEL` | No | Model for `/api/explain` and `/api/resolve`. Default `openai/gpt-4o-mini` |
| `APP_SHARED_SECRET` | No | If set, every request must send it in the `x-sniff-key` header |

Set them in Netlify under Site configuration > Environment variables.
Never put real values in code, in this repo or in the app.

## Routes

All are `GET` and forward to `https://pro-api.coingecko.com/api/v3`. Anything else is a 404.
`{network}` is a CoinGecko network id such as `solana`, `eth`, `base` or `bsc`.

| Route | Cache |
| --- | --- |
| `/api/ping` returns `{"ok":true}` | none |
| `/api/networks` returns `{"data":[{"id":"eth","name":"Ethereum"}, ...]}` | 1 hour |
| `/api/onchain/networks/{network}/tokens/{address}` | 60s |
| `/api/onchain/networks/{network}/tokens/{address}/info` | 60s |
| `/api/onchain/networks/{network}/tokens/{address}/pools` | 60s |
| `/api/onchain/networks/{network}/tokens/{address}/top_holders` | 60s |
| `/api/onchain/networks/{network}/pools/{pool}` | 60s |
| `/api/onchain/networks/{network}/pools/{pool}/ohlcv/{timeframe}` | 1 hour |
| `/api/onchain/networks/{network}/pools/{pool}/trades` | 60s |
| `/api/onchain/networks/{network}/trending_pools` | 60s |
| `/api/onchain/search/pools` (`network=` one id, default `solana`, or `all` for every network) | 60s |
| `/api/onchain/pools/megafilter` (`networks=` ids with commas, default `solana`) | 60s |
| `/api/search` (`query=` a ticker, up to 128 characters) | 10 min |

- `/api/search` is CoinGecko's coin search. Only `query` is forwarded, and the answer is cut down to `{ "coins": [{ "id", "name", "symbol", "market_cap_rank" }] }`, at most 25 coins. The app uses it to see whether a listed coin already uses a token's ticker.

- `{network}` must be on CoinGecko's own list (`/onchain/networks`), which the function fetches and keeps for an hour. An unknown network is a 400 and is never sent upstream. `solana` is always allowed and never needs the list, so the Solana routes work exactly as before.
- On `solana`, `{address}` and `{pool}` must be base58, 32 to 44 characters. On other networks they must be 2 to 200 letters, digits, `_`, `.`, `:` or `-`, with no slashes.
- `{timeframe}` must be `day`, `hour` or `minute`.
- Only a short allow-list of query params is forwarded per route. The rest are dropped.
- The memory cache is keyed by the full upstream path and query, so each network has its own entries.

### POST /api/explain (optional)

Body, max 1 KB:

```json
{ "verdict": "danger", "reasons": ["Top 10 wallets hold 80%", "Liquidity is tiny"] }
```

`verdict` is `pass`, `caution` or `danger`. The older words `normal` and `careful` are still accepted, because the first published app sends them. `reasons` is 1 to 4 strings of up to 200 characters.

Returns `{"verdict":"danger","sentence":"..."}` with one short plain-English sentence.
The app's rules decide the verdict. The model only phrases it (at most 48 tokens).
The same verdict and reasons are answered from memory for 10 minutes without asking the model again.

### POST /api/resolve (optional)

Finds which token a shared post is about, for posts that carry a cashtag or a name and no address.

Body, max 4 KB. `text` is cut to 2000 characters:

```json
{ "text": "$WIF just flipped everything https://x.com/someone/status/123" }
```

Returns:

```json
{ "status": "resolved", "token": { "network": "solana", "address": "...", "symbol": "WIF", "name": "dogwifhat", "liquidity_usd": 9000000, "confidence": "high" }, "candidates": [ ... ], "reason": null }
```

- `status` is `resolved`, `choose` or `none`. `resolved` means exactly one token was found and the model was sure. `choose` means the person has to pick from `candidates` (at most 3).
- `reason` is set only with `none`: `no_token`, `link_only` (the text is just a link, and the proxy does not open links) or `model_unavailable`.
- One model call per request, with a strict JSON schema. A link-only text and a cached answer make no model call.
- The model's answer is checked before anything is returned. An address must be in the text letter for letter and be the shape of a Solana or 0x address. A symbol or name must be in the text too. Every token must then be found on CoinGecko (`/onchain/search/pools`), and a symbol must match the pool's base token exactly. Tokens are ordered by the money in the pools the search showed.
- A cashtag in the text, such as `$BONK`, is always looked up, even when the model leaves it out. One the model did not report is marked `medium`, so it is offered as a choice and never checked unasked.
- A leading `$` is ignored when symbols are compared, because some tokens carry it in their on-chain symbol (dogwifhat's is `$WIF`).
- The model never sees or changes a verdict. It only helps find which token to check.
- The same text is answered from memory for 10 minutes.

## Limits

- 30 requests per minute per IP across all routes.
- `/api/explain`: 6 per minute per IP, and 60 fresh questions per minute from everyone together.
- `/api/resolve`: the same, counted separately: 6 per minute per IP, and 60 fresh posts per minute from everyone together.
- Over a limit gives `429 {"error":"rate_limited"}` with a `Retry-After` header in seconds.
- The limits live in memory, per function instance, so they are soft: a new or second instance starts counting from zero. There is no shared secret in the app, because it could be pulled out of the APK.
- Paths over 200 characters, search text over 128 characters and forwarded query strings over 600 characters are rejected with 400.
- GET requests with a body are rejected.
- CORS allows any origin.
- Upstream error bodies are never passed through. Errors come back as short codes like `upstream_error`.
- Responses carry `x-sniff-plan` (not sensitive) and `x-sniff-cache` (`hit` or `miss`).

## Test

```bash
node proxy/test.mjs
```

## Deploy

1. Create a Netlify site from this repo with base directory `proxy`.
2. Add the environment variables.
3. Deploy, then open `/api/ping`.
