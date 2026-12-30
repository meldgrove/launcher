package io.github.meldgrove.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.widget.SeekBar
import kotlin.math.min

/**
 * The letters at the edge of the screen. Sliding a finger along them reports
 * the letter below it. Screen readers see a slider with one step per letter.
 */
class LetterStrip(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    interface Listener {
        /** [y] is the top of the letter within this view. */
        fun onLetter(index: Int, y: Float)
        fun onLetterReleased()
    }

    var listener: Listener? = null

    var letters: List<String> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            active = -1
            current = current.coerceIn(0, maxOf(0, value.lastIndex))
            requestLayout()
            invalidate()
        }

    /** Letter below the finger, or -1. */
    private var active = -1

    val isSliding get() = active >= 0

    /** Last chosen letter, the slider's position for screen readers. */
    private var current = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bold = Typeface.create(Typeface.DEFAULT, 700, false)
    private val maxText = resources.getDimension(R.dimen.strip_text)
    private val maxStep = resources.getDimension(R.dimen.strip_step)
    private val exclusion = Rect()

    init {
        isFocusable = true
        contentDescription = context.getString(R.string.letters)
    }

    /** Screen readers start again at the first letter. */
    fun reset() {
        current = 0
    }

    // The letters sit at the lower end, where the thumb is.
    private val step get() = min(maxStep, height.toFloat() / maxOf(1, letters.size))
    val lettersTop get() = height - step * letters.size

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        paint.textSize = min(maxText, step * 0.85f)
        letters.forEachIndexed { index, letter ->
            val center = lettersTop + step * (index + 0.5f)
            val on = index == active
            paint.typeface = if (on) bold else Typeface.DEFAULT
            paint.color = context.getColor(if (on) R.color.accent else R.color.muted)
            canvas.drawText(letter, x, center - (paint.ascent() + paint.descent()) / 2, paint)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // Keeps the back gesture from taking over a finger on the letters.
        exclusion.set(0, 0, width, height)
        systemGestureExclusionRects = listOf(exclusion)
    }

    @Suppress("ClickableViewAccessibility") // Screen readers use the slider actions below.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.y < lettersTop - step) return false
                parent.requestDisallowInterceptTouchEvent(true)
                slideTo(event.y)
            }
            MotionEvent.ACTION_MOVE -> slideTo(event.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                active = -1
                invalidate()
                listener?.onLetterReleased()
            }
        }
        return true
    }

    private fun slideTo(y: Float) {
        val index = ((y - lettersTop) / step).toInt().coerceIn(letters.indices)
        if (index == active) return
        active = index
        current = index
        performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
        invalidate()
        listener?.onLetter(index, lettersTop + step * index)
    }

    override fun getAccessibilityClassName(): CharSequence = SeekBar::class.java.name

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        if (letters.isEmpty()) return
        info.stateDescription = titleOf(context, letters[current])
        info.rangeInfo = AccessibilityNodeInfo.RangeInfo(
            AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0f, letters.lastIndex.toFloat(), current.toFloat(),
        )
        if (current < letters.lastIndex) info.addAction(AccessibilityAction.ACTION_SCROLL_FORWARD)
        if (current > 0) info.addAction(AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        val target = when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> current + 1
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> current - 1
            else -> return super.performAccessibilityAction(action, arguments)
        }
        if (target !in letters.indices) return false
        current = target
        listener?.onLetter(target, lettersTop)
        listener?.onLetterReleased()
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED)
        return true
    }
}
