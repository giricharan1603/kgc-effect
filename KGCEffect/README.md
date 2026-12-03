# KGC Effect — launcher + widgets + Control Center, Notification Center & floating panel

Android launcher with an original, from-scratch Liquid Glass renderer. No third-party glass library.

## Open it
1. Android Studio (Ladybug or newer), JDK 17, Android SDK 35.
2. File > Open > this folder. Let Gradle sync (needs internet once, to download dependencies).
3. Run `app` on a device. Press Home and choose KGC Effect.
4. Unit tests: `./gradlew :core-glass-shader:test :feature-launcher:testDebugUnitTest :feature-notifications:testDebugUnitTest :feature-controlcenter:testDebugUnitTest`

## Modules
| Module | What it holds |
|---|---|
| `core-glass-shader` | AGSL refraction shader (`GlassShaderSource`), 3 render tiers, `GlassSurface`, readability engine, shader crash-loop guard, shader budget, wallpaper backdrop + blur |
| `core-storage` | DataStore settings, Room layout DB (home items, dock, folders, hidden apps) |
| `feature-widgets` | Glass Clock, Battery, Media player and Quick shortcuts widgets |
| `feature-controlcenter` | Glass Control Center (connectivity, media, torch, Focus, rotation, brightness/volume sliders, shortcuts) |
| `feature-notifications` | The app's single notification-access service, in-memory hub, privacy policy, glass Notification Center |
| `feature-overlay` | Opt-in floating panel: foreground service, edge handle, overlay window with blur-behind |
| `feature-launcher` | LauncherApps app list, ViewModel, home pager, dock, search pill, glass drawer, A-Z scroller, long-press menu, folder view |
| `app` | Activity (HOME category), onboarding, Glass Studio settings, wallpaper source, manifest |

## How the glass works
- Tier is chosen per surface: **Liquid** (API 33+, AGSL) -> **Frosted** (API 28+, pre-blurred wallpaper + tint + hairline) -> **Flat** (Reduce Transparency).
- Large panels (dock, search pill, drawer, menus) can use the shader, capped at 8 at once. Small icon tiles always use the cheap frosted path.
- Shader: rounded-rect distance field bends the sampled wallpaper near the rim (lens), optional R/G/B dispersion (High tier), blur mix, tint, readability scrim, rim highlight and directional specular.
- Readability: average backdrop colour -> light/dark ink, plus a scrim only if needed to reach 5.5:1 (above WCAG AA 4.5:1). Ink has hysteresis so it doesn't flicker.
- Crash-loop guard: shader compile errors are caught; a native GPU crash is detected on the next start (2 strikes disables the shader). Settings has a re-enable button.

## Phase 2 additions
- **Widgets** live on the home grid like icons. A fresh install seeds a 2x2 Clock and 2x2 Battery on page 1. Long-press empty home space to add Clock, Battery, Media player or Quick shortcuts; long-press a widget to remove it.
- **Media widget** needs Android's "Notification access" for KGC Effect. The widget explains this first and opens the system screen; you can turn it off there at any time. It uses the same notification-access service as Notification Center (`KgcNotificationService`); the widget itself reads only the current media session (title, artist, art, play state), in RAM.
- **Tilt lighting**: the glass highlight follows the accelerometer. Runs only while the app is visible and only if Motion is on, and is skipped in battery saver, "remove animations", the Battery-saver tier and Reduce Transparency.
- **Adaptive contrast**: every widget is a glass surface, so it uses the Phase 1 readability engine. The media card is tinted by the album art's average colour.
- Clock/battery listeners are lifecycle-bound (register on start, release on stop), so there is no background polling.
- Database moved to v2 with destructive migration: on first run after updating, your home layout is re-seeded. Replace with a real Migration before shipping to users.

