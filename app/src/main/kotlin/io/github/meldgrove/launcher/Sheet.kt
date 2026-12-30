package io.github.meldgrove.launcher

import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView

/** A list of actions at the bottom of the screen, within reach of the thumb. */
class Sheet(context: Context, title: String, detail: String? = null) : Dialog(context, R.style.Theme_Launcher_Sheet) {
    private val content: LinearLayout

    init {
        setContentView(R.layout.sheet)
        content = findViewById(R.id.sheet_content)
        val root = findViewById<View>(R.id.sheet_root)
        root.setOnClickListener { dismiss() }
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, 0)
            content.setPadding(0, content.paddingTop, 0, bars.bottom + content.paddingTop)
            WindowInsets.CONSUMED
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

    fun action(label: String, onClick: () -> Unit) {
        val row = LayoutInflater.from(context).inflate(R.layout.sheet_action, content, false) as TextView
        row.text = label
        row.setOnClickListener {
            dismiss()
            onClick()
        }
        content.addView(row)
    }
}
