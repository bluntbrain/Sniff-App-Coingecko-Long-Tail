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
| `OPENROUTER_API_KEY` | No | Turns on `POST /api/explain`. Without it that route returns 503 |
| `OPENROUTER_MODEL` | No | Model for `/api/explain`. Default `openai/gpt-4o-mini` |
| `APP_SHARED_SECRET` | No | If set, every request must send it in the `x-sniff-key` header |

Set them in Netlify under Site configuration > Environment variables.
Never put real values in code, in this repo or in the app.

## Routes

All are `GET` and forward to `https://pro-api.coingecko.com/api/v3`. Anything else is a 404.

| Route | Cache |
| --- | --- |
| `/api/ping` returns `{"ok":true}` | none |
| `/api/onchain/networks/solana/tokens/{address}` | 60s |
| `/api/onchain/networks/solana/tokens/{address}/info` | 60s |
| `/api/onchain/networks/solana/tokens/{address}/pools` | 60s |
| `/api/onchain/networks/solana/tokens/{address}/top_holders` | 60s |
| `/api/onchain/networks/solana/pools/{pool}` | 60s |
| `/api/onchain/networks/solana/pools/{pool}/ohlcv/{timeframe}` | 1 hour |
| `/api/onchain/networks/solana/pools/{pool}/trades` | 60s |
| `/api/onchain/networks/solana/trending_pools` | 60s |
| `/api/onchain/search/pools` (always searches Solana) | 60s |
| `/api/onchain/pools/megafilter` (always Solana) | 60s |

- `{address}` and `{pool}` must be base58, 32 to 44 characters.
- `{timeframe}` must be `day`, `hour` or `minute`.
- Only a short allow-list of query params is forwarded per route. The rest are dropped.

### POST /api/explain (optional)

Body, max 1 KB:

```json
{ "verdict": "danger", "reasons": ["Top 10 wallets hold 80%", "Liquidity is tiny"] }
```

`verdict` is `normal`, `careful` or `danger`. `reasons` is 1 to 4 strings of up to 200 characters.

Returns `{"verdict":"danger","sentence":"..."}` with one short plain-English sentence.
The app's rules decide the verdict. The model only phrases it (at most 48 tokens).
The same verdict and reasons are answered from memory for 10 minutes without asking the model again.

## Limits

- 30 requests per minute per IP across all routes.
- `/api/explain`: 6 per minute per IP, and 60 fresh questions per minute from everyone together.
- Over a limit gives `429 {"error":"rate_limited"}` with a `Retry-After` header in seconds.
- The limits live in memory, per function instance, so they are soft: a new or second instance starts counting from zero. There is no shared secret in the app, because it could be pulled out of the APK.
- Paths over 200 characters, search text over 64 characters and forwarded query strings over 600 characters are rejected with 400.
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
