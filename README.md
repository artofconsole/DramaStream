# DramaStream Android App

A dark-mode mobile streaming browser tailored for `https://dramadizilerim1.com/` with built-in popup, new-tab, and off-domain ad redirect blocking, configurable base domain support, native search, and local watchlist storage.

## Key Features
- **Popup & New-Tab Blocking**: Blocks `window.open`, `target="_blank"` ad popups, `intent://` external app launches, and invisible clickjacking overlays while keeping same-domain episode navigation inside the app.
- **Redirect Anchor & Media Compatibility**: Anchors main-frame browsing to the active base domain and filters known ad/tracker subresources while allowing embedded video players and HLS/MP4 media streams (`onShowCustomView` fullscreen + landscape support).
- **Configurable Base Domain**: Edit, normalize (`https://` auto-added, trailing slashes trimmed), validate, save, or reset the active domain anytime from **Settings**.
- **Watchlist & Search**: Save series or episodes locally in Room (`Watchlist`) and search directly inside the active domain (`Search`).

## Building & Installing the Debug APK
1. From the project root, build the debug APK:
   ```bash
   gradle :app:assembleDebug
   ```
2. Locate the generated APK at:
   ```text
   app/build/outputs/apk/debug/app-debug.apk
   ```
3. Transfer `app-debug.apk` to your Android phone (or install via USB debugging with `adb install -r app/build/outputs/apk/debug/app-debug.apk`) and allow installation from your file manager/browser if prompted.

## Testing Checklist on Device
1. **Popup Blocking**: Open any series/episode and tap a video player; verify popups/new tabs are blocked and logged in the green **Shield** badge on the top bar.
2. **Domain Switching**: Go to **Settings -> Base Website Domain**, enter a domain (e.g., `dramadizilerim2.com/`), confirm the normalized preview (`https://dramadizilerim2.com`), tap **Save & Load**, and verify Home/Search/redirect rules immediately anchor to the updated domain. Tap **Reset Default** to return to `https://dramadizilerim1.com`.
3. **Fullscreen Playback**: Start an episode and tap the player's fullscreen button to verify landscape playback and clean Android Back exit.
