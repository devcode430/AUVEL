# AUVÉL features

Everything AUVÉL does, in one place. Most of it can be turned on or off
in the settings menu; the defaults are chosen to feel right out of the
box.

## Two builds

- **AUVÉL** (`AUVEL.apk`) — for all Android phones.
- **AUVÉL for HyperOS** (`AUVEL-HyperOS.apk`) — only for Xiaomi / POCO /
  Redmi phones running HyperOS. Completely tuned for HyperOS:
  background playback survival, Hyper Island badge, maximum refresh
  rate, and scrolling behaviour. On a non-HyperOS phone it shows an
  "incompatible device" screen instead of running, so the tuned build
  is never used where it does not belong.

Features and menus are the same in both builds; only the tuning differs.
The builds use different package names, so they install side by side.

## Player

- Full artwork hero player, with the cover-art colours blurred down
  through the whole player background.
- Pure black main screen; optional OLED-black player.
- Animated cover art (Canvas) from Apple, Tidal, community sources, and
  optionally Spotify with your own setup.
- Convert to video: switch a song to its music video and back.
- Gyroscope page-fold: tilt the phone and the screen edge folds with a
  thin blur, like turning a book page, with a light glow on the poster.
  Flat and calm when the phone is still; sensor rests during drags.
- Blend transition between songs with a soft crossfade dissolve.
- Queue with drag reorder, radio from any song, sleep timer with fade,
  mood queue, and listening stats.
- Best Part: jump to the most replayed part of a song.
- Karaoke vocal removal on device (in Core Settings), tuned to run on
  mid-range phones.

## Screensaver

Playback Mode → Screensaver, designed after Apple Music:

- Landscape stage: animated poster or music video on one side, synced
  lyrics on the other, artwork colours bleeding into the lyrics with no
  hard boundary. The background blur matches the player exactly.
- Five lyric lines normally, seven when you tap the lyrics to enlarge
  them; the current line is focused, neighbours softly blurred.
- Word-by-word highlighting with a smooth spring scroll; long lines
  wrap and stay wrapped, nothing is cut off.
- Emphasis glow: only the main, meaning-carrying words of a line glow
  softly in a matching colour — sky blue, fire orange, neon violet —
  never every word, never overdone.
- Gestures: tap the poster to enlarge it to a 4:3 video area (lyrics
  stay visible), tap the lyrics to enlarge them, tap the gap to
  pause/play, slide in the gap for volume, swipe the poster
  right-to-left for next and left-to-right for previous.
- Song name and artist under the poster. No buttons, no timeline, no
  clutter.

## Lyrics

- Synced lyrics with line and word timing, searched across several
  providers in parallel; the best timing wins.
- Translations, romanisation where available, and a per-song cache so
  repeats open instantly.

## Library and content

- Search, home, charts, radio, playlists, downloads for offline
  listening, local files, and history.
- Spotify library and playlist import; songs are matched and played
  from the music sources, Spotify audio itself is not streamed.
- Listen Together rooms, Discord Rich Presence, Last.fm and
  ListenBrainz scrobbling.
- Indian music and study-content helpers in the Content tab.

## Settings

Two menus, kept separate on purpose:

- **AUVÉL settings** — Playback, Content, Appearance, Performance,
  Local, Storage, Backup, and Misc tabs, with groups for sound,
  gestures, earbuds, queue, sleep/study, glass and glow, player looks,
  themes, widgets, modes, battery/heat, connected tools, and stats.
  Every setting has a small explanation line under it.
- **Core Settings** — the full underlying settings list.

Extras worth knowing:

- Performance tiers (Everlasting / Balanced / Beast) tuned for smooth
  2–3 hour listening sessions on mid-range hardware.
- A hidden menu (triple-tap "Beyond the Sound" in Settings, or flip the
  phone left-right twice) with Beast lock, glass overdrive, nerd stats
  overlay, mood queue, sleep fade, listening stats, and an app health
  report. It stays open while you change things; close it when done.
- Connected tools: export and import your configuration as a file, and
  export daily or 7-day diagnostic logs. Everything is local and
  file-based — nothing is uploaded anywhere.
- Onboarding with a nickname, a short startup animation, and six home
  screen widgets (Now Playing in three sizes, Poster, Lyrics, Logo).

## Updates

AUVÉL checks its own GitHub releases
(`github.com/devcode430/AUVEL`) and offers the new version in the app,
downloading the build that matches your variant — HyperOS users get the
HyperOS build, everyone else the normal build — so updates always
install cleanly over the previous version.

## Funds

AUVÉL is free. If it made your day a little better, the Funds section
in Settings (and in the README) has a UPI ID and QR code for a small
contribution. Thank you.

## Credit

AUVÉL is a modified version of
[BitChord](https://github.com/kushagrasinghx/BitChord), also licensed
under GPLv3. See [LICENSE](LICENSE).
