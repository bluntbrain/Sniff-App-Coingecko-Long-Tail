# Address handling and the token row

Pictures of the real screens, drawn by the app's own code in the screenshot test (Robolectric
and Roborazzi, 360 dp wide). They are not from an emulator or a phone.

| File | What it shows |
| --- | --- |
| `address-bitcoin-light.png`, `address-bitcoin-dark.png` | A `bc1q` Bitcoin address. Sniff says what it is and why it cannot be checked. No request is sent. |
| `address-bitcoin-keyboard-up.png` | The same answer in the layout used while the keyboard is up. The keyboard itself is not drawn: the picture is only as tall as the space a keyboard leaves. The note scrolls. On a phone Check also puts the keyboard away, which a render cannot show. |
| `address-junk-light.png`, `address-junk-dark.png` | `hello123`. Caught on the phone, no request sent. |
| `token-row-image-light.png`, `token-row-image-dark.png` | The result screen for Claudia, cropped under the verdict card. The token row leads with a picture. **The picture is a stand-in drawn by the test, not Claudia's logo**: CoinGecko's image host cannot be reached from the machine that draws these, so the test hands the image loader a plain teal and yellow disc for the token's real link. It shows where a loaded picture sits and how it is cut to a circle. |
| `token-row-fallback-light.png`, `token-row-fallback-dark.png` | The same screen when the picture does not load: the same circle with the ticker's first letters. This is also what shows when a token has no picture. |

The verdict in the token row pictures comes from the whole answers saved from the live proxy on
11 December 2026 (`app/src/test/resources/live/checks/`), unedited.

The older pictures in `../checks/` and `../verdict/` were drawn before the token row changed and
still show the name and ticker on one line with no picture.

To draw them again:

    ./gradlew testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest.address*' --tests '*ScreenshotTest.tokenRow*'

They are written to `app/build/screenshots/`.
