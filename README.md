# AUVÉL

**Beyond the Sound.**

AUVÉL is a music player for Android with a clean, classy player, synced
lyrics, an Apple Music-style screensaver, animated cover art, widgets, and
a deep set of small settings so the app feels the way you want it to.

See **[FEATURES.md](FEATURES.md)** for everything the app can do.

## Download

Two builds are published with every release:

| Build | File | Who it is for |
|---|---|---|
| **AUVÉL** | `AUVEL.apk` | All Android phones |
| **AUVÉL for HyperOS** | `AUVEL-HyperOS.apk` | Xiaomi / POCO / Redmi phones running HyperOS only |

The HyperOS build is tuned end to end for HyperOS — background playback
survival, Hyper Island, refresh-rate and scrolling behaviour — and it
will not work properly on other phones, so pick the normal build if you are not
on HyperOS. The two builds use different package names
(`com.auvel.music` and `com.auvel.hyperos`), so they can be installed
side by side.

### Install

1. Download the APK for your phone from the
   [Releases](https://github.com/devcode430/AUVEL/releases) page.
2. Open the downloaded file. Android will ask you to allow installs from
   your browser or file manager — allow it for this install.
3. Tap **Install**. No account is needed to start listening.
4. On Xiaomi / POCO / Redmi, also allow **Autostart** and set battery
   usage to **No restrictions** for AUVÉL, so HyperOS does not stop
   playback in the background. The in-app background-survival checklist
   walks you through it.

Updates arrive in the app itself: AUVÉL checks this repository's
releases and offers the matching build for your variant.

## Highlights

- **Player** — full artwork hero with the cover colours blurred through
  the whole background, animated cover art (Canvas), convert-to-video,
  queue, radio, and a gyroscope page-fold tilt effect with a light
  poster glow.
- **Screensaver** — landscape, Apple Music-style: animated poster
  bleeding into synced lyrics, word-by-word highlighting, emphasis glow
  on the main words of a line, and simple gestures (tap the poster to
  enlarge it, tap the lyrics to enlarge them, tap the gap to pause,
  slide in the gap for volume, swipe the poster to skip).
- **Lyrics** — synced line and word timing from multiple providers,
  translations, and karaoke vocal removal on device.
- **Your settings, your way** — a dedicated settings menu (Playback,
  Content, Appearance, Performance, Local, Storage, Backup, Misc) next
  to Core Settings, performance tiers, themes, widgets, sleep and study
  helpers, and config/log export-import.
- **Performance first** — tuned for smooth scrolling and long listening
  sessions on mid-range hardware, with an extra HyperOS-tuned build.

## Build from source

You need JDK 17 and the Android SDK (platform 37) or Android Studio.

Binary assets (fonts, launcher icons, on-device models, native
libraries, the Gradle wrapper jar) are published as
`auvel-source-assets.zip` on the
[v1.11.9 release](https://github.com/devcode430/AUVEL/releases/tag/v1.11.9).
Fetch and unpack them first, then build:

```sh
sh tools/fetch-assets.sh
sh gradlew :app:assembleProdOptimized
```

(`sh` is used because the scripts may not keep their executable bit
in every clone; `chmod +x gradlew tools/fetch-assets.sh` also works.)

For a signed release build, copy `keystore.properties.example` to
`keystore.properties` and fill in your own key. That file is gitignored.
A local debug key can be set with `DEBUG_KEYSTORE` in `local.properties`
or the environment. The update checker reads its repository from
`UPDATE_REPO` in `local.properties` or the environment and defaults to
`devcode430/AUVEL`.

The HyperOS variant builds with `sh gradlew :app:assembleHyperosOptimized`.

## Funds

**AUVÉL is made with love, for free. If it made your day a little
better, a small support keeps it alive. Thank you.**

If you like AUVÉL and want to support it, you can send a contribution
by UPI.

UPI ID: `dharmanderupadhyay@ybl`

![UPI QR code](docs/auvel-funds-qr.svg)

The same Funds section, with the QR code, is inside the app under
Settings.

## Credit and license

AUVÉL is a modified version of
[BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh
and contributors, also licensed under GPLv3. Original copyright notices
in the source files are preserved. This project is licensed under the
GNU General Public License v3.0; see [LICENSE](LICENSE).

AUVÉL is not affiliated with YouTube, Google, or Spotify. It does not
host any music; playback uses public and user-authenticated APIs. Use
it at your own discretion and respect the terms of the services you
connect.
