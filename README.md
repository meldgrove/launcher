# Meldgrove Launcher

A calm home screen for GrapheneOS: a few favorites, a list of all apps, and a
strip of letters under the thumb. No account, no server, no internet
permission.

![Home page, sliding along the letters, and the home page in dark mode](docs/screenshots.png)

## Use

| | |
| --- | --- |
| Slide along the letters | The apps of each letter appear beside the thumb. Lift it and tap one. The star at the top shows the favorites. |
| Swipe up on the home page | Opens the list of all apps. |
| Swipe down on the home page | Opens the search. It finds names from their start, from any word, and without accents. The arrow key opens the first match. |
| Pull down at the top of the list | Goes back to the home page. The back gesture works too. |
| Tap the time or the date | Opens the clock or calendar app. If the phone has several, the launcher asks once. The launcher settings can change it later, also to none. |
| Hold an app | Add it to favorites or remove it, change their order by dragging, hide it (with undo), open its app info, or uninstall it. |
| Private Space | At the end of the list. Tap to unlock or lock. While it is locked, its apps are not shown; they never appear in favorites or among other search results. If Android hides Private Space while it is locked, search for "Private Space". |
| Launcher settings | At the end of the list, through the search, or hold an empty spot on the home page: hidden apps, the clock and calendar app, export and import (with undo), and the choice of home app. |

In English, with light and dark mode, large text and screen readers.

Not included: widgets, notification previews and icon packs. The recent apps screen always belongs to the system launcher.

## Requirements

Android 17, the version GrapheneOS is based on. Other phones with Android 17
should work but are not tested.

## Install

Add `https://github.com/meldgrove/launcher` in Obtainium, an app that installs
and updates apps from GitHub releases. Before the first start, compare the
certificate in AppVerifier with this one:

```text
io.github.meldgrove.launcher
EA:95:74:D3:78:DE:E7:01:43:4D:E2:57:BB:BB:F6:A6:65:77:C8:4F:2D:46:0E:CC:22:38:3A:6B:C9:6A:28:AF
```

Open the app and tap "Set as home app".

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
- **Stored on the phone:** favorites, hidden apps, the chosen clock and
  calendar app (or none), and which of the two tips on the home page are done, nothing
  else. They can move to a new phone, but are left out of cloud backups.
  Exporting saves the favorites, hidden apps and chosen apps as a text file
  where you choose.
- No analytics, no crash reports, no third-party code except Kotlin's standard
  library, and no native code.

## Build

Needs JDK 21 and the Android SDK (`ANDROID_HOME`).

```bash
./gradlew assembleDebug                     # app/build/outputs/apk/debug
./gradlew testDebugUnitTest lintDebug
```

The debug build installs beside a release as `io.github.meldgrove.launcher.debug`.
Why the app is built this way: [docs/decisions.md](docs/decisions.md).

## Releases

For maintainers: Actions > Release > Run workflow, on `main` after CI has
passed. Choose which part of the version to raise; the first release with
`minor` is 0.1.0. "Dry run" builds and signs without publishing.

Every release is signed with the same key, or Android rejects the update. The
workflow reads it from the secrets `LAUNCHER_KEYSTORE_BASE64` and
`LAUNCHER_KEYSTORE_PASSWORD` and stops if it is a different one.

## License

Copyright 2026 Meldgrove

Licensed under the [Apache License 2.0](LICENSE).
