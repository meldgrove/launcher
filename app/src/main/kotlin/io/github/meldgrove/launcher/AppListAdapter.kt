package io.github.meldgrove.launcher

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView

sealed interface Row {
    data class Header(val letter: String) : Row
    data class App(val app: AppEntry, val letter: String?) : Row
    data class Private(val space: PrivateSpace) : Row
    data object Settings : Row
}

class AppListAdapter(
    context: Context,
    private val icon: (AppKey) -> AppIcon?,
    private val onOpen: (Row, View) -> Unit,
    private val onOptions: (Row) -> Boolean,
) : BaseAdapter() {
    private val inflater = LayoutInflater.from(context)

    var rows: List<Row> = emptyList()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    /** While a finger is on a letter, all other rows step back. */
    private var activeLetter: String? = null

    fun highlight(letter: String?, list: ListView) {
        if (activeLetter == letter) return
        activeLetter = letter
        // Changes the rows directly: notifyDataSetChanged would undo a scroll
        // that is still waiting for the next layout.
        for (i in 0 until list.childCount) {
            rows.getOrNull(list.firstVisiblePosition + i)?.let { dim(list.getChildAt(i), it) }
        }
    }

    private fun dim(view: View, row: Row) {
        val letter = when (row) {
            is Row.Header -> row.letter
            is Row.App -> row.letter
            else -> null
        }
        view.alpha = if (activeLetter == null || activeLetter == letter) 1f else 0.25f
    }

    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun areAllItemsEnabled() = false
    override fun isEnabled(position: Int) = rows.getOrNull(position) !is Row.Header
    override fun getViewTypeCount() = 3

    override fun getItemViewType(position: Int) = when (rows[position]) {
        is Row.Header -> 0
        is Row.App -> 1
        is Row.Private, Row.Settings -> 2
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = rows[position]
        val view = convertView ?: inflater.inflate(
            when (row) {
                is Row.Header -> R.layout.row_header
                is Row.App -> R.layout.row_app
                is Row.Private, Row.Settings -> R.layout.row_action
            },
            parent,
            false,
        )
        when (row) {
            is Row.Header -> (view as TextView).text = titleOf(view.context, row.letter)
            is Row.App -> bindApp(view, row.app, icon(row.app.key))
            is Row.Private -> {
                view.findViewById<TextView>(R.id.title).setText(R.string.private_space)
                view.findViewById<TextView>(R.id.detail).apply {
                    visibility = View.VISIBLE
                    setText(if (row.space.locked) R.string.private_unlock else R.string.private_lock)
                }
                view.findViewById<ImageView>(R.id.icon)
                    .setImageResource(if (row.space.locked) R.drawable.ic_lock else R.drawable.ic_lock_open)
            }
            Row.Settings -> {
                view.findViewById<TextView>(R.id.title).setText(R.string.settings)
                view.findViewById<TextView>(R.id.detail).visibility = View.GONE
                view.findViewById<ImageView>(R.id.icon).setImageResource(R.drawable.ic_settings)
            }
        }
        if (row !is Row.Header) {
            // The list's own item clicks reach screen readers only when these
            // were already running as the row was created.
            view.setOnClickListener { onOpen(row, it) }
            view.setOnLongClickListener { onOptions(row) }
            view.accessibilityDelegate = OptionsHint
        }
        dim(view, row)
        return view
    }
}

/** The star is a symbol for the eye only. */
fun titleOf(context: Context, letter: String): String =
    if (letter == FAVORITES_LETTER) context.getString(R.string.favorites) else letter

fun bindApp(view: View, app: AppEntry, icon: AppIcon?) {
    view.findViewById<TextView>(R.id.title).text = app.label
    view.findViewById<ImageView>(R.id.icon).let { if (icon != null) icon.showIn(it) else it.setImageDrawable(null) }
}

/** Tells screen readers what holding the row does. */
object OptionsHint : View.AccessibilityDelegate() {
    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.addAction(
            AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, host.context.getString(R.string.options)),
        )
    }
}
