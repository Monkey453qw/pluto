# Pluto 1.0.0 — build notes

Pluto is a modified fork of Oriel, based on Oriel by khush2003
(<https://github.com/khush2003/oriel>). Source: <https://github.com/Monkey453qw/pluto>.
Licence: GPL-3.0 only, with the attribution terms in `NOTICE`.

## Rebrand

- App name, launcher label, Settings/About, notifications, splash, README and crash/telemetry text now say Pluto.
- Application ID and namespace: `app.pluto`; Kotlin source packages moved to `app.pluto` in `app` and `core`.
- New adaptive icon (foreground sphere, black-to-purple background, monochrome variant), legacy
  mipmaps at all densities, round icon, notification icon and in-app/about icon. Old Oriel icon
  and splash resources removed.
- Animated splash: `AnimatedVectorDrawable` for Android 12+ (`windowSplashScreenAnimatedIcon`)
  and the same sphere animation drawn in-app below Android 12 (`PlutoSplash.kt`).
- `LICENSE`, `NOTICE`, `THIRD_PARTY.md`, `TRADEMARKS.md` and attribution lines kept; `NOTICE`
  gains the Pluto fork attribution at the top; About/README credit "Based on Oriel by khush2003".
- In-app update checker now uses `Monkey453qw/pluto` releases and assets named
  `Pluto-<version>-<abi>.apk` (for example `Pluto-1.0.0-arm64-v8a.apk`), matching `Releases.kt`.

## Features

- **A. Home categories** — topic chip bar replaced by a small glass box showing the current
  category; tapping it opens a glass dropdown of all categories.
- **B. Home layout** — feed-layout button and pinch-to-change-layout removed from Home;
  `FeedLayout` is set in Settings only.
- **C. Shorts routing** — both the Shorts tab and `ShortsRoute` open the full-screen Shorts
  player (`ShortPage`) directly instead of the grid.
- **D. Tablet masonry** — tablets (by screen width, portrait and landscape) get an irregular
  masonry mixing wide videos, tall Shorts tiles, text/image posts and full-width section
  headers; feed is chunked into lazy items so paging, prefetch and refresh stay intact. Phone
  layout is unchanged.
- **E. Player buttons** — Settings → Player buttons: separate portrait and fullscreen lists;
  add, remove, reorder and replace buttons (speed, quality, captions, loop, PiP, audio-only,
  lock, chapters, copy link, settings).
- **F. Time label** — tap toggles time spent / time remaining; total duration stays fixed.
- **G. Hold speed** — slider 1.25x–4x (0.25 steps) replaces the fixed 2x hold speed.
- **H. Speed dial** — speed list extended to 4x (includes 3.5x); default-speed choice uses the
  same list.
- **I. Default and last speed** — default playback speed setting; the last user-chosen speed
  is remembered across sessions and used for the next video until the default is changed.
- **J. Seek anywhere** — horizontal drag on the video surface seeks (preview while dragging).
- **K. Fullscreen gestures** — vertical drag on the left side changes window brightness, on the
  right side changes volume; fullscreen only; the centre strip keeps pull-to-exit.
- **L. Shorts background** — new "Shorts keep playing in background" switch; when off (or when
  global background play is off), Shorts pause when the app leaves the foreground.
- **M. Fullscreen seekbar** — thicker track and larger thumb in fullscreen.
- **N. Copy link at time** — optional player control/action and Settings switch ("Copy link
  with timestamp"), off by default; copies `https://youtu.be/<id>?t=<seconds>`.
- **O. Chapters & Ask** — player panel uses YouTube chapters when present, else timestamps
  parsed from the description, else topic sections built from the YouTube transcript with
  simple keyword titles; works with captions off, no external key, every row seeks on tap.

Out of scope and not started: watch screen layout revamp.

## Build

- Toolchain: JDK 17, Android SDK platform 37.1 / build-tools 37.0.0, Gradle wrapper.
- Command: `./gradlew :app:assembleRelease` (per-ABI split APKs).
- Output (arm64-v8a): `app/build/outputs/apk/release/app-arm64-v8a-release.apk`
  (5.9 MB, versionName 1.0.0, versionCode 27, minSdk 26, targetSdk 36, label Pluto,
  package `app.pluto`, signed V2).
- SHA-256: `b36cea30c9efe9d561b146e2be00c38f32bbf6c84f179ccb3f20d04a62250aec`.
- Release signing uses a locally generated keystore (outside the repo, referenced by the
  git-ignored `keystore.properties`); replace it with Vishesh's own release key before
  publishing future updates, or keep this key safe for update continuity.

## Left / notes

- `scripts/check-guardrails.sh` flags commits that do not use GitHub noreply addresses; this
  fork commits as `Monkey453qw <visheshjha746@gmail.com>` as requested. All other guardrails pass.
- Actual upstream minSdk is 26 (the brief said 29); left at 26.
- `BUILD_NOTES.md` test status: see below.
