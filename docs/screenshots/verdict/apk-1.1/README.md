# The 1.1 release build running on an emulator

These two pictures are real frames from an Android emulator (API 33, 1080 x 2340) with the
signed release APK installed: versionCode 2, versionName 1.1, SHA-256
`915d192b76cbd7e54b699364f5d23d92b010c1338926755d277ed2efa8c653bf`. That build is not published, and a later build
(versionCode 3) has replaced it. These frames are of the versionCode 2 build only.

| File | What it shows |
| --- | --- |
| `emulator-1-onboarding-first-screen.png` | The first screen after launch: "Paste any token. Sniff it.", Skip and Next |
| `emulator-2-home-screen.png` | The home screen after tapping Skip: the token address field, Paste, Scan QR, Check |

What they prove: the APK installs, launches, stays up and draws these two screens.

What they do not prove: no token check was run. The emulator had no hardware acceleration
and was too slow to type an address in the time allowed, so the result screen, the verdict
wording and the waived and not-run states have not been seen on a device or an emulator.

In the home screen picture the "Connect wallet" button's outline is partly missing on its
left and bottom edge. A frame taken three minutes later drew it whole. That is probably a
frame caught mid-draw on a starved emulator, but it has not been confirmed.
