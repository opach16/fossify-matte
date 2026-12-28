package org.fossify.clock.helpers

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import org.fossify.clock.R
import org.fossify.clock.databinding.ActivityAlarmBinding
import org.fossify.clock.databinding.FragmentClockBinding
import org.fossify.clock.databinding.FragmentStopwatchBinding
import org.fossify.clock.databinding.ItemAlarmBinding
import org.fossify.clock.databinding.ItemLapBinding
import org.fossify.clock.databinding.ItemTimeZoneBinding
import org.fossify.clock.databinding.ItemTimerBinding
import org.fossify.clock.models.Timer
import org.fossify.clock.models.TimerState
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperPrimaryColor

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val ROW_PADDING = 10
private const val LAP_PADDING = 6
private const val HEADER_PADDING = 12
private const val RINGING_TIME_SIZE = 64f

/** Added and removed rows change the count and the edges of the frame at the other rows too. */
fun RecyclerView.Adapter<*>.refreshFramesOnChange(recyclerView: RecyclerView) {
    registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = refreshFrames(recyclerView)
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = refreshFrames(recyclerView)
    })
}

/** The rows are bound many times, the background has to be a fresh one as it gets wrapped every time. */
private fun ViewGroup.applyMatteClockRow(labelId: Int, position: Int, count: Int, padding: Int) {
    background = context.getDrawable(org.fossify.commons.R.drawable.selector_clickable)
    applyMatteRowStyle(context.getString(labelId), position, count)
    val vertical = context.dp(padding)
    setPadding(paddingLeft, paddingTop + vertical, paddingRight, vertical)
}

fun ItemAlarmBinding.applyMatteStyle(position: Int, count: Int) {
    root.applyMatteClockRow(R.string.matte_alarms, position, count, ROW_PADDING)
    root.minHeight = root.minimumHeight
}

fun ItemTimerBinding.applyMatteStyle(timer: Timer, position: Int, count: Int) {
    root.applyMatteClockRow(R.string.matte_timers, position, count, ROW_PADDING)
    root.minHeight = root.minimumHeight
    if (timer.state is TimerState.Running) {
        timerTime.setTextColor(root.context.getProperPrimaryColor())
    }
}

fun ItemLapBinding.applyMatteStyle(position: Int, count: Int) {
    root.applyMatteClockRow(R.string.matte_laps, position, count, LAP_PADDING)
    root.minimumHeight = 0
    // the columns stay below the sorting arrows, these have the big margin at the sides
    val side = root.resources.getDimensionPixelSize(org.fossify.commons.R.dimen.big_margin) - root.context.dp(FRAME_MARGIN)
    root.setPadding(side, root.paddingTop, side, root.paddingBottom)
}

fun ItemTimeZoneBinding.applyMatteStyle(position: Int, count: Int) {
    root.applyMatteClockRow(R.string.matte_time_zones, position, count, 0)
    timeZoneHolder.updateLayoutParams<FrameLayout.LayoutParams> { height = ViewGroup.LayoutParams.WRAP_CONTENT }
    timeZoneTitle.setPadding(0, timeZoneTitle.paddingTop, root.context.dp(FRAME_PADDING), timeZoneTitle.paddingBottom)
    timeZoneTitle.updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = 0
        endToStart = if (timeZoneDate.isVisible) timeZoneDate.id else timeZoneTime.id
    }
    arrayOf(timeZoneTime, timeZoneDate).forEach { it.setPadding(0, 0, 0, 0) }
}

/** The current time, the date and the next alarm share one frame. */
fun FragmentClockBinding.applyMatteStyle() {
    val context = root.context
    val frame = FrameDrawable(context, context.getString(R.string.clock), isActive = true)
    clockTime.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        topMargin = context.dp(SECTION_GAP + HEADER_PADDING) + frame.contentOffset
    }
    timeZonesList.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = context.dp(HEADER_PADDING) }
    clockHolder.background = GroupDrawable(frame, context, clockTime, clockDate, clockAlarm)
    clockHolder.viewTreeObserver.addOnGlobalLayoutListener { clockHolder.invalidate() }
}

fun FragmentStopwatchBinding.applyMatteStyle(isRunning: Boolean) {
    val context = root.context
    val frame = FrameDrawable(context, context.getString(R.string.stopwatch), isActive = isRunning)
    val padding = context.dp(HEADER_PADDING)
    stopwatchTime.background = frame
    stopwatchTime.setPadding(padding, frame.contentOffset + padding, padding, padding)
    stopwatchTime.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        marginStart = context.dp(FRAME_MARGIN)
        marginEnd = context.dp(FRAME_MARGIN)
    }
}

/** The screen of a ringing alarm, its time is the biggest thing there. */
fun ActivityAlarmBinding.applyMatteStyle(hasLabel: Boolean) {
    val context = root.context
    val frame = FrameDrawable(context, context.getString(org.fossify.commons.R.string.alarm), isActive = true)
    if (!hasLabel) {
        // the frame already says that it is an alarm
        reminderTitle.beGone()
    }
    reminderTitle.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        marginStart = context.dp(FRAME_MARGIN + FRAME_PADDING)
        marginEnd = context.dp(FRAME_MARGIN + FRAME_PADDING)
    }
    reminderText.setTextSize(TypedValue.COMPLEX_UNIT_SP, RINGING_TIME_SIZE)
    reminderText.updateLayoutParams<ConstraintLayout.LayoutParams> {
        goneTopMargin = (reminderTitle.layoutParams as ViewGroup.MarginLayoutParams).topMargin
    }
    reminderHolder.background = GroupDrawable(frame, context, reminderTitle, reminderText)
    reminderHolder.viewTreeObserver.addOnGlobalLayoutListener { reminderHolder.invalidate() }
}

/** Draws one frame around all the given views that are visible. */
private class GroupDrawable(
    private val frame: FrameDrawable,
    context: Context,
    private vararg val views: View,
) : Drawable() {
    private val margin = context.dp(FRAME_MARGIN)
    private val padding = context.dp(HEADER_PADDING)

    override fun draw(canvas: Canvas) {
        val visible = views.filter { it.isVisible && (it as? TextView)?.text?.isNotEmpty() != false }
        if (visible.isNotEmpty()) {
            frame.setBounds(
                bounds.left + margin,
                visible.minOf { it.top } - padding - frame.contentOffset,
                bounds.right - margin,
                visible.maxOf { it.bottom } + padding,
            )
            frame.draw(canvas)
        }
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
