# Sniff end-to-end pass on an emulator

- commit: d12026f34d9ee9e8f044578f8da89906570286a0
- run: https://github.com/bluntbrain/Sniff-App-Coingecko-Long-Tail/actions/runs/48559087424
- app installed: release, SHA-256 680ed012a466f2e2e6e43e78c2761116e6020e3f4e1906cb4a6f5f95d5030396
- installed clean: the app was uninstalled first, and its data is cleared before each theme
- emulator: API 34, Pixel 6 profile, 1080x2400. Token checks use the live proxy.
- result: 62 checks passed, 12 failed

## Does not work

- [light] loading state (Sniffing…): the check finished before the loading text could be read (light-03-loading.png)
- [light] error-bad-address: shows "That doesn't look like a token address": on screen: Sniff | Connect wallet | Connect wallet | Not enough data to check this | CoinGecko shows no trading pool for this address on any chain it covers, so Sniff has nothing to judge. It may be a wallet and not a token, or too new to show up yet. | hello123 | Token address | Paste | Scan QR | Check | Try  (light-11-error-bad-address.png)
- [light] error-unsupported-chain-bitcoin: shows "That's a Bitcoin wallet address": on screen: Sniff | Connect wallet | Connect wallet | bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh | Token address | Paste | Scan QR | Check (light-12-error-unsupported-chain-bitcoin.png)
- [light] on the entry screen
- [light] on the entry screen
- [light] on the entry screen
- [dark] loading state (Sniffing…): the check finished before the loading text could be read (dark-03-loading.png)
- [dark] error-bad-address: shows "That doesn't look like a token address": on screen: Sniff | Connect wallet | Connect wallet | Not enough data to check this | CoinGecko shows no trading pool for this address on any chain it covers, so Sniff has nothing to judge. It may be a wallet and not a token, or too new to show up yet. | hello123 | Token address | Paste | Scan QR | Check | Try  (dark-11-error-bad-address.png)
- [dark] error-unsupported-chain-bitcoin: shows "That's a Bitcoin wallet address": on screen: Sniff | Connect wallet | Connect wallet | bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh | Token address | Paste | Scan QR | Check (dark-12-error-unsupported-chain-bitcoin.png)
- [dark] on the entry screen
- [dark] on the entry screen
- [dark] on the entry screen

## Works

- [light] app opens on the first-run slides
- [light] first-run slides (light-01-onboarding.png)
- [light] Skip leaves the slides
- [light] entry screen opens
- [light] entry screen (light-02-entry.png)
- [light] entry: Data by CoinGecko API is visible (light-02-entry.png)
- [light] on the entry screen
- [light] address typed in full: DezXAZ8z7P
- [light] Check button tapped
- [light] verdict card shows for the example token
- [light] verdict for BONK from live data: Looks normal (light-04-verdict-example-bonk.png)
- [light] verdict pass (Looks normal): BONK (light-04-verdict-example-bonk.png)
- [light] verdict-example-bonk: Data by CoinGecko API is visible (light-05-verdict-example-bonk-attribution.png)
- [light] back key returns to the entry screen
- [light] on the entry screen
- [light] Explore opens
- [light] Explore shows trending tokens
- [light] Explore (light-06-explore.png)
- [light] Explore: Data by CoinGecko API is visible (light-06-explore.png)
- [light] verdict-caution (Careful): TWO · Sol (light-07-verdict-caution.png)
- [light] verdict-caution: Data by CoinGecko API is visible (light-08-verdict-caution-attribution.png)
- [light] verdict-danger (Looks dangerous): QEPE · Sol (light-09-verdict-danger.png)
- [light] verdict-danger: Data by CoinGecko API is visible (light-10-verdict-danger-attribution.png)
- [light] back key leaves Explore
- [light] on the entry screen
- [light] address typed in full: hello123
- [light] Check button tapped
- [light] on the entry screen
- [light] address typed in full: bc1qxy2kgd
- [light] Check button tapped
- [light] mock wallet opens
- [dark] app opens on the first-run slides
- [dark] first-run slides (dark-01-onboarding.png)
- [dark] Skip leaves the slides
- [dark] entry screen opens
- [dark] entry screen (dark-02-entry.png)
- [dark] entry: Data by CoinGecko API is visible (dark-02-entry.png)
- [dark] on the entry screen
- [dark] address typed in full: DezXAZ8z7P
- [dark] Check button tapped
- [dark] verdict card shows for the example token
- [dark] verdict for BONK from live data: Looks normal (dark-04-verdict-example-bonk.png)
- [dark] verdict pass (Looks normal): BONK (dark-04-verdict-example-bonk.png)
- [dark] verdict-example-bonk: Data by CoinGecko API is visible (dark-05-verdict-example-bonk-attribution.png)
- [dark] back key returns to the entry screen
- [dark] on the entry screen
- [dark] Explore opens
- [dark] Explore shows trending tokens
- [dark] Explore (dark-06-explore.png)
- [dark] Explore: Data by CoinGecko API is visible (dark-06-explore.png)
- [dark] verdict-caution (Careful): TWO · Sol (dark-07-verdict-caution.png)
- [dark] verdict-caution: Data by CoinGecko API is visible (dark-08-verdict-caution-attribution.png)
- [dark] verdict-danger (Looks dangerous): QEPE · Sol (dark-09-verdict-danger.png)
- [dark] verdict-danger: Data by CoinGecko API is visible (dark-10-verdict-danger-attribution.png)
- [dark] back key leaves Explore
- [dark] on the entry screen
- [dark] address typed in full: hello123
- [dark] Check button tapped
- [dark] on the entry screen
- [dark] address typed in full: bc1qxy2kgd
- [dark] Check button tapped
- [dark] mock wallet opens

## Not covered by this run

- The proxy answering 5xx or 429. The app only talks to the live proxy, and the run cannot make it fail on demand. The proxy-error case here is a real 404.
- Pasting from the clipboard. The address is typed with adb, which the Paste button does not see.
- Scanning a QR code with the camera.
- A real phone, and a real wallet app. The wallet here is Solana Mobile's mock wallet.
