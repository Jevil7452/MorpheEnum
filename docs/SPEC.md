# MorpheEnum — functional spec

## Goal

Let a Morphe user add, in one sitting, every community patch source that has patches for an app they have
installed, instead of searching morphe-patches.software app by app.

## Flow

### 1. Scan (home screen)

- Button **Scan installed apps**, and a switch **Include system apps** (off by default).
- Enumerate packages with `PackageManager.getInstalledApplications(...)`.
  - "User app" = `ApplicationInfo.FLAG_SYSTEM` not set. Updated system apps
    (`FLAG_UPDATED_SYSTEM_APP`) count as system apps.
  - Keep: package name, label, icon (load lazily in the list, not during the scan).
- Needs `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" />` to see all packages
  on Android 11+. The app is for the owner's personal device only, so Play Store policy for this
  permission does not apply.
- Show a progress indicator and the count of apps found.

### 2. Look up patches

- Download `catalog.json` once per scan (see CATALOG.md). Show progress; on failure show an error with
  **Retry**.
- For each installed package, collect bundles whose `targetApps` contains the package name.
- The per-app "search" the original idea describes is done locally against the catalog — one request
  instead of one per app. Same result, no rate limiting, works for hundreds of apps.
- Universal bundles (empty `targetApps`) are excluded by default. A later setting may include them.

### 3. Review

- List the matched repos, de-duplicated by `deepLink`. Each row: repo (`owner/repo`), source host
  (GitHub / GitLab / Codeberg), patch count, stars, and the installed apps it patches.
- Optional secondary grouping: by installed app ("Instagram — 21 sources").
- Every repo has a checkbox, all checked by default; **Select all / none**.
- Empty state: "No patch sources found for your apps."
- Show Morphe's own warning near the action button: only add sources from authors you trust; patch
  sources can modify apps.

### 4. Add to Morphe

- **Add N sources to Morphe** starts a queue.
- For each repo: `ACTION_VIEW` + `CATEGORY_BROWSABLE` on `bundle.deepLink`, with
  `setPackage("app.morphe.manager")` so it opens Morphe Manager directly. If that throws
  `ActivityNotFoundException`, retry without the package (opens the web page in the browser).
  Example: `https://morphe.software/add-source?github=SysAdminDoc/HushGram`.
- One at a time. After launching one, wait until MorpheEnum is resumed (`Lifecycle.Event.ON_RESUME`)
  before offering the next. The screen shows "3 of 12 — next: owner/repo" with **Add next**, **Skip**
  and **Stop**. An **Auto-continue on return** switch launches the next one on resume without a tap.
- Track per-repo status: pending / opened / skipped. Persist the queue (DataStore or a small JSON file)
  so a process death mid-queue resumes where it stopped.
- If no activity handles the URL (`ActivityNotFoundException`), show an error and stop the queue.
- MorpheEnum cannot know whether Morphe actually accepted a source; "opened" is the most it can record.

## Already-added sources

Sources that are already added are hidden from the review list by default. **Show N already added**
lists them again, marked "Added" and unticked.

- **MorpheEnum's history** (`filesDir/added_sources.json`): every source opened in Morphe is recorded
  by key (`SourceKeys`, e.g. `github:owner/repo`). "Opened" is not "accepted": a source cancelled in
  Morphe still counts. The home screen shows the count and a **Forget** button.
- **Morphe's own list, with root** (setting, off by default): Morphe Manager keeps sources in a Room
  database under `/data/data/app.morphe.manager/databases/`, table `patch_bundles`
  (`source` TEXT, `removed` INTEGER). `MorpheSourcesReader` copies each database file (plus `-wal` /
  `-shm`) out with `su -c cat` into MorpheEnum's cache, opens the copy, and reads
  `SELECT source FROM patch_bundles WHERE removed = 0`. Morphe's files are never written.
- When the root read succeeds, Morphe's list alone decides "already added" (it knows about cancelled and
  deleted sources). When it fails (no root grant, no database), the history is used and the review screen
  says why.
- `SourceKeys.fromMorpheSource` accepts github.com / api.github.com / raw.githubusercontent.com,
  gitlab.com (incl. `api/v4/projects/<encoded>`), codeberg.org (incl. `api/v1/repos`) and add-source links.
- Confirmed on the owner's device (Morphe Manager 2.11.0-dev.6, 2026-12-08): the database file is
  `databases/manager` (+ `-wal`, `-shm`), and GitHub sources are stored as
  `https://raw.githubusercontent.com/<owner>/<repo>/main/patches-bundle.json`. The reader logs the raw
  values and any root errors under logcat tag `MorpheSources`.
- Root runs as `su --mount-master -c` (falls back to `su -c`): in the app's own mount namespace,
  Android's app-data isolation hides `/data/data/app.morphe.manager`.
- KernelSU: MorpheEnum's App Profile needs at least `CAP_DAC_READ_SEARCH`. With all capabilities dropped,
  root gets "Permission denied" on Morphe's folder; the app reports this as `RootProblem.PERMISSION_DENIED`.

## Settings (small, can live on the home screen)

- Include system apps (default off).
- Auto-continue on return (default off).
- Read Morphe's sources with root (default off).

## App data in the file manager

`AppDataDocumentsProvider` (a `DocumentsProvider`, authority `<applicationId>.documents`) adds a
**MorpheEnum** location to the system file manager (DocumentsUI / Files) showing the app's data folder
(`Context.dataDir`: `files/`, `cache/`, `shared_prefs/`, ...). Files can be opened, edited, created,
renamed, moved and deleted there, e.g. to back up or edit `files/added_sources.json`.

- Document IDs are paths relative to the data folder with a leading `/` (`/files/add_queue.json`);
  `DocumentPaths` resolves them and refuses anything outside the folder (`..`, outward symlinks).
- The provider is guarded by `MANAGE_DOCUMENTS`, so only the system file picker talks to it; other apps
  get a file only when the user picks it for them.
- Edits made while MorpheEnum is running are picked up the next time it reads the file (next scan).

## How the add-source link reaches Morphe (confirmed 2026-12-08)

A plain `ACTION_VIEW` on `https://morphe.software/add-source?...` opens the browser: Morphe's link is not
a verified App Link. The web page then redirects to
`intent://morphe.software/add-source?github=owner%2Frepo#Intent;scheme=https;package=app.morphe.manager;...`,
i.e. the same https URL aimed at package `app.morphe.manager`. MorpheEnum sends that intent itself.

## Out of scope for v1

- Patching, downloading APKs, or talking to Morphe in any way other than the `add-source` link.
- Background/periodic scans.

## Open questions

- **Universal bundles.** Should they be offered at all, or only behind a setting?
