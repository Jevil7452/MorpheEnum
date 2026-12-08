# morphe-patches.software data source

Observed on 2026-12-06 by inspecting the site's network traffic. The format is not a documented API and
may change — parse leniently and fail with a clear message if required fields are missing.

## Endpoint

`GET https://morphe-patches.software/data/catalog.json`

- One JSON document, about 3.4 MB, served with `cache-control: no-cache` and a weak `ETag`.
- Send `If-None-Match` with the stored ETag and cache the body on disk (`cacheDir`); a `304` reuses the
  cached copy. OkHttp's `Cache` does this automatically.
- The website's own search (`?search=`, `?app=<package>`, `?patch=` query parameters) filters this same
  file client-side. There is no server-side search endpoint, so do not call one.

## Shape (fields we use)

```jsonc
{
  "bundles": [                       // ~740 patch sources
    {
      "source": "github",            // "github" | "gitlab" | "codeberg"
      "repo": "owner/repo",
      "name": "owner",               // display name, usually the author
      "author": "owner",
      "deepLink": "https://morphe.software/add-source?github=owner/repo",
      "targetApps": ["com.instagram.android", "..."],   // package names; empty = universal bundle
      "patchCount": 2,
      "stars": 2,
      "updatedAt": 1792433996000,    // epoch millis
      "avatarUrl": "https://...",    // optional
      "repoDescription": "...",      // optional
      "patches": [ { "name": "AMOLED black theme", "default": true, "compatiblePackagesKey": 0 } ]
    }
  ],
  "store": {                         // package name -> store metadata, only for some packages
    "com.instagram.android": { "name": "Instagram", "iconUrl": "https://...", "category": "...", "installs": 0 }
  },
  "compatibilities": [ ... ],        // indexed by patches[].compatiblePackagesKey; version targets
  "featured": [ "com.twitter.android", ... ],
  "downloadsIgnored": [ ... ]
}
```

Other bundle fields seen: `changelogUrl`, `bundleIconUrl`, `appUpdates`, `appFirstSeen`, `appHotRank`,
`hotRank`, `firstSeen`, `donate`, `signingKey`, `branch`. Not needed for v1.

## Matching

```
index: Map<packageName, List<Bundle>> built from bundles[].targetApps
result: installedPackages.flatMap { index[it] }.distinctBy { it.deepLink }
```

- Package names match exactly (case-sensitive).
- Bundles with empty `targetApps` (8 at time of writing) are universal; the website groups them under
  `__universal__`. Excluded by default (SPEC.md).
- Always use `deepLink` as given. It already encodes the host (`github=`, `gitlab=`, `codeberg=`);
  building it from `repo` would break non-GitHub sources.
- Example at time of writing: `com.instagram.android` is targeted by 21 bundles.

## Testing

Keep a trimmed `catalog.json` fixture (a handful of bundles, including a GitLab, a Codeberg and a
universal one) under `app/src/test/resources/` for the matching tests. Don't commit the full 3.4 MB file.
