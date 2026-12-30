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
- **Pulling down changes the page.** On the home page it opens the search, so
  the page itself needs no search bar. At the top of the list it goes home, but
  only when pulled past the top: arriving there must not leave the page, or the
  favorites at the top could not be used.
- **Nothing needs a gesture.** Screen readers get actions to search from the home
  page and to move favorites up or down, and the back gesture always goes home.
- **Only greys, like old ink on paper.** The page is soft grey paper, text and
  symbols are faded ink; dark mode turns the two around. Every shade is a neutral
  grey, never Meldgrove's Evergreen, pure black or pure white. Serif type, thin
  lines and square corners take the place of filled shapes.
- **Icons as printed pictures.** Apps with a symbol for themed icons show it in
  ink. All others show their icon in small dots, like a photo in an old newspaper,
  so no app brings its own colors. The names lead, the page stays calm.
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
- **Favorites load first.** When the app starts, it reads only the favorites and
  waits up to 0.1 seconds for them, so they are part of the first frame. All
  other apps follow in the background. Names and icons stay in memory until
  their app or the language changes. They are not saved on the phone, because
  only favorites and hidden apps are.
