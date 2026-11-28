# KGC Effect — Phase 1 (MVP)

Android launcher with an original, from-scratch Liquid Glass renderer. No third-party glass library.

## Open it
1. Android Studio (Ladybug or newer), JDK 17, Android SDK 35.
2. File > Open > this folder. Let Gradle sync (needs internet once, to download dependencies).
3. Run `app` on a device. Press Home and choose KGC Effect.
4. Unit tests: `./gradlew :core-glass-shader:test`

## Modules
| Module | What it holds |
|---|---|
| `core-glass-shader` | AGSL refraction shader (`GlassShaderSource`), 3 render tiers, `GlassSurface`, readability engine, shader crash-loop guard, shader budget, wallpaper backdrop + blur |
| `core-storage` | DataStore settings, Room layout DB (home items, dock, folders, hidden apps) |
| `feature-launcher` | LauncherApps app list, ViewModel, home pager, dock, search pill, glass drawer, A-Z scroller, long-press menu, folder view |
| `app` | Activity (HOME category), onboarding, Glass Studio settings, wallpaper source, manifest |

## How the glass works
- Tier is chosen per surface: **Liquid** (API 33+, AGSL) -> **Frosted** (API 28+, pre-blurred wallpaper + tint + hairline) -> **Flat** (Reduce Transparency).
- Large panels (dock, search pill, drawer, menus) can use the shader, capped at 8 at once. Small icon tiles always use the cheap frosted path.
- Shader: rounded-rect distance field bends the sampled wallpaper near the rim (lens), optional R/G/B dispersion (High tier), blur mix, tint, readability scrim, rim highlight and directional specular.
- Readability: average backdrop colour -> light/dark ink, plus a scrim only if needed to reach 5.5:1 (above WCAG AA 4.5:1). Ink has hysteresis so it doesn't flicker.
- Crash-loop guard: shader compile errors are caught; a native GPU crash is detected on the next start (2 strikes disables the shader). Settings has a re-enable button.

## Known limits of Phase 1 (be aware)
- **Not compiled or run yet.** This was written without an Android SDK available. Expect a few compile fixes on first sync. Nothing has been tested on a device, and the AGSL shader has never been run on a GPU.
- **Not built yet:** drag-and-drop / resizing of icons, creating folders from the UI (folder display and storage exist), third-party widget hosting, local JSON backup (Phase 3 in the spec), tilt lighting (Phase 2).
- The glass samples the **wallpaper only**, not other UI behind a panel.
- Glass panels must be moved with `Modifier.offset`, not `graphicsLayer`, or the shader samples the wrong spot (see `HomeScreen` drawer).
- **System wallpaper:** Android may refuse to let an app read it without extra permissions. The app doesn't request any; it falls back to a wallpaper you pick in Glass Studio (stored privately), then to a built-in one. Check what your device does.
- Spec says "Android 13 through Android 17": verify real API levels. `targetSdk` is 35; check Google Play's current requirement before publishing.
- Name "KGC Effect" and the app icon are placeholders. Avoid Apple/vivo trademarks ("Liquid Glass", "OriginOS") in the store listing.

## Privacy (as built)
- Manifest declares only `QUERY_ALL_PACKAGES` and `VIBRATE`. No INTERNET, no accessibility service, no notification listener.
- Cloud backup and device transfer are disabled; `allowBackup=false`.
- No logging of apps or usage; wallpaper pixels live in RAM (only an image you choose yourself is saved, privately).
- Play Console: declare QUERY_ALL_PACKAGES with the "default launcher" justification.
