package io.github.meldgrove.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.io.IOException
import java.text.Collator
import kotlin.concurrent.thread
import kotlin.math.abs

/** The home page and, on top of it, the list of all apps. */
class HomeActivity : Activity(), LetterStrip.Listener {
    private val store get() = (application as LauncherApp).store
    private val repository get() = (application as LauncherApp).repository
    private val collator = Collator.getInstance()

    private lateinit var home: View
    private lateinit var favorites: FavoriteList
    private lateinit var favoritesScroll: ScrollView
    private lateinit var orderBar: View
    private lateinit var tips: TextView
    private lateinit var favoritesHint: TextView
    private lateinit var setHome: View
    private lateinit var allApps: View
    private lateinit var list: ListView
    private lateinit var empty: View
    private lateinit var searchField: EditText
    private lateinit var searchClear: View
    private lateinit var strip: LetterStrip
    private lateinit var bubble: TextView
    private lateinit var notice: View
    private lateinit var adapter: AppListAdapter

    /** All apps but the hidden and private ones, sorted by name. */
    private var visibleApps: List<AppEntry> = emptyList()

    /** The favorites, if there are any, and the letters: one entry each in the strip. */
    private var sections: List<Section> = emptyList()
    private var sheet: Sheet? = null

    /** [sheet] is the settings or was opened from there. */
    private var sheetInSettings = false

    /** [sheet] is about one app, which may be private. */
    private var sheetOfApp = false
    private var keyboardOpen = false
    private var ordering = false

    /** What the rows of the favorites were built from. */
    private var favoritesBuiltFrom: Any? = null
    private var backGoesHome = false
    private val headerSpace by lazy { resources.getDimensionPixelSize(R.dimen.header_space) }
    private val headerHeight by lazy { resources.getDimensionPixelSize(R.dimen.header_height) }
    private val rowHeight by lazy { resources.getDimensionPixelSize(R.dimen.row_height) }

    /** An app was opened from the list: come back to the home page, not to the list. */
    private var resetWhenHidden = false

    private val isDefaultHome
        get() = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    private val refresh: () -> Unit = ::render
    private val goHome = OnBackInvokedCallback { showHome() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        setContentView(R.layout.home)
        home = findViewById(R.id.home)
        favorites = findViewById(R.id.favorites)
        favoritesHint = findViewById(R.id.favorites_hint)
        favoritesScroll = findViewById(R.id.favorites_scroll)
        orderBar = findViewById(R.id.order_bar)
        tips = findViewById(R.id.tips)
        setHome = findViewById(R.id.set_home)
        allApps = findViewById(R.id.all_apps)
        list = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        searchField = findViewById(R.id.search_field)
        searchClear = findViewById(R.id.search_clear)
        strip = findViewById(R.id.strip)
        bubble = findViewById(R.id.bubble)
        notice = findViewById(R.id.notice)

        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            keyboardOpen = insets.isVisible(WindowInsets.Type.ime())
            updateStrip()
            WindowInsets.CONSUMED
        }

        setUpShortcut(findViewById(R.id.time), Shortcut.CLOCK)
        setUpShortcut(findViewById(R.id.date), Shortcut.CALENDAR)

        adapter = AppListAdapter(this, repository::icon, ::open, ::showOptions)
        list.adapter = adapter
        list.itemsCanFocus = true

        home.setOnLongClickListener { settingsByHolding() }
        // The scroll view around it keeps touches from reaching the page.
        findViewById<View>(R.id.favorites_space).setOnLongClickListener { settingsByHolding() }
        home.accessibilityDelegate = HomeActions()
        setHome.setOnClickListener { requestHomeRole() }
        findViewById<View>(R.id.order_done).setOnClickListener { setOrdering(false) }
        favorites.scroller = favoritesScroll
        favorites.onReordered = { order ->
            val shown = shownFavorites().map { it.key }
            // An app may have come or gone while a row was held.
            if (order.size == shown.size) store.reorderFavorites(order.map(shown::get))
            // The rows were moved, even if the order stayed the same.
            favoritesBuiltFrom = null
            render()
        }
        searchClear.setOnClickListener { searchField.text.clear() }
        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            private var last = ""