## Control Center, Notification Center & floating panel
- **Inside the launcher:** pull down from the top third of the home screen. Right half = Control Center, left half = Notification Center. Swipe up, tap outside or press Back to close. The very top edge still opens Android's own panel; no app can replace it, the lock screen, or the system quick settings.
- **Over other apps (opt-in):** Glass Studio > "Floating panel over other apps". A small handle appears on the right edge; swipe it inward (or tap) for a two-tab panel (Control Center / Notifications). It uses Android's "Display over other apps" permission and a foreground service with a visible notification (turn it off from Studio or that notification). The panel window uses real blur-behind on Android 12+ when the device allows window blur; otherwise it is translucent dark glass.
- **What Control Center can really do:** torch, volume and media work fully. Brightness and rotation lock need the "Modify system settings" special permission (the slider asks). Focus needs "Do Not Disturb access". Wi-Fi, Bluetooth, mobile data and airplane mode cannot be toggled by apps on Android 10+: tiles show Wi-Fi/Bluetooth/airplane state and open Android's settings panel.
- **Notification Center** shows real notifications with swipe-to-dismiss, tap-to-open, up to two action buttons and per-app mute. It cannot hide the system shade, so dismissing in one dismisses in both. Ongoing, group-summary and own-app notifications are not shown. While the phone is locked, text is hidden (and "secret" notifications are not shown at all).
- **Privacy change:** Notification Center needs Android's Notification access, which can technically see every notification. The code copies title/text into memory only to display them: nothing is saved, logged or sent (no INTERNET permission). Onboarding/Play listing must say this honestly. This is the same single permission that powers the Media widget.
- Because dismissing/reading notifications is sensitive, Google Play reviews NotificationListenerService, SYSTEM_ALERT_WINDOW, WRITE_SETTINGS and the special-use foreground service. Declare each in Play Console with its purpose and record a short demo video.

## Home screen editing
- **Move:** press and hold an icon, folder or widget until it lifts, drag it, and let go. Drop on an empty cell to move it; drop an icon on the dock to pin it there (up to 5).
- **Folders:** drop one app on another to make a folder; drop an app on a folder to add it. Tap a folder to open it, tap its name to rename it, long-press an app inside to move it back to the home screen. Long-press and release a folder for "Break up folder".
- **Pages:** tap + next to the page dots, use "Add page" in the long-press menu on empty space, or hold an item at the right screen edge to flip pages (past the last page it makes a new one). "Delete this empty page" removes a page with nothing on it.
- **Resize widgets:** long-press (without moving) a widget > "Resize widget". The + / - buttons only enable when the size fits and doesn't overlap another item.
- Press and release without moving still opens the old long-press menu.
- Pull-down panels in the launcher now have a Notifications / Control Center switch at the top.
- Floating panel also has a pull-down strip along the very top edge of other apps (left = Notifications, right = Control Center). It can be turned off in Glass Studio. It takes the top ~18dp of other apps; Android's own shade is still reachable by pulling from lower on the status bar.
- Wi-Fi, Mobile data and Airplane tiles open Android's small popup sheets instead of full Settings.

## Known limits of Phase 1 (be aware)
- **Not compiled or run yet.** This was written without an Android SDK available. Expect a few compile fixes on first sync. Nothing has been tested on a device, and the AGSL shader has never been run on a GPU.
- **Not built yet:** resizing by dragging a corner (use the Resize dialog), drag-out of a folder directly, third-party widget hosting, local JSON backup and restore, choosing the overlay handle side/position, Play Store submission prep.
- The glass samples the **wallpaper only**, not other UI behind a panel.
- Glass panels must be moved with `Modifier.offset`, not `graphicsLayer`, or the shader samples the wrong spot (see `HomeScreen` drawer).
- **System wallpaper:** Android may refuse to let an app read it without extra permissions. The app doesn't request any; it falls back to a wallpaper you pick in Glass Studio (stored privately), then to a built-in one. Check what your device does.
- Spec says "Android 13 through Android 17": verify real API levels. `targetSdk` is 35; check Google Play's current requirement before publishing.
- Name "KGC Effect" and the app icon are placeholders. Avoid Apple/vivo trademarks ("Liquid Glass", "OriginOS") in the store listing.

## Privacy (as built)
- Core manifest: `QUERY_ALL_PACKAGES`, `VIBRATE`. Opt-in features add (merged from module manifests): notification-access service, `WRITE_SETTINGS`, `ACCESS_WIFI_STATE`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE`. Still no INTERNET and no accessibility service.
- Each opt-in permission is requested only when you use the feature that needs it, with a plain-English explanation first.
- If you want to avoid the Play review risk of the notification listener, remove `:feature-notifications` (Notification Center and media controls go away).
- Cloud backup and device transfer are disabled; `allowBackup=false`.
- No logging of apps or usage; wallpaper pixels live in RAM (only an image you choose yourself is saved, privately).
- Play Console: declare QUERY_ALL_PACKAGES with the "default launcher" justification.
