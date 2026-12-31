<p align="center"><img src="assets/hero-brand.webp" alt="Pluto: the glowing sphere icon and the Pluto wordmark."></p>

# Pluto

Pluto is a YouTube client for Android with a liquid glass interface. It is a fork of [Oriel](https://github.com/khush2003/oriel) by [khush2003](https://github.com/khush2003), with its own name, icon, app ID and features. Pages grow out of what you tap and follow your finger, cards take their colour from their pictures, and videos and Shorts load ahead so they open quickly. It is for watching videos, not music, and it works signed out: signing in is optional and brings in your own home feed, subscriptions, playlists, likes and history.

**Pluto 1.5.2** adds an optional bring-your-own-key AI assistant, online translation for comments and community posts, post actions, a YouTube-style Home layout, Watch together rooms, a Shorts-on-Home switch, background audio, history delete with undo and 7 new languages. It installs over 1.5.1 with your data kept.

**[Get the latest release](https://github.com/Monkey453qw/pluto/releases/latest)** · Android 10 or newer · Free, GPL-3.0, no ads

Pluto is not affiliated with, endorsed by or connected to YouTube or Google.

<p align="center"><img src="assets/hero-ui.webp" alt="Pluto UI: Home, Watch, Movies and Shorts on four phones."></p>

## Install

1. On your phone, open the [latest release](https://github.com/Monkey453qw/pluto/releases/latest) and download `Pluto-…-arm64-v8a.apk` (`Pluto-…-armeabi-v7a.apk` on 32-bit phones). Both are signed releases that install over older Pluto versions and keep your data.
2. Open the file, and allow your browser to install apps if Android asks.

Pluto offers newer versions itself. [Obtainium](https://github.com/ImranR98/Obtainium) works too: add `https://github.com/Monkey453qw/pluto`. To check a download first, see [Checking a release](docs/RELEASING.md#checking-a-release).

## Features

- **Player.** One video surface moves between the watch page, fullscreen and a floating picture-in-picture window, following the finger. Double-tap to seek, slide anywhere to seek, hold to speed up (1.25× to 4×), tuned fullscreen brightness and volume swipes that stay clear of the system bars and back zone, a larger fullscreen seekbar, a tap on the time label to switch between time spent and time left, a chapters/Ask panel that also works from the description or the transcript, and scrub with frame previews, chapters and SponsorBlock segments. Player buttons can be customised for portrait and fullscreen, the quality button shows the selected quality, a quality switch keeps the old quality playing from cache while the new one loads and swaps over without a stop (or shows the spinner after 5 seconds, and stays on the old quality if the new one fails), a small glass note names the quality being switched to without blocking taps, speed and quality popups open beside their buttons, the buffering spinner shows even with controls hidden, and a soft ambient glow slowly drifts with the colours on screen, wrapping the video and the side bars in landscape fullscreen (with a switch in the player settings). In phone landscape fullscreen, swipe down to leave fullscreen with an animated shrink, and swipe up for the next videos.
- **Remembered playback.** Playback speed, chosen quality, brightness and media volume carry across videos, networks and app restarts. Fullscreen keeps the screen on while a video or Short is playing, and follows the system timeout when paused or idle.
- **Background play.** Sound carries on with the screen off, from the notification, Bluetooth and Android Auto, or in Android's picture-in-picture.
- **Quality.** 144p to 2160p, including 1080p on the normal stream, picked in the player with a data saver; your last picked quality is remembered and used on any network. Auto adapts as it plays and the Auto button shows the resolution that is playing. Audio tracks (original language preferred), captions with auto-translate, speed up to 4× with a default and last-used speed, loop and a sleep timer.
- **Audio only.** Plays sound only and fetches no video in the background. Returning to video works from the cached stream.
- **Fast starts.** Playback starts sooner on fast Wi-Fi and fast mobile data, without changing the quality you picked.
- **No ad breaks.**
- **Watch page.** Description, chapters you can tap, comments with replies and sorting (signed in, you can write, like and unlike them too), the playlist panel, related videos and Autoplay.
- **AI assistant.** Off until you turn it on in Settings › Pluto, with your own provider, model and API key. Ask questions about the current video and tap its timestamps. It only answers with text and takes no actions. It reads the video's title, description and transcript; a live stream keeps its live chat instead.
- **Translation.** Translate a comment or community post online, then switch back to the original. No key, no account and no on-device model.
- **Shorts.** A vertical pager with comments, sounds and scrubbing. A hidden Shorts page stops its sound.
- **Search.** Suggestions, recent searches, voice, and all of YouTube's filters.
- **Home and Following.** YouTube's own feeds when signed in, and feeds that work signed out. Videos you've watched stay out of them. Refresh skips what you already saw and fills Home with fresh similar videos and Shorts, even after an app restart. Home layout switches between Pluto's mixed feed and YouTube's one-card rows, and Shorts on Home can be hidden, both in Settings › Appearance.
- **Channels and playlists.** Channel tabs, sorting and About; playlists you can play, shuffle and save; local playlists you can rename and reorder.
- **Library.** History you can search and pause, Watch later, likes, playlists and a notifications inbox. Changes work offline; signed in, they're mirrored to your account, and what you watch reaches your YouTube history.
- **Accounts.** A Guest and several signed-in accounts, each with its own library.
- **Phones and tablets.** Phones keep their rows, with normal-size Shorts cards; tablets get an irregular masonry grid of videos, Shorts and posts that adapts to comfortable medium card sizes in portrait and landscape.
- **Home.** A glass category box opens a list of topics, and a header switcher jumps between Pluto (YouTube) and Movies (muv.io).
- **Cache cleanup.** A long video that reaches 95% or ends leaves the cache when the app is closed or removed from recents; Shorts keep only the last five. Pressing Home keeps the cache, and a missed cleanup runs on the next launch.
- **Movies.** A bundled muv.io (Nuvio) app with its own Home, search, profiles and playback, opened from the Pluto header and closed back to Pluto with its pill. On first launch the app asks whether to use the pre-installed Movies and TV plugins; choosing No leaves them off until you turn them on in Movies addons. Choosing Yes starts with a set of addons and five provider repos on, so titles can play right away; each one can be turned off or removed, and more can be added. Links tied to a personal account or token are not included.
- **Problem reports.** Preview, share or copy the whole report with one tap.
- **Community extras.** SponsorBlock and Return YouTube Dislike; both can be turned off. Community posts can be liked, commented on and shared.
- **Appearance.** Light, dark and true black. Three styles: Liquid glass, Material You and Simple, picked once on first launch and applied after a restart. Each has its accent colours: four presets, a custom colour wheel, or colours from the wallpaper on supported phones. Material You and Simple keep flat surfaces. Liquid glass and liquid motion each have a switch, as do Reduce motion and Solid surfaces.

## What it doesn't do

- Downloads, Premium unlocking and getting around YouTube's bot checks or region locks: never ([`docs/SCOPE.md`](docs/SCOPE.md)).
- Casting, push notifications, live chat, uploading: not supported.
- Google can block sign-in inside apps at any time; Pluto works signed out.

## Building

Pluto is written in Kotlin with Jetpack Compose and Media3. JDK 17 runs Gradle, with Android SDK platform 37.1. Tests also need JDK 21, which Gradle downloads.

```sh
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/
./gradlew :app:assembleDev       # the release's optimised code under the debug package: judge smoothness on this
./gradlew :app:assembleRelease   # app/build/outputs/apk/release/, one APK per ABI and a universal one
scripts/verify.sh                # guardrails, tests, lint and a debug build, as CI runs them
```

Release APKs are unsigned without your own key; see [the signing guide](docs/RELEASING.md#signing). Setup, single tests, live tests and the phone checklist are in [`docs/QA.md`](docs/QA.md); the code map is [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Privacy

Pluto has no server. What it stores on the phone and what it sends to YouTube, SponsorBlock, Return YouTube Dislike and GitHub is listed in [`PRIVACY.md`](PRIVACY.md).

muv.io works associated with Nuvio.

## Contributing

Start with [`CONTRIBUTING.md`](CONTRIBUTING.md), then [`docs/SCOPE.md`](docs/SCOPE.md) and [`docs/DESIGN.md`](docs/DESIGN.md). AI-assisted work follows [`AGENTS.md`](AGENTS.md). Plans are in [`docs/ROADMAP.md`](docs/ROADMAP.md), and security problems go through [`SECURITY.md`](SECURITY.md).

## Licence

Oriel © 2026 [khush2003](https://github.com/khush2003). Pluto is a fork of Oriel, based on Oriel by khush2003 ([https://github.com/khush2003/oriel](https://github.com/khush2003/oriel)), and stays under the GNU GPL v3.0 only (`LICENSE`), with the additional attribution terms under the GPL's section 7 (`NOTICE`). You can use, study, change and share Pluto, including commercially, as long as you keep the source open under the same terms, keep the credit to khush2003 (in the app's About screen and in this README), and keep a modified version under its own name, icon and app ID. Oriel's name and logo belong to khush2003; see `TRADEMARKS.md`.

Oriel and Pluto use InnerTubeX (GPL-3.0), and adapt code and design from [BitChord](https://github.com/kushagrasinghx/BitChord) (GPL-3.0); those parts stay under their authors' terms. The liquid-glass backdrop is Kyant's library (Apache-2.0), and those files keep its header. `THIRD_PARTY.md` lists every source, library, font and data set with its licence; licence texts are in `LICENSES/`.

YouTube's Terms of Service don't permit access through unofficial clients. Pluto talks to the same internal APIs as YouTube's own apps and website, and it doesn't show ads. Use it at your own risk: an account you sign in with could be restricted.
