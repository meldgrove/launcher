# Decisions

- **No internet permission.** Anyone can check it on the phone. It also rules
  out crash reporting, so errors only reach the system log.
- **Android's own views, no libraries.** The app has a handful of screens.
  Without a UI toolkit the APK stays near 100 KB, has no native code (which suits
  GrapheneOS's hardened memory) and little that needs updates.
- **Android 17 as minimum.** GrapheneOS only supports its current version. Older
  versions would add untested paths, above all for Private Space.
- **The list moves to the thumb.** While sliding, a letter's apps line up with
  the finger, moved up only as far as needed to show all of them. The list
  therefore starts level with the first letter, not at the top.
- **Icons in one color, plain background.** Apps with a symbol for themed icons
  show it in one color, all others their icon in grey. The names lead, the page
  stays calm.
- **Only Meldgrove's colors.** Evergreen and the neutral shades. On the dark page
  Evergreen is too dark for text, so symbols, letters and the date are white
  there and green only fills the shapes behind white text.
- **The signing key never reaches the build.** Gradle and its plugins build an
  unsigned APK in one job of the release workflow; a separate job signs it.
- **Private apps stay separate.** They are not among search results and cannot
  become favorites, and locking takes their names off the screen at once. If
  Android is set to hide Private Space while locked, the entry is hidden too,
  and only a search for its full name finds it.
- **A broken launcher locks people out.** Unreadable saved data counts as empty,
  a profile that fails to load is skipped, and an app that is gone gives a
  message. Favorites of uninstalled apps are removed; favorites that are
  only missing for now, for example during an update, keep their place.
- **Portrait only,** like the system's home screen: the letters need the height.
