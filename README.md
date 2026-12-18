# Waleed's extension

A Mihon extension (KeiSource, Keiyoushi extensions-lib), currently with one source, **MangaBaka Browse**, that browses and filters
[MangaBaka](https://mangabaka.org) by genre and by typed tag names. MangaBaka is a metadata
database, so entries have **no chapters**: use it to discover series, then find
them in your other sources.

This repo is a trimmed fork of `keiyoushi/extensions-source`. All other
extensions and the multisrc themes were removed; `core`, `compiler`, `stub`,
`lint-rules`, `lib` and `gradle/build-logic` are kept because the build needs them.

## Build

Requires the Android SDK (Android Studio sets it up); Gradle downloads the JDK it needs.

```
./gradlew :src:all:mangabaka:assembleDebug
```

The APK is written to `src/all/mangabaka/build/outputs/apk/debug/`.
On first run Gradle also downloads the JDK toolchain it asks for.

## Installing next to the official extensions

The package name is `eu.kanade.tachiyomi.extension.all.mangabakabrowse` (set with
`pkgName` in `src/all/mangabaka/build.gradle.kts`) and the source is named
"MangaBaka Browse", so neither the package nor the source id clashes with
Keiyoushi's extensions. The APK is debug-signed, so Mihon lists it as untrusted:
open Browse > Extensions, tap it, and trust it. Always build updates on the same
machine, or Android refuses to update because the debug key differs.

## Data licence

MangaBaka's data is CC BY-NC-SA 4.0 (non-commercial, attribution required), and
covers and descriptions it aggregates stay under their providers' terms. Every
entry's description links back to MangaBaka.

## Tags and rate limits

- Genres are toggles. Every other tag is typed into "Include tags" / "Exclude tags", comma separated.
  Names are matched case-insensitively. A unique partial name works; an unclear one shows up to five suggestions.
- MangaBaka allows 30 searches and 120 other requests per minute per IP. Only API calls are throttled
  (cover images are not), and a 429 is retried once after the `Retry-After` wait.

## Publishing updates (extension repo)

Pushing to `main` builds a signed release and publishes a repo that Mihon can add as an
extension repo, so updates arrive like any other extension, without reinstalling APKs.
The repo must be **public** on GitHub.

One-time setup:

1. Create a signing key and keep a backup of it. If you lose it you have to uninstall and reinstall:
   ```
   keytool -genkeypair -v -keystore signingkey.jks -alias mangabaka -keyalg RSA -keysize 2048 -validity 36500
   ```
   Use the same password for the keystore and the key.
2. Encode it: `base64 -w0 signingkey.jks` (macOS: `base64 -i signingkey.jks`).
3. In the GitHub repo go to Settings > Secrets and variables > Actions and add these secrets:
   `SIGNING_KEY` (the base64 text), `ALIAS` (`mangabaka`), `KEY_STORE_PASSWORD`, `KEY_PASSWORD`.
4. Push to `main`. The *Publish extension repo* action builds the extension, attaches the APK and JAR to a
   GitHub release, and writes the index to a branch called `repo`.
5. In Mihon open More > Settings > Browse > Extension repos > Add, and use
   `https://github.com/<you>/<repo>/raw/repo/index.pb`. Uninstall the debug APK first,
   since it has a different signature, then install the extension from the repo.

To ship an update: change the code, **raise `versionCode`** in `src/all/mangabaka/build.gradle.kts`, and push.
The app shows the update after it refreshes the repo. If you forget to raise `versionCode`, the action
fails on purpose, because apps would never see the new build.

The `repo` branch and the release files are created by the action; never edit them by hand.

## Licence

Apache-2.0, see `LICENSE`. This is a derivative of
[keiyoushi/extensions-source](https://github.com/keiyoushi/extensions-source), which is Apache-2.0 too;
keep the `LICENSE` file when you publish it.
