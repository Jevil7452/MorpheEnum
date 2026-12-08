# Design: Material 2 components, Material 3 Expressive colors

The app looks like a Material 2 app (shapes, elevation, top app bar, components) but its colors come from
a Material 3 Expressive color scheme.

## Libraries

- Components: `androidx.compose.material:material` (M2) — `Scaffold`, `TopAppBar`, `Button`,
  `Card`, `Checkbox`, `Switch`, `LinearProgressIndicator`, `Snackbar`, etc.
- Colors only: `androidx.compose.material3:material3` (already a dependency). Use it to *produce* a
  `ColorScheme`; do not use its components.
- Icons: `androidx.compose.material:material-icons-core` (or extended if needed).

## Color pipeline

1. Build an M3 `ColorScheme`:
   - Default (dynamic color on): `dynamicLightColorScheme(context)` /
     `dynamicDarkColorScheme(context)`. `minSdk` is 31, so no SDK version check is needed.
   - Dynamic color off (a theme toggle, or for previews): the static `ExpressiveLightColorScheme` /
     `ExpressiveDarkColorScheme` in `ui/theme/Color.kt`. material3 1.4.0 keeps
     `expressiveLightColorScheme()` internal, so the values are spelled out by hand; switch to the
     library function once a stable material3 makes it public.
2. Map it onto M2 `Colors`:

   | M2 `Colors`        | from M3 `ColorScheme`  |
   |--------------------|------------------------|
   | primary            | primary                |
   | primaryVariant     | primaryContainer       |
   | secondary          | tertiary (expressive accent) |
   | secondaryVariant   | tertiaryContainer      |
   | background         | surface                |
   | surface            | surfaceContainer       |
   | error              | error                  |
   | onPrimary          | onPrimary              |
   | onSecondary        | onTertiary             |
   | onBackground       | onSurface              |
   | onSurface          | onSurface              |
   | onError            | onError                |
   | isLight            | !darkTheme             |

   The secondary→tertiary choice is deliberate: Expressive relies on the tertiary accent for emphasis, and
   M2's `secondary` is what drives FABs, switches and checkboxes.
3. Wrap the content in M2 `MaterialTheme(colors = mapped)`, and also provide the full M3 `ColorScheme`
   through a `CompositionLocal` (`LocalExpressiveColors`) for roles M2 lacks (`secondaryContainer`,
   `surfaceContainerHigh`, `outlineVariant`, …), e.g. for status chips and card backgrounds.

The existing template theme (`ui/theme/Theme.kt`) uses M3's `MaterialTheme`; replace it with the above.

## Look

- M2 `TopAppBar` colored `primary` in light theme, `surface` in dark (standard M2 behaviour).
- Cards with M2 elevation (2–4 dp) and M2 corner radius (4 dp) — not M3's large rounded shapes.
- Typography: M2 `Typography` defaults.
- Edge-to-edge is already enabled in `MainActivity`; apply window insets to the top app bar and lists.
- Status colors for queue items (pending / opened / skipped) come from `LocalExpressiveColors`
  container roles, not hard-coded hex.
