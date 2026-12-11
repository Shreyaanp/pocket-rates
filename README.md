# Pocket Rates

Convert INR, CNY and USD in either direction. Pocket Rates refreshes from Frankfurter and tries ExchangeRate-API if the first provider fails. The converter displays the quote date and uses the saved rate or a dated bundled quote when offline.

## Install on Android

Open [GitHub Releases](https://github.com/Shreyaanp/pocket-rates/releases), download the APK from the newest build, and open it. Android may ask you to allow app installation from Chrome or Files.

Tap **Float**, allow **Display over other apps** for Pocket Rates, return to the app and tap **Float** again. Drag the bar by its conversion text, tap the text to edit the amount in place, or tap **×** to close it. In the expanded bar, tap either currency to cycle through INR, CNY, and USD, or tap **⇄** to swap the pair. Tap the result or the keyboard’s **Done** key to collapse the bar. Some Android screens hide overlays. The calculator also supports OxygenOS Floating Window from the Recent Apps card menu when available.

## CI and delivery

GitHub Actions compiles, runs conversion unit tests and Android lint, verifies the APK signature and checks that at least one rate provider returns valid INR and CNY quotes. Pull requests produce an Actions artifact. Passing builds on `main` also publish a downloadable APK to GitHub Releases as a prerelease.

To install one CI build over another, use the same signing key for all published builds. Generate a PKCS12 key on a trusted computer and keep a backup outside GitHub.

```sh
keytool -genkeypair -storetype PKCS12 -keystore pocket-rates.p12 -alias pocket-rates -keyalg RSA -keysize 3072 -validity 10000
```

In **Settings → Secrets and variables → Actions**, set `POCKET_RATES_KEYSTORE_BASE64` to the base64-encoded contents of the keystore and `POCKET_RATES_KEY_PASSWORD` to its password. The next build on `main` will use that key. Builds made before these secrets are configured can require uninstalling the previous build, which deletes its saved rates and settings.