            override fun afterTextChanged(s: Editable) {
                // Android also sets the unchanged text when it restores the page.
                if (s.toString() == last) return
                last = s.toString()
                renderList()
                list.setSelection(0)
            }
        })
        searchField.setOnEditorActionListener { view, action, _ ->
            val first = adapter.rows.firstOrNull()
            if (action == EditorInfo.IME_ACTION_GO && searching && first != null) open(first, view)
            true
        }
        strip.listener = this
        strip.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> list.post(::alignList) }
        repository.awaitFavorites()
        repository.addListener(refresh)
        render()
        savedInstanceState?.let(::restore)
    }

    /** Switching between light and dark builds the page anew. It must look as before. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!isChangingConfigurations) return
        outState.putBoolean(STATE_ALL_APPS, allApps.visibility == View.VISIBLE)
        outState.putString(STATE_SEARCH, searchField.text.toString())
        outState.putBoolean(STATE_ORDERING, ordering)
        outState.putBoolean(STATE_SETTINGS, sheetInSettings && sheet?.isShowing == true)
    }

    /** Android restores the place in the list afterwards, so the search results have to be there. */
    private fun restore(state: Bundle) {
        searchField.setText(state.getString(STATE_SEARCH))
        if (state.getBoolean(STATE_ALL_APPS)) showAllApps()
        if (state.getBoolean(STATE_ORDERING)) setOrdering(true)
        if (state.getBoolean(STATE_SETTINGS)) showSettings()
    }

    override fun onDestroy() {
        repository.removeListener(refresh)
        sheet?.dismiss()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        val isDefault = isDefaultHome
        // Private Space is only visible to the home app.
        if (repository.loadedAsHome == !isDefault) repository.reload()
        setHome.visibility = if (isDefault) View.GONE else View.VISIBLE
    }

    override fun onStop() {
        super.onStop()
        // A private app's name must not wait here until the screen is on again.
        if (sheetOfApp) sheet?.dismiss()
        hideNotice()
        if (resetWhenHidden) showHome()
    }

    /** The home button or gesture. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sheet?.dismiss()
        showHome()
    }

    // Switching between the two pages

    private fun showHome() {
        resetWhenHidden = false
        hideNotice()
        setOrdering(false)
        if (allApps.visibility != View.VISIBLE) return
        hideKeyboard()
        searchField.text.clear()
        list.setSelection(0)
        strip.reset()
        favoritesScroll.scrollTo(0, 0)
        allApps.visibility = View.INVISIBLE
        home.visibility = View.VISIBLE
        fadeIn(home)
        updateBack()
    }

    private fun showAllApps() {
        if (allApps.visibility == View.VISIBLE) return
        hideNotice()
        home.visibility = View.INVISIBLE
        allApps.visibility = View.VISIBLE
        fadeIn(allApps)
        updateBack()
    }

    /** On the plain home page, back belongs to the system. */
    private fun updateBack() {
        val needed = ordering || allApps.visibility == View.VISIBLE
        if (needed == backGoesHome) return
        backGoesHome = needed
        if (needed) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, goHome)
        } else {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(goHome)
        }
    }

    /** Lets the favorites be dragged on the home page. */
    private fun setOrdering(on: Boolean) {
        if (ordering == on) return
        ordering = on
        orderBar.visibility = if (on) View.VISIBLE else View.INVISIBLE
        updateStrip()
        updateBack()
        renderFavorites(repository.catalog)
        renderTips()
    }

    private fun fadeIn(view: View) {
        view.alpha = 0f
        view.animate().alpha(1f).setDuration(120)
    }

    private fun showSearch() {
        store.learned(Tip.SEARCH)
        renderTips()
        showAllApps()
        searchField.requestFocus()
        getSystemService(InputMethodManager::class.java).showSoftInput(searchField, 0)
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(searchField.windowToken, 0)
        searchField.clearFocus()
    }

    // Pulling a page past its end: the home page down to search and up to all
    // apps, the list down to go back home

    private val pullDistance by lazy { resources.getDimension(R.dimen.pull) }
    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private var pullX = 0f
    private var pullY = Float.NaN
    private var pulling = false
    private var pullsUp = false
    private var pullAllowed = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pullY = Float.NaN
                pulling = false
                val handled = super.dispatchTouchEvent(event)
                pullAllowed = !strip.isSliding && !ordering
                trackPull(event)
                return handled
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (!pulling) pullAllowed = false
            MotionEvent.ACTION_MOVE -> {
                if (pullAllowed) trackPull(event)
                if (pulling) return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (pulling) {
                pulling = false
                currentPage().animate().translationY(0f).alpha(1f).setDuration(120)
                return true
            }
        }
        return pulling || super.dispatchTouchEvent(event)
    }

    private fun currentPage() = if (allApps.visibility == View.VISIBLE) allApps else home

    private fun trackPull(event: MotionEvent) {
        val page = currentPage()
        val scroller = if (page === allApps) list else favoritesScroll
        if (pullY.isNaN()) {
            pullX = event.rawX
            pullY = event.rawY
        }
        if (!pulling) {
            // The direction is not known yet.
            if (event.rawY == pullY) return
            pullsUp = event.rawY < pullY
            if (scroller.canScrollVertically(if (pullsUp) 1 else -1)) {
                pullY = Float.NaN
                return
            }
            if (pullsUp && page === allApps) return
        }
        val distance = if (pullsUp) pullY - event.rawY else event.rawY - pullY
        if (!pulling) {
            if (distance < touchSlop || distance < abs(event.rawX - pullX)) return
            pulling = true
            // The row below the finger must not open or show its options.
            val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        val progress = ((distance - touchSlop) / pullDistance).coerceIn(0f, 1f)
        page.animate().cancel()
        page.translationY = progress * pullDistance / if (pullsUp) -2 else 2
        page.alpha = 1f - progress / 2
        if (progress < 1f) return
        // Done. The rest of this touch belongs to nobody.
        pullAllowed = false
        page.translationY = 0f
        page.alpha = 1f
        when {
            page === allApps -> showHome()
            pullsUp -> showAllApps()
            else -> showSearch()
        }
    }

    // Letters

    override fun onLetter(index: Int, y: Float) {
        val section = sections.getOrNull(index) ?: return
        showAllApps()
        hideKeyboard()
        adapter.highlight(section.letter, list)
        val position = adapter.rows.indexOf(Row.Header(section.letter))
        // The letter's apps appear beside the finger, moved up as far as needed
        // to show all of them. The list starts level with the first letter.
        val lowest = list.height - list.paddingBottom - headerHeight - section.apps.size * rowHeight
        val top = (strip.top - home.top + y - headerSpace).toInt().coerceAtMost(lowest).coerceAtLeast(0)
        if (position >= 0) list.setSelectionFromTop(position, top - list.paddingTop)
        bubble.text = section.letter
        bubble.visibility = View.VISIBLE
        bubble.translationY = strip.top - bubble.top + y
    }

    /** Starts the list level with the first letter, or at the top for search results. */
    private fun alignList() {
        val top = if (strip.visibility == View.VISIBLE) strip.top - home.top + strip.lettersTop.toInt() - headerSpace else 0
        val space = maxOf(top, resources.getDimensionPixelSize(R.dimen.list_space))
        if (list.paddingTop == space) return
        val atTop = list.firstVisiblePosition == 0
        list.setPadding(0, space, 0, list.paddingBottom)
        if (atTop) list.setSelection(0)
    }

    private fun updateStrip() {
        strip.visibility = if (searching || keyboardOpen || ordering) View.INVISIBLE else View.VISIBLE
        alignList()
    }

    override fun onLetterReleased() {
        adapter.highlight(null, list)
        bubble.visibility = View.INVISIBLE
    }

    // Content

    private val searching get() = searchField.text.isNotBlank()

    private fun render() {
        val catalog = repository.catalog
        val hidden = store.hidden.toSet()
        visibleApps = if (catalog.loaded) catalog.apps.filter { it.key !in hidden } else emptyList()
        val letterSections = sectionsOf(visibleApps, collator)
        val favorites = shownFavorites()
        sections = if (favorites.isEmpty() || !catalog.loaded) {
            letterSections
        } else {
            listOf(Section(FAVORITES_LETTER, favorites)) + letterSections
        }
        renderFavorites(catalog)
        renderTips()
        renderList()
    }

    private fun shownFavorites(): List<AppEntry> {
        val hidden = store.hidden.toSet()
        return store.favorites.filter { it !in hidden }.mapNotNull(repository.catalog::get)
    }

    /** Gestures that have not been used yet, as part of the hint while there are no favorites. */
    private fun renderTips() {
        val new = listOfNotNull(
            getString(R.string.tip_search).takeIf { !store.knows(Tip.SEARCH) },
            getString(R.string.tip_settings).takeIf { !store.knows(Tip.SETTINGS) },
        )
        val hint = listOf(getString(R.string.favorites_empty)) + new
        favoritesHint.text = hint.joinToString(" ")
        tips.text = new.joinToString("\n")
        val fits = new.isNotEmpty() && !ordering && shownFavorites().isNotEmpty()
        tips.visibility = if (fits) View.VISIBLE else View.INVISIBLE
    }

    private fun renderFavorites(catalog: Catalog) {
        // Rebuilt when the row is dropped.
        if (favorites.isDragging) return
        val apps = shownFavorites()
        favoritesHint.visibility = if (catalog.loaded && apps.isEmpty()) View.VISIBLE else View.GONE
        val source = Triple(apps, apps.map { repository.icon(it.key) }, ordering)
        if (source == favoritesBuiltFrom) return
        favoritesBuiltFrom = source
        favorites.removeAllViews()
        for (app in apps) {
            val row = LayoutInflater.from(this).inflate(R.layout.row_favorite, favorites, false)
            bindApp(row, app, repository.icon(app.key))
            if (ordering) {
                val handle = row.findViewById<View>(R.id.handle)
                handle.visibility = View.VISIBLE
                favorites.makeMovable(row, handle)
            } else {
                row.setOnClickListener { launch(app, it) }
                row.setOnLongClickListener { showOptions(Row.App(app, null)) }
                row.accessibilityDelegate = OptionsHint
            }
            favorites.addView(row)
        }
    }

    private fun renderList() {
        val catalog = repository.catalog
        val space = catalog.privateSpace
        val query = searchField.text.toString()
        adapter.rows = buildList {
            if (searching) {
                search(visibleApps, query).mapTo(this) { Row.App(it, null) }
            } else {
                for (section in sections) {
                    add(Row.Header(section.letter))
                    section.apps.mapTo(this) { Row.App(it, section.letter) }
                }
            }
            // Android can hide a locked Private Space. Then only a search for
            // its full name finds it, as in the system launcher.
            val showSpace = if (searching) {
                plain(query.trim()) == plain(getString(R.string.private_space))
            } else {
                space != null && !(space.locked && space.hideWhenLocked)
            }
            if (space != null && showSpace) {
                add(Row.Private(space))
                catalog.privateApps.mapTo(this) { Row.App(it, null) }
            }
            if (!searching || startsNameOrWord(getString(R.string.settings), query)) add(Row.Settings)
        }
        strip.letters = sections.map { it.letter }
        updateStrip()
        searchClear.visibility = if (searchField.text.isEmpty()) View.GONE else View.VISIBLE
        empty.visibility = if (searching && adapter.rows.isEmpty()) View.VISIBLE else View.GONE
    }

    // Actions

    private fun open(row: Row, view: View) {
        when (row) {
            is Row.App -> launch(row.app, view)
            is Row.Private -> if (!repository.setPrivateSpaceLocked(row.space, !row.space.locked)) say(R.string.cannot_do)
            Row.Settings -> showSettings()
            is Row.Header -> Unit
        }
    }

    private fun launch(app: AppEntry, view: View) {
        hideKeyboard()
        if (repository.launch(app, view)) {
            resetWhenHidden = true
        } else {
            sayUnavailable(app)
        }
    }

    // Clock and calendar

    private fun setUpShortcut(view: View, shortcut: Shortcut) {
        view.setOnClickListener { openShortcut(shortcut, it) }
        view.setOnLongClickListener { settingsByHolding() }
        view.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                OptionsHint.onInitializeAccessibilityNodeInfo(host, info)
                if (store.isOff(shortcut)) {
                    info.isClickable = false
                    info.removeAction(AccessibilityAction.ACTION_CLICK)
                } else {
                    info.addAction(
                        AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, getString(shortcut.openLabel)),
                    )
                }
            }
        }
    }

    private val Shortcut.openLabel
        get() = when (this) {
            Shortcut.CLOCK -> R.string.open_clock
            Shortcut.CALENDAR -> R.string.open_calendar
        }

    /** The chosen app, or the only one there is. */
    private fun appFor(shortcut: Shortcut): AppEntry? =
        store.chosen(shortcut)?.let(repository.catalog::get) ?: repository.appsFor(shortcut).singleOrNull()

    private fun openShortcut(shortcut: Shortcut, view: View) {
        if (store.isOff(shortcut)) return
        // Just started: the apps are there in a moment.
        if (!repository.catalog.loaded) return
        val app = appFor(shortcut)
        if (app != null) launch(app, view) else chooseShortcut(shortcut, view)
    }

    /**
     * Offers none and the fitting apps first. Opens the chosen one from the view
     * [launchFrom], or goes back to the settings if there is none.
     */
    private fun chooseShortcut(shortcut: Shortcut, launchFrom: View?) {
        val fromSettings = launchFrom == null
        val fitting = repository.appsFor(shortcut)
        val chosen = store.chosen(shortcut)?.let(repository.catalog::get)
        val off = store.isOff(shortcut)
        val sheet = shortcutSheet(shortcut, if (fromSettings) ::showSettings else null)
        show(sheet, inSettings = fromSettings) {
            action(getString(R.string.none), off) {
                store.turnOff(shortcut)
                if (fromSettings) showSettings()
            }
            for (app in (fitting + listOfNotNull(chosen)).distinct()) {
                app(app, repository.icon(app.key), app == chosen) { choose(shortcut, app, launchFrom) }
            }
            if (fromSettings) {
                val only = fitting.singleOrNull()
                val label = if (only == null) getString(R.string.ask_next_time) else getString(R.string.automatic, only.label)
                action(label, chosen == null && !off) {
                    store.choose(shortcut, null)
                    showSettings()
                }
            }
            action(getString(R.string.other_app)) {
                chooseAnyApp(shortcut, launchFrom) { chooseShortcut(shortcut, launchFrom) }
            }
        }
    }

    private fun chooseAnyApp(shortcut: Shortcut, launchFrom: View?, onBack: () -> Unit) =
        show(shortcutSheet(shortcut, onBack), inSettings = launchFrom == null) {
            searchableApps(repository.catalog.apps, repository::icon, store.chosen(shortcut)) {
                choose(shortcut, it, launchFrom)
            }
        }

    private fun shortcutSheet(shortcut: Shortcut, onBack: (() -> Unit)?): Sheet {
        val (title, detail) = when (shortcut) {
            Shortcut.CLOCK -> R.string.clock_app to R.string.clock_hint
            Shortcut.CALENDAR -> R.string.calendar_app to R.string.calendar_hint
        }
        return Sheet(this, getString(title), getString(detail), onBack)
    }

    private fun choose(shortcut: Shortcut, app: AppEntry, launchFrom: View?) {
        store.choose(shortcut, app.key)
        if (launchFrom == null) showSettings() else launch(app, launchFrom)
    }

    // Export and import

    @Suppress("DEPRECATION") // The replacement needs a library.
    private fun exportSettings() = attempt {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TITLE, "launcher-settings.txt")
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    private fun importSettings() = show(
        Sheet(this, getString(R.string.import_settings), getString(R.string.import_hint), ::showSettings),
        inSettings = true,
    ) {
        action(getString(R.string.choose_file)) {
            // Any type: some file apps do not know a text file as one. The first line tells.
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            @Suppress("DEPRECATION")
            attempt { startActivityForResult(intent, REQUEST_IMPORT) }
        }
    }

    @Deprecated("The replacement needs a library.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_HOME) return
        // All others were opened from the settings, so they lead back there.
        showSettings()
        val settingsSheet = sheet
        val file = data?.data
        if (resultCode != RESULT_OK || file == null) return
        when (requestCode) {
            REQUEST_EXPORT -> inBackground(R.string.export_failed) {
                writeFile(file, store.settings.toText(repository.profileNames()))
                return@inBackground { say(R.string.exported) }
            }
            REQUEST_IMPORT -> inBackground(R.string.import_failed) {
                val settings = LauncherSettings.fromText(readFile(file), repository.profileNames())
                    ?: throw IOException("Not an exported file")
                return@inBackground {
                    store.import(settings)
                    render()
                    // It still shows what was set before.
                    if (settingsSheet?.isShowing == true) showSettings()
                    say(R.string.imported)
                }
            }
        }
    }

    /** The file may be anywhere, also in an app that loads it from the internet first. */
    private fun inBackground(failed: Int, work: () -> () -> Unit) {
        thread {
            val done = try {
                work()
            } catch (e: Exception) {
                Log.w("Launcher", "Export or import failed", e);
                { say(failed) }
            }
            runOnUiThread(done)
        }
    }

    private fun writeFile(file: Uri, text: String) {
        // "wt" also empties a longer file that is being replaced.
        val stream = contentResolver.openOutputStream(file, "wt") ?: throw IOException("No access")
        stream.use { it.write(text.toByteArray()) }
    }

    private fun readFile(file: Uri): String {
        val stream = contentResolver.openInputStream(file) ?: throw IOException("No access")
        return stream.use { String(it.readNBytes(MAX_IMPORT_BYTES)) }
    }

    private fun showOptions(row: Row): Boolean {
        when (row) {
            is Row.App -> showAppOptions(row.app)
            is Row.Private -> {
                val settings = repository.privateSpaceSettings() ?: return false
                show(Sheet(this, getString(R.string.private_space))) {
                    action(getString(R.string.private_settings)) {
                        // The system owns this intent; Android asks senders to allow the start.
                        val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE,
                        )
                        attempt { startIntentSender(settings, null, 0, 0, 0, options.toBundle()) }
                    }
                }
            }
            Row.Settings -> showSettings()
            is Row.Header -> return false
        }
        return true
    }

    private fun showAppOptions(app: AppEntry) = show(Sheet(this, app.label), ofApp = true) {
        // Names of private apps must not stay visible once the space is locked.
        if (!app.isPrivate) {
            val favorites = shownFavorites().map { it.key }
            if (app.key in favorites) {
                if (favorites.size > 1) {
                    action(getString(R.string.change_order)) {
                        showHome()
                        setOrdering(true)
                    }
                }
                change(R.string.remove_favorite) { store.removeFavorite(app.key) }
            } else {
                change(R.string.add_favorite) { store.addFavorite(app.key) }
            }
            action(getString(R.string.hide)) { hide(app) }
        }
        action(getString(R.string.app_info)) { if (!repository.showInfo(app)) sayUnavailable(app) }
        if (app.canUninstall) {
            action(getString(R.string.uninstall)) { attempt { startActivity(repository.uninstallIntent(app)) } }
        }
    }

    private fun Sheet.change(label: Int, edit: () -> Unit) = action(getString(label)) {
        edit()
        render()
    }

    private fun hide(app: AppEntry) {
        store.hide(app.key)
        render()
        showNotice(getString(R.string.app_hidden, app.label)) {
            store.unhide(app.key)
            render()
        }
    }

    /** Tells what was just done, for a few seconds, with a way to undo it. */
    private fun showNotice(text: String, undo: () -> Unit) {
        hideNotice()
        findViewById<TextView>(R.id.notice_text).text = text
        findViewById<View>(R.id.notice_undo).setOnClickListener {
            hideNotice()
            undo()
        }
        notice.visibility = View.VISIBLE
        val time = getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(
            NOTICE_MS, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
        )
        notice.postDelayed(noticeEnds, time.toLong())
    }

    private val noticeEnds = Runnable(::hideNotice)

    private fun hideNotice() {
        notice.removeCallbacks(noticeEnds)
        notice.visibility = View.GONE
    }

    private fun settingsByHolding(): Boolean {
        store.learned(Tip.SETTINGS)
        renderTips()
        showSettings()
        return true
    }

    private fun showSettings() {
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        show(Sheet(this, getString(R.string.settings), getString(R.string.about, version)), inSettings = true) {
            val hidden = hiddenApps()
            if (hidden.isNotEmpty()) action(getString(R.string.hidden_apps)) { showHidden() }
            for (shortcut in Shortcut.entries) {
                val (label, labelWithApp) = when (shortcut) {
                    Shortcut.CLOCK -> R.string.clock_app to R.string.clock_app_is
                    Shortcut.CALENDAR -> R.string.calendar_app to R.string.calendar_app_is
                }
                val opens = if (store.isOff(shortcut)) getString(R.string.none) else appFor(shortcut)?.label
                action(if (opens == null) getString(label) else getString(labelWithApp, opens)) {
                    chooseShortcut(shortcut, launchFrom = null)
                }
            }
            action(getString(R.string.export_settings)) { exportSettings() }
            action(getString(R.string.import_settings)) { importSettings() }
            if (store.beforeImport != null) {
                action(getString(R.string.import_undo)) {
                    store.undoImport()
                    render()
                    showSettings()
                    say(R.string.import_undone)
                }
            }
            action(getString(if (isDefaultHome) R.string.choose_home else R.string.set_home)) {
                chooseHome()
            }
        }
    }

    private fun hiddenApps() = sortedByLabel(store.hidden.mapNotNull(repository.catalog::get), collator)

    /** Stays open until the last app is shown again. */
    private fun showHidden(): Unit =
        show(
            Sheet(this, getString(R.string.hidden_apps), getString(R.string.hidden_hint), ::showSettings),
            inSettings = true,
        ) {
            for (app in hiddenApps()) {
                app(app, repository.icon(app.key)) {
                    store.unhide(app.key)
                    render()
                    if (hiddenApps().isEmpty()) showSettings() else showHidden()
                }
            }
        }

    @Suppress("DEPRECATION") // The replacement needs a library.
    private fun chooseHome() {
        if (isDefaultHome) {
            attempt { startActivityForResult(Intent(Settings.ACTION_HOME_SETTINGS), REQUEST_HOME_FROM_SETTINGS) }
        } else {
            requestHomeRole(REQUEST_HOME_FROM_SETTINGS)
        }
    }

    @Suppress("DEPRECATION") // Whether it worked is read in onResume.
    private fun requestHomeRole(request: Int = REQUEST_HOME) = attempt {
        startActivityForResult(
            getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME), request,
        )
    }

    private fun show(next: Sheet, inSettings: Boolean = false, ofApp: Boolean = false, build: Sheet.() -> Unit) {
        sheet?.dismiss()
        hideNotice()
        sheetInSettings = inSettings
        sheetOfApp = ofApp
        next.build()
        next.show()
        sheet = next
    }

    private fun attempt(action: () -> Unit) {
        runCatching(action).onFailure {
            Log.w("Launcher", "Action failed", it)
            say(if (it is ActivityNotFoundException) R.string.no_app_for_this else R.string.cannot_do)
        }
    }

    /** Swiping down is out of reach for screen readers, so search is an action too. */
    private inner class HomeActions : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            OptionsHint.onInitializeAccessibilityNodeInfo(host, info)
            info.addAction(AccessibilityAction(R.id.action_search, getString(R.string.search)))
        }

        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
            if (action != R.id.action_search) return super.performAccessibilityAction(host, action, args)
            showSearch()
            return true
        }
    }

    /** It was removed or switched off a moment ago. */
    private fun sayUnavailable(app: AppEntry) =
        Toast.makeText(this, getString(R.string.app_unavailable, app.label), Toast.LENGTH_SHORT).show()

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQUEST_HOME = 0
        const val REQUEST_EXPORT = 1
        const val REQUEST_IMPORT = 2
        const val REQUEST_HOME_FROM_SETTINGS = 3

        const val STATE_ALL_APPS = "allApps"
        const val STATE_SEARCH = "search"
        const val STATE_ORDERING = "ordering"
        const val STATE_SETTINGS = "settings"

        const val NOTICE_MS = 6000

        /** Far more than any export. Keeps a wrong, huge file out of memory. */
        const val MAX_IMPORT_BYTES = 1_000_000
    }
}
