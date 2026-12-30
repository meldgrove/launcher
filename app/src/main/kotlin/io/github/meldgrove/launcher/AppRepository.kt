package io.github.meldgrove.launcher

import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherUserInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.util.Log
import android.view.View
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class PrivateSpace(val user: UserHandle, val locked: Boolean, val hideWhenLocked: Boolean)

/** [apps] and [privateApps] are sorted by name. Until [loaded], [apps] holds at most the favorites. */
data class Catalog(
    val apps: List<AppEntry> = emptyList(),
    val privateSpace: PrivateSpace? = null,
    val privateApps: List<AppEntry> = emptyList(),
    val loaded: Boolean = false,
) {
    private val byKey = apps.associateBy { it.key }

    operator fun get(key: AppKey) = byKey[key]
}

/** The installed apps of all profiles. Loads in the background, publishes on the main thread. */
class AppRepository(private val context: Context, private val store: Store) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val roleManager = context.getSystemService(RoleManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val loadQueued = AtomicBoolean()
    private val generation = AtomicInteger()
    private val icons = ConcurrentHashMap<AppKey, AppIcon>()

    /** Names are slow to read, so they are kept between loads. Only the worker uses these two. */
    private val entries = HashMap<AppKey, AppEntry>()
    private var entryLocales: LocaleList? = null

    /** Packages whose name and icon the next load has to read again. */
    private val changedPackages: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val favoritesLoad = FutureTask(::loadFavorites)
    private val listeners = LinkedHashSet<() -> Unit>()

    var catalog = Catalog()
        private set

    /** Whether the last load ran as the home app, which alone sees Private Space. Null before the first. */
    @Volatile
    var loadedAsHome: Boolean? = null
        private set

    fun start() {
        worker.execute(favoritesLoad)
        worker.execute { main.post(::showFavorites) }
        launcherApps.registerCallback(packageCallback, main)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PROFILE_ADDED)
            addAction(Intent.ACTION_PROFILE_REMOVED)
            addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
            addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
            addAction(Intent.ACTION_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
        }
        context.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action == Intent.ACTION_PROFILE_UNAVAILABLE) {
                        clearPrivateApps(intent.getParcelableExtra(Intent.EXTRA_USER, UserHandle::class.java))
                    }
                    reload()
                }
            },
            filter,
            Context.RECEIVER_NOT_EXPORTED,
        )
        reload()
    }

    /** Waits a moment for the favorites, so that they are part of the first frame. */
    fun awaitFavorites() {
        try {
            favoritesLoad.get(FAVORITES_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            return // They follow as soon as they are there.
        } catch (_: ExecutionException) {
            return // The full load brings them.
        }
        showFavorites()
    }

    private fun showFavorites() {
        if (catalog.loaded || catalog.apps.isNotEmpty() || favoritesLoad.state() != Future.State.SUCCESS) return
        catalog = favoritesLoad.resultNow()
        notifyListeners()
    }

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }

    fun icon(key: AppKey): AppIcon? = icons[key]

    fun reload() {
        if (!loadQueued.compareAndSet(false, true)) return
        worker.execute {
            loadQueued.set(false)
            try {
                load()
            } catch (e: RuntimeException) {
                // Keep showing the last list instead of losing the home screen.
                Log.e(TAG, "Loading apps failed", e)
            }
        }
    }

    /**
     * Locking takes private names off the screen at once. A load that began
     * before may still hold them, so its result no longer counts.
     */
    private fun clearPrivateApps(locked: UserHandle?) {
        generation.incrementAndGet()
        val space = catalog.privateSpace ?: return
        if (space.user != locked) return
        catalog = catalog.copy(privateSpace = space.copy(locked = true), privateApps = emptyList())
        notifyListeners()
    }

    /** The favorites alone take a fraction of the time that all apps take. */
    private fun loadFavorites(): Catalog {
        forgetChanged()
        val favorites = store.favorites.groupBy { it.userSerial }
        val apps = mutableListOf<AppEntry>()
        for ((serial, keys) in favorites) {
            try {
                val user = userManager.getUserForSerialNumber(serial) ?: continue
                val type = launcherApps.getLauncherUserInfo(user)?.userType
                if (type == UserManager.USER_TYPE_PROFILE_PRIVATE) continue
                for (packageName in keys.map { it.packageName }.distinct()) {
                    for (activity in launcherApps.getActivityList(packageName, user)) {
                        val key = AppKey(activity.componentName.flattenToString(), serial)
                        if (key !in keys) continue
                        apps += entryOf(key, activity, type)
                        AppIcon.load(context, activity)?.let { icons[key] = it }
                    }
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "Skipping the favorites of a profile", e)
            }
        }
        return Catalog(apps)
    }

    private fun entryOf(key: AppKey, activity: LauncherActivityInfo, userType: String?): AppEntry {
        return entries.getOrPut(key) {
            val name = activity.label?.toString()?.trim().orEmpty().ifEmpty { key.packageName }
            AppEntry(
                key = key,
                label = if (userType == UserManager.USER_TYPE_PROFILE_MANAGED) {
                    context.getString(R.string.work_label, name)
                } else {
                    name
                },
                isPrivate = userType == UserManager.USER_TYPE_PROFILE_PRIVATE,
                canUninstall = activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0,
            )
        }
    }

    /** Drops the names and icons that no longer hold. */
    private fun forgetChanged() {
        val locales = context.resources.configuration.locales
        if (locales != entryLocales) entries.clear()
        entryLocales = locales
        for (packageName in changedPackages.toList()) {
            changedPackages -= packageName
            entries.keys.removeIf { it.packageName == packageName }
            icons.keys.removeIf { it.packageName == packageName }
        }
    }

    private fun load() {
        forgetChanged()
        loadedAsHome = roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        val generation = generation.get()
        val apps = mutableListOf<AppEntry>()
        val privateApps = mutableListOf<AppEntry>()
        val activities = mutableListOf<Pair<AppKey, LauncherActivityInfo>>()
        var privateSpace: PrivateSpace? = null

        for (user in launcherApps.profiles) {
            // One broken or just removed profile must not hide the others.
            try {
                val type = launcherApps.getLauncherUserInfo(user)
                val isPrivate = type?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE
                if (isPrivate) {
                    val locked = userManager.isQuietModeEnabled(user)
                    val hide = type.userConfig.getBoolean(LauncherUserInfo.PRIVATE_SPACE_ENTRYPOINT_HIDDEN)
                    privateSpace = PrivateSpace(user, locked, hide)
                    if (locked) continue
                }
                val serial = userManager.getSerialNumberForUser(user)
                for (activity in launcherApps.getActivityList(null, user)) {
                    val key = AppKey(activity.componentName.flattenToString(), serial)
                    (if (isPrivate) privateApps else apps) += entryOf(key, activity, type?.userType)
                    activities += key to activity
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "Skipping a profile", e)
            }
        }

        val collator = Collator.getInstance()
        val catalog = Catalog(
            sortedByLabel(apps, collator), privateSpace, sortedByLabel(privateApps, collator), loaded = true,
        )
        val present = activities.mapTo(HashSet()) { it.first }
        entries.keys.retainAll(present)
        icons.keys.retainAll(present)
        // Names first, so the list is usable while the icons are drawn.
        publish(catalog, generation)
        val missing = activities.filter { !icons.containsKey(it.first) }
        if (missing.isEmpty()) return
        for ((key, activity) in missing) {
            AppIcon.load(context, activity)?.let { icons[key] = it }
        }
        publish(catalog, generation)
    }

    private fun publish(catalog: Catalog, generation: Int) = main.post {
        if (generation != this.generation.get()) return@post
        this.catalog = catalog
        notifyListeners()
    }

    private fun notifyListeners() = listeners.toList().forEach { it() }

    fun launch(app: AppEntry, source: View): Boolean = attempt {
        val options = ActivityOptions.makeClipRevealAnimation(source, 0, 0, source.width, source.height)
        val bounds = Rect().also(source::getGlobalVisibleRect)
        launcherApps.startMainActivity(component(app), user(app), bounds, options.toBundle())
    }

    /** The apps that present themselves to Android as a clock or calendar, sorted by name. */
    fun appsFor(shortcut: Shortcut): List<AppEntry> {
        val intents = when (shortcut) {
            Shortcut.CLOCK -> listOf(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            // Not every calendar app has the category, so those that show a day count too.
            Shortcut.CALENDAR -> listOf(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
                Intent(Intent.ACTION_VIEW).setDataAndType(
                    CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath("0").build(), "time/epoch",
                ),
            )
        }
        val packages = intents.flatMap { context.packageManager.queryIntentActivities(it, 0) }
            .mapTo(HashSet()) { it.activityInfo.packageName }
        return catalog.apps.filter { it.packageName in packages }
    }

    /** What the profiles are called in exported settings. Private Space is left out. */
    fun profileNames(): Map<Long, String> = buildMap {
        for (user in launcherApps.profiles) {
            val name = when {
                user == Process.myUserHandle() -> "personal"
                else -> when (launcherApps.getLauncherUserInfo(user)?.userType) {
                    UserManager.USER_TYPE_PROFILE_MANAGED -> "work"
                    UserManager.USER_TYPE_PROFILE_CLONE -> "clone"
                    else -> continue
                }
            }
            put(userManager.getSerialNumberForUser(user), name)
        }
    }

    fun showInfo(app: AppEntry): Boolean = attempt {
        launcherApps.startAppDetailsActivity(component(app), user(app), null, null)
    }

    /** Opens the system's uninstall dialog for the app in its own profile. */
    fun uninstallIntent(app: AppEntry): Intent =
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
            .putExtra(Intent.EXTRA_USER, userManager.getUserForSerialNumber(app.key.userSerial))

    /** Android asks for the screen lock before it unlocks. */
    fun setPrivateSpaceLocked(space: PrivateSpace, locked: Boolean): Boolean = attempt {
        userManager.requestQuietModeEnabled(locked, space.user)
    }

    fun privateSpaceSettings() = runCatching { launcherApps.privateSpaceSettingsIntent }.getOrNull()

    private fun component(app: AppEntry) = ComponentName.unflattenFromString(app.key.component)!!

    private fun user(app: AppEntry) = userManager.getUserForSerialNumber(app.key.userSerial)!!

    /** The app or profile may have vanished a moment ago. */
    private inline fun attempt(action: () -> Unit): Boolean = try {
        action()
        true
    } catch (e: RuntimeException) {
        Log.w(TAG, "Action failed", e)
        false
    }

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            store.forget(packageName, userManager.getSerialNumberForUser(user))
            reload()
        }

        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh(packageName)

        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh(packageName)

        override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = reload()

        override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = reload()

        override fun onPackagesSuspended(names: Array<out String>, user: UserHandle) = reload()

        override fun onPackagesUnsuspended(names: Array<out String>, user: UserHandle) = reload()

        /** An update can bring a new name and icon. */
        private fun refresh(packageName: String) {
            changedPackages += packageName
            reload()
        }
    }

    private companion object {
        const val TAG = "Launcher"
        const val FAVORITES_WAIT_MS = 100L
    }
}
