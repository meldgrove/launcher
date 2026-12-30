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
- **Icons in one color.** Apps with a symbol for themed icons show it in the text
  color, all others their icon in grey. The names lead, the page stays calm.
- **Private apps stay separate.** They are not in search and cannot become
  favorites, so no name remains visible once Private Space is locked. If
  Android is set to hide Private Space while locked, the entry is hidden too.
- **A broken launcher locks people out.** Unreadable saved data counts as empty,
  a profile that fails to load is skipped, and an app that is gone gives a
  message. Favorites of uninstalled apps are removed; favorites that are
  only missing for now, for example during an update, keep their place.
- **Portrait only,** like the system's home screen: the letters need the height.
