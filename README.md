# MorpheEnum

An Android app that finds [Morphe](https://morphe.software) patch sources for the apps installed on your
device and adds them to Morphe Manager in one sitting, instead of searching
[morphe-patches.software](https://morphe-patches.software) app by app.

## What it does

1. **Scan.** Lists the apps installed on the device (user apps by default, system apps behind a switch).
2. **Look up.** Downloads the public patch catalog (`https://morphe-patches.software/data/catalog.json`)
   once and matches it on the device against your package names. One request, no per-app searches.
3. **Review.** Shows every patch source that targets one of your apps, de-duplicated, with patch count,
   stars and the apps it covers. Untick anything you don't want.
4. **Add.** Opens each source's `add-source` link in Morphe Manager, one at a time. Confirm it in Morphe,
   come back, and MorpheEnum offers the next one (or opens it automatically if you turn that on). The
   queue survives the app being killed.

Sources you already have are hidden:

- **With root** (optional, KernelSU or Magisk): MorpheEnum reads a *copy* of Morphe Manager's source list
  from its database. Morphe's files are never modified.
- **Without root:** MorpheEnum remembers the sources it opened before. You can clear that history from
  the home screen.

> Only add sources from authors you trust. Patch sources can modify your apps.

## Requirements

- Android 12 (API 31) or newer. Colors follow your wallpaper (Material You).
- [Morphe Manager](https://morphe.software) installed (`app.morphe.manager`). Without it, the links open
  in the browser instead.
- Root is optional. On KernelSU, MorpheEnum's App Profile needs at least the `CAP_DAC_READ_SEARCH`
  capability, otherwise root can't read Morphe's folder.

## Privacy

The list of installed apps never leaves the device. The only network request is the download of the
public catalog. No analytics, no crash reporting, no accounts.

The app asks for `QUERY_ALL_PACKAGES` so it can see every installed app. It is meant to be sideloaded,
not published on the Play Store.

## Building

Requires JDK 21 (Android Studio's bundled JDK works).

```sh
./gradlew assembleDebug        # build
./gradlew installDebug         # build and install on a connected device
./gradlew testDebugUnitTest    # unit tests (catalog matching, source keys)
```

## How it works

- [docs/SPEC.md](docs/SPEC.md): the flow screen by screen, and how already-added sources are detected.
- [docs/CATALOG.md](docs/CATALOG.md): the `catalog.json` format and the matching rules.
- [docs/DESIGN.md](docs/DESIGN.md): Material 2 components colored with a Material 3 Expressive scheme.

Built with Kotlin and Jetpack Compose.

MorpheEnum is an unofficial tool and is not affiliated with Morphe.
