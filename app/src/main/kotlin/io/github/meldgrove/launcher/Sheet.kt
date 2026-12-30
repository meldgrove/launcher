package io.github.meldgrove.launcher

import android.app.Dialog
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/**
 * A list of actions at the bottom of the screen, within reach of the thumb.
 * A sheet opened from another one gets [onBack], which shows that one again.
 * Every way to leave without choosing anything goes there.
 */
class Sheet(
    context: Context,
    title: String,
    detail: String? = null,
    private val onBack: (() -> Unit)? = null,
) : Dialog(context, R.style.Theme_Launcher_Sheet) {
    private val content: LinearLayout
    private val searchField: EditText

    init {
        setContentView(R.layout.sheet)
        content = findViewById(R.id.sheet_content)
        searchField = findViewById(R.id.sheet_search)
        val bottomSpace = context.resources.getDimensionPixelSize(R.dimen.sheet_space)
        val root = findViewById<View>(R.id.sheet_root)
        root.setOnClickListener { cancel() }
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
            view.setPadding(bars.left, bars.top, bars.right, keyboard)
            // The page of actions ends below the last one, the list of apps below the search.
            val space = maxOf(bars.bottom - keyboard, 0)
            content.setPadding(0, 0, 0, space + bottomSpace)
            searchField.updateLayoutParams { bottomMargin = space + bottomSpace }
            WindowInsets.CONSUMED
        }
        findViewById<View>(R.id.sheet_back).apply {
            visibility = if (onBack == null) View.GONE else View.VISIBLE
            setOnClickListener { cancel() }
        }
        findViewById<TextView>(R.id.sheet_title).text = title
        findViewById<TextView>(R.id.sheet_detail).apply {
            text = detail
            visibility = if (detail == null) View.GONE else View.VISIBLE
        }
        setTitle(title)
        window?.apply {
            setGravity(Gravity.BOTTOM)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            isNavigationBarContrastEnforced = false
        }
    }

    /** The back gesture, the back arrow, or a tap beside the sheet. */
    override fun cancel() {
        if (!isShowing) return
        super.cancel()
        onBack?.invoke()
    }

    fun action(label: String, chosen: Boolean = false, onClick: () -> Unit) {
        val row = LayoutInflater.from(context).inflate(R.layout.sheet_action, content, false) as TextView
        row.text = label
        mark(row, row, chosen)
        add(row, onClick)
    }

    fun app(app: AppEntry, icon: AppIcon?, chosen: Boolean = false, onClick: () -> Unit) =
        add(appRow(app, icon, chosen, null, content), onClick)

    private fun add(row: View, onClick: () -> Unit) {
        row.setOnClickListener {
            dismiss()
            onClick()
        }
        content.addView(row)
    }

    /** Fills the sheet with all [apps], which are sorted by name, and a search. */
    fun searchableApps(apps: List<AppEntry>, icon: (AppKey) -> AppIcon?, chosen: AppKey?, onPick: (AppEntry) -> Unit) {
        var shown = apps
        val adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(position: Int) = shown[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val app = shown[position]
                val row = appRow(app, icon(app.key), app.key == chosen, convertView, parent)
                row.setOnClickListener {
                    dismiss()
                    onPick(app)
                }
                return row
            }
        }
        val list = findViewById<ListView>(R.id.sheet_apps)
        list.adapter = adapter
        list.itemsCanFocus = true
        list.visibility = View.VISIBLE
        searchField.visibility = View.VISIBLE
        findViewById<View>(R.id.sheet_scroll).visibility = View.GONE
        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) {
                shown = if (s.isBlank()) apps else search(apps, s.toString())
                adapter.notifyDataSetChanged()
                list.setSelection(0)
                findViewById<View>(R.id.sheet_empty).visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
            }
        })
    }

    private fun appRow(app: AppEntry, icon: AppIcon?, chosen: Boolean, reused: View?, parent: ViewGroup): View {
        val row = reused ?: LayoutInflater.from(context).inflate(R.layout.row_app, parent, false).apply {
            // No letters beside this list.
            setPaddingRelative(paddingStart, paddingTop, paddingStart, paddingBottom)
        }
        bindApp(row, app, icon)
        mark(row, row.findViewById(R.id.title), chosen)
        return row
    }

    private fun mark(row: View, title: TextView, chosen: Boolean) {
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (chosen) R.drawable.ic_check else 0, 0)
        row.stateDescription = if (chosen) context.getString(R.string.chosen) else null
    }

    private fun View.updateLayoutParams(change: ViewGroup.MarginLayoutParams.() -> Unit) {
        layoutParams = (layoutParams as ViewGroup.MarginLayoutParams).apply(change)
    }
}
