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
- **Pulling changes the page.** On the home page, down opens the search, so
  the page itself needs no search bar, and up opens all apps, as in many
  launchers. At the top of the list it goes home, but only when pulled past the
  top: arriving there must not leave the page, or the favorites at the top could
  not be used.
- **Nothing needs a gesture.** Screen readers get actions to search from the home
  page and to move favorites up or down, and the back gesture always goes home.
- **Leaving goes one step back.** In a sheet opened from the settings, the back
  gesture, the arrow and a tap beside it all return to the sheet before. After
  choosing something, or coming back from a system screen, the settings are
  open again with the new state. Only the home button closes everything.
- **Tips go away once used.** Searching and the settings open with gestures that
  nothing on the page shows. A line on the home page names each one until it has
  been used once.
- **A mistake can be taken back.** Hiding an app offers to undo it for a few
  seconds, and a hidden favorite keeps its place for when it is shown again.
  The state before an import stays in memory until something else is changed.
- **Only the options of an app close with the screen,** since they may name a
  private app. Settings stay open, also when the phone switches between light
  and dark.
- **Icons in one color, plain background.** Apps with a symbol for themed icons
  show it in one color. For all others the launcher makes one: whatever differs
  from the icon's background color. This happens on the phone, without a list of
  apps. Only photos and drawings, which give no clear symbol, stay an icon in
  grey, dimmed in dark mode. The names lead, the page stays calm.
- **Only neutral greys.** No color in the app, not even Meldgrove's Evergreen.
  Symbols, letters and the date are dark grey, on the dark page white. A dark
  grey fills the shapes behind white text.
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
- **English only.** The date is English too. App names and their order follow
  the phone's language, as everywhere else on the phone.
- **Portrait only,** like the system's home screen: the letters need the height.
- **Favorites load first.** When the app starts, it reads only the favorites and
  waits up to 0.1 seconds for them, so they are part of the first frame. All
  other apps follow in the background. Names and icons stay in memory until
  their app or the language changes. They are not saved on the phone, because
  only the settings are.
- **Clock and calendar open like any other app.** Android's own intent to show
  alarms needs one more permission, so the launcher only uses it to find clock
  apps and then opens the app itself. With one fitting app nothing is asked;
  any other app can be chosen, since some do not present themselves as a clock
  or calendar. "None" is for people who open them by accident; holding the time
  or the date still opens the launcher settings.
- **Exports are plain text.** Anyone can read what is in the file. It names the
  kind of profile (personal, work) instead of its number, which differs between
  phones. Apps that are not installed yet keep their place and appear once they
  are. Android's file picker needs no permission.
