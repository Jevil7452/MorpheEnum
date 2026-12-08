# MorpheEnum

Android app that finds Morphe patch sources for the apps installed on the device and adds them to the
user's Morphe installation in bulk.

Read these before writing code:

- [docs/SPEC.md](docs/SPEC.md) — what the app does, screen by screen, and the decisions already made.
- [docs/CATALOG.md](docs/CATALOG.md) — the morphe-patches.software data source (`catalog.json`) and how
  to match installed packages to patch repositories.
- [docs/DESIGN.md](docs/DESIGN.md) — Material 2 components with Material 3 Expressive colors.

## Pipeline in one paragraph

Enumerate installed packages (user apps by default; system apps behind a toggle) → download
`https://morphe-patches.software/data/catalog.json` once → for each installed package, find every bundle
whose `targetApps` contains that package name → collect those bundles' repos into a de-duplicated list →
the user reviews/deselects → for each selected repo, open its `deepLink`
(`https://morphe.software/add-source?github=owner/repo`, or `gitlab=` / `codeberg=`) with `ACTION_VIEW`
and `setPackage("app.morphe.manager")` (falling back to the browser if that fails), one at a time, waiting for the user to come back to MorpheEnum before opening the next.
Sources already added are hidden: from Morphe's own database via root when enabled, else from
MorpheEnum's history of sources it opened (SPEC.md, "Already-added sources").

## Project facts

- Single module `:app`, Kotlin, Jetpack Compose, Gradle Kotlin DSL with a version catalog
  (`gradle/libs.versions.toml`). Add dependencies there, never inline versions in `build.gradle.kts`.
- Package / namespace: `com.example.morpheenum`. AGP 9.x, Kotlin 2.2, Compose BOM 2026.02.01.
- `minSdk = 31` (Android 12, the floor for dynamic color, which the Material 3 Expressive color setup
  relies on), `targetSdk = 37`. Code may call `dynamic*ColorScheme` without an SDK check.
- Personal-use app, sideloaded on the owner's device only. `QUERY_ALL_PACKAGES` is fine; ignore Play Store
  policy concerns.
- Git repository, default branch `main`.

## Conventions

- Architecture: one `ViewModel` per screen exposing `StateFlow<UiState>`; a repository layer
  (`InstalledAppsRepository`, `CatalogRepository`) underneath; plain constructor injection, no DI framework
  unless asked.
- Coroutines for all I/O (`Dispatchers.IO`); never touch `PackageManager` or the network on the main thread.
- Networking: one HTTP client (OkHttp or `HttpURLConnection` — keep it small) + `kotlinx.serialization`
  for JSON. Parse `catalog.json` with `ignoreUnknownKeys = true`; the schema is not ours and will grow.
- UI components come from `androidx.compose.material` (Material 2), not `material3` — see DESIGN.md.
- Strings in `res/values/strings.xml`; no hard-coded user-facing text in composables.
- Matching logic (catalog → repo list) must be pure Kotlin with no Android types, so it is unit-testable
  under `app/src/test`. Add tests for it alongside any change to it.

## Build & test

```powershell
./gradlew assembleDebug
```

```powershell
./gradlew testDebugUnitTest
```

```powershell
./gradlew installDebug
```

## Do not

- Do not scrape the morphe-patches.software HTML or drive its search box; use `catalog.json`.
- Do not build `add-source` URLs by hand when the bundle already provides `deepLink`.
- Do not fire all `add-source` intents at once — Morphe needs the user to confirm each source.
- Do not write to Morphe's data directory. Root is only used to read copies of its database.
- Do not add analytics, crash reporting or any data upload. The installed-app list never leaves the device.
