# Launcher

A calm home screen for GrapheneOS: a few favorites, a list of all apps, and a
strip of letters under the thumb. No account, no server, no internet
permission.

![Home page, sliding along the letters, and the home page in dark mode](docs/screenshots.png)

## Use

| | |
| --- | --- |
| Slide along the letters | The apps of each letter appear beside the thumb. Lift it and tap one. |
| Search apps | Finds names from their start, from any word, and without accents. The arrow key opens the first match. |
| Hold an app | Add it to favorites, move or remove it there, hide it, open its app info, or uninstall it. |
| Private Space | At the end of the list. Tap to unlock or lock. While it is locked, its apps are not shown; they never appear in search or favorites. |
| Launcher settings | At the end of the list, or hold an empty spot on the home page: hidden apps and the choice of home app. |

English and German, light and dark, large text and screen readers.

Not included: widgets, notification previews, icon packs and gestures of its
own. The recent apps screen always belongs to the system launcher.

## Requirements

Android 17, the version GrapheneOS is based on. Other phones with Android 17
should work but are not tested.

## Go back to the system launcher

Settings > Apps > Default apps > Home app. Settings also opens from the gear
in the quick settings: swipe down twice from the top of the screen. This works
even if this launcher does not.

## Privacy

- **No internet:** the app does not ask for Android's `INTERNET` permission, so
  Android blocks every connection. App info > Permissions shows this, and
  [`scripts/check-apk.sh`](scripts/check-apk.sh) checks each build.
- **Two permissions:** `ACCESS_HIDDEN_PROFILES` to show Private Space and
  `REQUEST_DELETE_PACKAGES` to open the system's uninstall dialog.
- **Stored on the phone:** favorites and hidden apps, nothing else. They can
  move to a new phone, but are left out of cloud backups.
- No analytics, no crash reports, no third-party code except Kotlin's standard
  library, and no native code.

## Build

Needs JDK 21 and the Android SDK (`ANDROID_HOME`).

```bash
./gradlew assembleDebug                     # app/build/outputs/apk/debug
./gradlew testDebugUnitTest lintDebug
```

The debug build installs beside a release as `io.github.meldgrove.launcher.debug`.
For a signed release, set `LAUNCHER_KEYSTORE`, `LAUNCHER_KEYSTORE_PASSWORD` and
`LAUNCHER_KEY_ALIAS`, then run `./gradlew assembleRelease`.

Why the app is built this way: [docs/decisions.md](docs/decisions.md).

## License

Copyright 2026 Meldgrove

Licensed under the [Apache License 2.0](LICENSE).
