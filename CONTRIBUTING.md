# Contributing to AUVÉL

Thanks for your interest in AUVÉL (Beyond the Sound).

## Before you start

- AUVÉL is a modified version of
  [BitChord](https://github.com/kushagrasinghx/BitChord), licensed under
  GPLv3. Contributions are accepted under the same license; see
  [LICENSE](LICENSE). Keep existing copyright notices in source files.
- For bugs, open an issue with your phone model, Android/HyperOS
  version, which build you installed (`AUVEL.apk` or
  `AUVEL-HyperOS.apk`), the app version, and steps to reproduce.
  The in-app diagnostic log export (Settings) helps a lot.
- For features, open an issue first so we can agree on the approach
  before you spend time on code.

## Building

You need JDK 17 and the Android SDK (platform 37) or Android Studio.

```sh
sh tools/fetch-assets.sh
sh gradlew :app:assembleProdOptimized
```

The HyperOS variant builds with
`sh gradlew :app:assembleHyperosOptimized`.

## Pull requests

- Keep changes focused: one fix or feature per pull request.
- Match the existing code style and naming in the file you touch.
- Do not commit keystores, passwords, API keys, `local.properties`,
  or built APKs — they are gitignored for a reason.
- Say how you tested the change (device/emulator, build variant).
