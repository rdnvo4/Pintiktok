# Pintiktok Web Pin – Android WebView foundation
Version: 1.0.0 (Android app version 7.0)

## UX and architecture
- Native Android shell with two tabs: Control and TikTok LIVE.
- Control tab loads local responsive HTML/CSS/JS from `app/src/main/assets/pintiktok/`.
- LIVE tab loads a user-entered HTTPS TikTok URL inside Android WebView.
- Settings are stored locally in WebView localStorage and can be exported as JSON.
- The existing Kotlin AccessibilityService remains in the project, but this Web Pin foundation does not yet connect its pin/unpin actions to the web dashboard.

## Important limitations
- TikTok may block or limit login/LIVE management in Android WebView. This project does not bypass those restrictions. If TikTok refuses WebView login, use an official supported TikTok app/browser workflow.
- Android WebView cookies are separate from Chrome cookies; the user may need to log in again.
- The dashboard currently manages configuration only. It does not automatically select or pin products.
- No TikTok private APIs, CAPTCHA bypass, or hidden endpoints are used.
- Before adding any automation, validate the exact supported LIVE page and accessibility/DOM information, and require product identity + state verification. Keep dry-run enabled during testing.

## Build
The existing GitHub Actions workflow builds the Android APK with JDK 17 and Android SDK 35.

## Files
- `MainActivity.kt`: native tab shell and embedded LIVE WebView.
- `assets/pintiktok/`: responsive mobile web dashboard.
- `shared/`: canonical shared configuration model.
- `supabase/`: database/RLS starter from cross-platform foundation.
- `pc/`: Electron shell (configuration UI foundation only).

## v1.0.3 update
- Default embedded page changed to TikTok Shop LIVE Manager (`https://shop.tiktok.com/streamer/welcome`).
- Added Start/Stop controls for a local dry-run session.
- Start does not yet automate pin/unpin; actual TikTok interaction is intentionally disabled until product recognition and pre/post state verification are implemented and tested.

## v1.0.4 Smart Monitor
- Added WebView main-frame error and HTTP error diagnostics.
- Handles WebView renderer termination (`onRenderProcessGone`) by replacing the renderer view and allowing manual reload.
- Added low-memory diagnostics and cache cleanup.
- Added a diagnostic report share action with Android/WebView version, device model, memory snapshot, last URL and recent app events.
- Added an external-browser fallback button for TikTok LIVE Manager.
- This version does not provide continuous ChatGPT observation. Share the exported report or use ChatGPT screen sharing where supported.
- Renderer recovery is best-effort; repeated crashes may be caused by WebView/TikTok compatibility or device memory and cannot be guaranteed fixed by app code.
