package io.github.meldgrove.launcher

import android.content.Context
import android.os.Bundle
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * The favorites on the home page. Rows passed to [makeMovable] can be dragged
 * by their handle, or after holding them anywhere.
 */
class FavoriteList(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {

    /** Gets the old positions in their new order. Rebuilds the rows. */
    var onReordered: (List<Int>) -> Unit = {}

    /** Scrolls while a row is held at its edge. */
    lateinit var scroller: ScrollView

    private var dragged: View? = null
    private var from = 0
    private var to = 0
    private var grab = 0f
    private var fingerY = 0f
    private val edge = 48 * resources.displayMetrics.density
    private val spot = IntArray(2)

    val isDragging get() = dragged != null

    @Suppress("ClickableViewAccessibility") // Screen readers use the move actions.
    fun makeMovable(row: View, handle: View) {
        handle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) start(row, event.rawY) else follow(row, event)
            true
        }
        row.setOnTouchListener { _, event ->
            if (dragged !== row) fingerY = event.rawY
            follow(row, event)
        }
        row.setOnLongClickListener {
            start(row, fingerY)
            true
        }
        row.accessibilityDelegate = MoveActions()
    }

    private fun start(row: View, rawY: Float) {
        if (isDragging) return
        parent.requestDisallowInterceptTouchEvent(true)
        dragged = row
        from = indexOfChild(row)
        to = from
        fingerY = rawY
        grab = rawY - screenTop(this) - row.top
        row.isPressed = false
        row.setBackgroundColor(context.getColor(R.color.surface))
        row.translationZ = 1f
        row.performHapticFeedback(HapticFeedbackConstants.DRAG_START)
        postOnAnimation(scrollAtEdge)
    }

    private fun follow(row: View, event: MotionEvent): Boolean {
        if (dragged !== row) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                fingerY = event.rawY
                place()
            }
            MotionEvent.ACTION_UP -> drop()
            MotionEvent.ACTION_CANCEL -> {
                to = from
                drop()
            }
        }
        return true
    }

    /** Moves the held row to the finger and the others out of its way. */
    private fun place() {
        val row = dragged ?: return
        val top = (fingerY - screenTop(this) - grab).coerceIn(0f, (height - row.height).toFloat())
        row.translationY = top - row.top
        val target = (0 until from).firstOrNull { top < middle(it) }
            ?: (childCount - 1 downTo from + 1).firstOrNull { top + row.height > middle(it) }
            ?: from
        if (target == to) return
        to = target
        row.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        for (i in 0 until childCount) {
            val shift = when (i) {
                from -> continue
                in from + 1..to -> -row.height
                in to until from -> row.height
                else -> 0
            }
            getChildAt(i).animate().translationY(shift.toFloat()).setDuration(120)
        }
    }

    // Removing the row that is handling a touch has to wait until it is done.
    private fun drop() = post {
        if (!isDragging) return@post
        dragged = null
        val order = (0 until childCount).toMutableList()
        order.add(to, order.removeAt(from))
        onReordered(order)
    }

    private val scrollAtEdge = object : Runnable {
        override fun run() {
            if (!isDragging) return
            val y = fingerY - screenTop(scroller)
            val step = (edge / 8).toInt()
            if (y < edge) scroller.scrollBy(0, -step) else if (y > scroller.height - edge) scroller.scrollBy(0, step)
            place()
            postOnAnimation(this)
        }
    }

    private fun middle(index: Int) = getChildAt(index).let { it.top + it.height / 2f }

    private fun screenTop(view: View): Int {
        view.getLocationOnScreen(spot)
        return spot[1]
    }

    private inner class MoveActions : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            val index = indexOfChild(host)
            if (index > 0) info.addAction(AccessibilityAction(R.id.action_move_up, context.getString(R.string.move_up)))
            if (index < childCount - 1) {
                info.addAction(AccessibilityAction(R.id.action_move_down, context.getString(R.string.move_down)))
            }
        }

        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
            val index = indexOfChild(host)
            val target = when (action) {
                R.id.action_move_up -> index - 1
                R.id.action_move_down -> index + 1
                else -> return super.performAccessibilityAction(host, action, args)
            }
            if (index < 0 || target !in 0 until childCount) return false
            val order = (0 until childCount).toMutableList()
            order.add(target, order.removeAt(index))
            onReordered(order)
            return true
        }
    }
}
