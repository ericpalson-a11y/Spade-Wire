# Spade & Wire in the browser

This builds the Android app's own game and screen code for the browser, using Compose
Multiplatform and WebAssembly. A change to the rules, AI or screens in `app/` reaches both versions.

Run these from the repository root:

- Play it locally: `./gradlew -p web wasmJsBrowserDevelopmentRun`
- Build the site: `./gradlew -p web wasmJsBrowserDistribution`, which writes to `web/build/dist/wasmJs/productionExecutable`

`.github/workflows/web-pages.yml` publishes the site to GitHub Pages on every push to `main`.
The repository's Pages source must be set to **GitHub Actions** (Settings > Pages).

## How the code is shared

`web/build.gradle.kts` compiles `app/src/main/java` directly, except for a short list of files that
use Android or Firebase. Shared code must not import `android.*`, `java.*` or Firebase. Put anything
platform-specific behind a function in `com.example.platform`, which has two versions to keep in step:

- `app/src/main/java/com/example/platform/AndroidPlatform.kt`
- `web/src/wasmJsMain/kotlin/com/example/platform/WebPlatform.kt`

When shared code starts using a new drawable or string, add it to `web/src/wasmJsMain/kotlin/com/example/R.kt`.

## Differences from Android

- Battles are saved in the browser's local storage. There is no Google sign-in or cloud sync.
- There is no update check, because reloading the page always gets the latest version.
