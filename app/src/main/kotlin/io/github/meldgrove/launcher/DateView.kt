package io.github.meldgrove.launcher

import android.content.Context
import android.util.AttributeSet
import android.widget.TextClock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Today's date in English, like the rest of the app. A [TextClock] alone writes it in the phone's language. */
class DateView(context: Context, attrs: AttributeSet?) : TextClock(context, attrs) {

    override fun setText(text: CharSequence?, type: BufferType?) = super.setText(today(), type)

    override fun setContentDescription(description: CharSequence?) = super.setContentDescription(today())

    private fun today() = LocalDate.now().format(format)

    private companion object {
        val format: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)
    }
}
