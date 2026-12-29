package org.fossify.clock.helpers

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.viewpager.widget.ViewPager
import org.fossify.clock.R
import org.fossify.clock.databinding.ActivityAlarmBinding
import org.fossify.clock.databinding.ActivityMainBinding
import org.fossify.clock.databinding.FragmentClockBinding
import org.fossify.clock.databinding.FragmentStopwatchBinding
import org.fossify.clock.databinding.ItemAlarmBinding
import org.fossify.clock.databinding.ItemLapBinding
import org.fossify.clock.databinding.ItemTimeZoneBinding
import org.fossify.clock.databinding.ItemTimerBinding
import org.fossify.clock.models.Timer
import org.fossify.clock.models.TimerState
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getFormattedDuration
import org.fossify.commons.extensions.getProperPrimaryColor
import com.google.android.material.appbar.MaterialToolbar

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val ROW_HEIGHT = 60
private const val LAP_HEIGHT = 44
private const val SIDE = 18
private const val CURRENT_SIZE = 22f
private const val RINGING_TIME_SIZE = 64f

/** Replaces the floating buttons, every page has its own keys in the glass. */
fun ActivityMainBinding.applyMatteStyle() {
    val context = root.context
    mainToolbar.applyGlassTitle(context.getString(R.string.clock))
    mainTabsHolder.applyGlassTabs()
    val sheet = mainHolder.addGlassSheet(viewPager)
    sheet.id = R.id.matte_sheet

    fun showPage(position: Int) {
        sheet.removeAllViews()
        when (position) {
            TAB_CLOCK_INDEX -> sheet.addFabKey(viewPager, R.id.clock_fab, context.getString(R.string.matte_new_time_zone))
            TAB_ALARM_INDEX -> sheet.addFabKey(viewPager, R.id.alarm_fab, context.getString(R.string.matte_new_alarm))
            TAB_TIMER_INDEX -> sheet.addFabKey(viewPager, R.id.timer_add, context.getString(R.string.new_timer))
            TAB_STOPWATCH_INDEX -> sheet.showStopwatchKeys(viewPager)
        }
    }

    viewPager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
        override fun onPageSelected(position: Int) = showPage(position)
    })
    showPage(viewPager.currentItem)
    // every page still has its own floating button, only its click is used
    viewPager.viewTreeObserver.addOnGlobalLayoutListener {
        arrayOf(R.id.clock_fab, R.id.alarm_fab, R.id.timer_add).forEach { viewPager.findViewById<View>(it)?.isVisible = false }
    }
    Stopwatch.addUpdateListener(object : Stopwatch.UpdateListener {
        override fun onUpdate(totalTime: Long, lapTime: Long, useLongerMSFormat: Boolean) {}

        override fun onStateChanged(state: Stopwatch.State) {
            if (viewPager.currentItem == TAB_STOPWATCH_INDEX) {
                // the page updates its own buttons at first
                viewPager.post { showPage(viewPager.currentItem) }
            }
        }
    }.also { listener ->
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) = Stopwatch.removeUpdateListener(listener)
        })
    })
}

private fun GlassSheet.addFabKey(pager: View, fabId: Int, text: String) {
    val key = GlassButton(context).set(text, org.fossify.commons.R.drawable.ic_plus_vector, GlassKey.PRIMARY)
    key.setOnClickListener { pager.findViewById<View>(fabId)?.performClick() }
    addKeyRow(key to 1f, height = KEY_HEIGHT_BIG)
}

private fun GlassSheet.showStopwatchKeys(pager: View) {
    val state = Stopwatch.state
    fun key(textId: Int, iconId: Int, look: GlassKey, viewId: Int) =
        GlassButton(context).set(context.getString(textId), iconId, look).apply {
            setOnClickListener { pager.findViewById<View>(viewId)?.performClick() }
        }

    val toggle = when (state) {
        Stopwatch.State.RUNNING -> key(R.string.matte_pause, org.fossify.commons.R.drawable.ic_pause_vector, GlassKey.PRIMARY, R.id.stopwatch_play_pause)
        Stopwatch.State.PAUSED -> key(R.string.matte_resume, org.fossify.commons.R.drawable.ic_play_vector, GlassKey.PRIMARY, R.id.stopwatch_play_pause)
        else -> key(R.string.matte_start, org.fossify.commons.R.drawable.ic_play_vector, GlassKey.PRIMARY, R.id.stopwatch_play_pause)
    }
    val reset = key(R.string.matte_reset, org.fossify.commons.R.drawable.ic_restart_alt_vector, GlassKey.NORMAL, R.id.stopwatch_reset)
    when (state) {
        Stopwatch.State.RUNNING -> {
            val lap = key(R.string.lap, R.drawable.ic_stopwatch_vector, GlassKey.NORMAL, R.id.stopwatch_lap)
            addKeyRow(reset to 1f, lap to 1f, height = KEY_HEIGHT)
            addKeyRow(toggle to 1f, height = KEY_HEIGHT_BIG)
        }

        Stopwatch.State.PAUSED -> addKeyRow(reset to 1f, toggle to 1.5f, height = KEY_HEIGHT_BIG)
        else -> addKeyRow(toggle to 1f, height = KEY_HEIGHT_BIG)
    }
}

/** The time is a row like the time zones below it, the next alarm belongs to the title. */
fun FragmentClockBinding.applyMatteStyle() {
    val context = root.context
    val side = context.dp(SIDE)
    arrayOf<TextView>(clockTime, clockDate).forEach {
        it.gravity = android.view.Gravity.START
        it.updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(side, 0, side, 0) }
        it.includeFontPadding = false
    }
    clockTime.applyGlassText(CURRENT_SIZE, R.color.glass_bright)
    clockTime.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = context.dp(14) }
    clockDate.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    clockDate.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = context.dp(4) }
    clockAlarm.updateLayoutParams<ViewGroup.MarginLayoutParams> { height = 0 }
    timeZonesList.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = context.dp(10) }
    clockAlarm.doAfterTextChanged { text ->
        root.rootView.findViewById<MaterialToolbar>(R.id.main_toolbar)?.let {
            val alarm = text?.toString().orEmpty()
            it.applyGlassTitle(it.title, if (alarm.isEmpty()) "" else context.getString(R.string.matte_next_alarm, alarm))
        }
    }
}

private fun TextView.placeName(start: Int, end: Int, hasInfo: Boolean, infoId: Int) {
    includeFontPadding = false
    updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = 0
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        startToEnd = ConstraintLayout.LayoutParams.UNSET
        endToEnd = ConstraintLayout.LayoutParams.UNSET
        endToStart = end
        topToTop = ConstraintLayout.LayoutParams.PARENT_ID
        topToBottom = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = if (hasInfo) ConstraintLayout.LayoutParams.UNSET else ConstraintLayout.LayoutParams.PARENT_ID
        bottomToTop = if (hasInfo) infoId else ConstraintLayout.LayoutParams.UNSET
        verticalChainStyle = ConstraintLayout.LayoutParams.CHAIN_PACKED
        marginStart = start
        marginEnd = context.dp(12)
        topMargin = 0
        bottomMargin = 0
    }
    setPadding(0, 0, 0, 0)
}

private fun TextView.placeInfo(start: Int, nameId: Int) {
    includeFontPadding = false
    updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = 0
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        startToEnd = ConstraintLayout.LayoutParams.UNSET
        endToEnd = ConstraintLayout.LayoutParams.UNSET
        endToEnd = nameId
        topToTop = ConstraintLayout.LayoutParams.UNSET
        topToBottom = nameId
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        marginStart = start
        topMargin = context.dp(4)
    }
    setPadding(0, 0, 0, 0)
}

private fun Context.iconColor(isActive: Boolean) = if (isActive) getProperPrimaryColor() else getColor(R.color.glass_muted)

@Suppress("UNUSED_PARAMETER")
fun ItemAlarmBinding.applyMatteStyle(position: Int, count: Int) {
    val context = root.context
    root.applyGlassRow(ROW_HEIGHT)
    root.glassIcon(R.drawable.ic_alarm_vector, context.iconColor(alarmSwitch.isChecked))
    val start = context.dp(ROW_TEXT_START)
    alarmTime.applyGlassText(ROW_NAME_SIZE, if (alarmSwitch.isChecked) R.color.glass_bright else R.color.glass_text)
    alarmTime.placeName(start, alarmSwitch.id, hasInfo = true, infoId = alarmDays.id)
    if (alarmLabel.isVisible) {
        alarmDays.text = "${alarmDays.text}, ${alarmLabel.text}"
        alarmLabel.beGone()
    }
    alarmDays.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    alarmDays.placeInfo(start, alarmTime.id)
    alarmSwitch.applyGlassShape()
    alarmSwitch.setPadding(0, 0, 0, 0)
}

/** The icon starts and pauses the timer, a running one shows its progress. */
@Suppress("UNUSED_PARAMETER")
fun ItemTimerBinding.applyMatteStyle(timer: Timer, position: Int, count: Int) {
    val context = root.context
    val state = timer.state
    val isActive = state is TimerState.Running || state is TimerState.Paused
    root.applyGlassRow(ROW_HEIGHT)
    val start = context.dp(ROW_TEXT_START)

    val touch = context.dp(44)
    val iconPadding = context.dp(12)
    timerPlayPause.imageTintList = ColorStateList.valueOf(context.iconColor(state is TimerState.Running))
    timerPlayPause.setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
    root.clipToPadding = false
    timerPlayPause.updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = touch
        height = touch
        startToEnd = ConstraintLayout.LayoutParams.UNSET
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        endToStart = ConstraintLayout.LayoutParams.UNSET
        marginStart = 0
    }
    timerPlayPause.translationX = -iconPadding.toFloat()

    timerLabel.isVisible = true
    if (timer.label.isEmpty()) timerLabel.setText(R.string.timer)
    timerLabel.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    val info = root.findViewById(R.id.matte_info) ?: TextView(context).also {
        it.id = R.id.matte_info
        root.addView(it, ConstraintLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    info.isVisible = isActive
    info.text = context.getString(R.string.matte_timer_of, timer.seconds.getFormattedDuration())
    info.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    timerLabel.placeName(start, timerReset.id, hasInfo = isActive, infoId = info.id)
    info.placeInfo(start, timerLabel.id)

    timerReset.imageTintList = ColorStateList.valueOf(context.getColor(R.color.glass_muted))
    timerReset.setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
    timerReset.updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = touch
        height = touch
        startToEnd = ConstraintLayout.LayoutParams.UNSET
        endToStart = timerTime.id
        setMargins(0, 0, 0, 0)
        marginStart = 0
        marginEnd = 0
    }
    timerTime.applyGlassText(if (isActive) CURRENT_SIZE else ROW_NAME_SIZE, R.color.glass_text)
    timerTime.originalTextSize = timerTime.textSize
    if (state is TimerState.Running) timerTime.setTextColor(context.getProperPrimaryColor())
    timerTime.updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = ViewGroup.LayoutParams.WRAP_CONTENT
        startToStart = ConstraintLayout.LayoutParams.UNSET
        endToStart = timerDragHandle.id
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    }
    timerDragHandle.updateLayoutParams<ConstraintLayout.LayoutParams> { startToEnd = ConstraintLayout.LayoutParams.UNSET }

    val progress = root.findViewById(R.id.matte_progress) ?: ProgressLine(context).also {
        it.id = R.id.matte_progress
        root.addView(it, ConstraintLayout.LayoutParams(0, context.dp(3)).apply {
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        })
    }
    progress.isVisible = isActive
    val left = when (state) {
        is TimerState.Running -> state.tick
        is TimerState.Paused -> state.tick
        else -> 0L
    }
    progress.set(left / (timer.seconds * 1000f).coerceAtLeast(1f))
}

/** How much of a timer is left. */
class ProgressLine(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var value = 0f

    fun set(newValue: Float) {
        value = newValue.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = height / 2f
        paint.color = context.getColor(R.color.glass_key_action)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        paint.color = context.getProperPrimaryColor()
        canvas.drawRoundRect(0f, 0f, width * value, height.toFloat(), radius, radius, paint)
    }
}

@Suppress("UNUSED_PARAMETER")
fun ItemLapBinding.applyMatteStyle(position: Int, count: Int) {
    root.applyGlassRow(LAP_HEIGHT)
    arrayOf<TextView>(lapOrder, lapLapTime, lapTotalTime).forEach {
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_NAME_SIZE)
        it.updateLayoutParams<ConstraintLayout.LayoutParams> { bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID }
    }
}

@Suppress("UNUSED_PARAMETER")
fun ItemTimeZoneBinding.applyMatteStyle(position: Int, count: Int) {
    val context = root.context
    root.applyGlassRow(ROW_HEIGHT)
    timeZoneHolder.updateLayoutParams<FrameLayout.LayoutParams> {
        height = ViewGroup.LayoutParams.WRAP_CONTENT
        gravity = android.view.Gravity.CENTER_VERTICAL
    }
    timeZoneHolder.glassIcon(R.drawable.ic_clock_vector, context.iconColor(false))
    timeZoneTitle.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    timeZoneTitle.updateLayoutParams<ConstraintLayout.LayoutParams> { height = ViewGroup.LayoutParams.WRAP_CONTENT }
    timeZoneTitle.placeName(
        context.dp(ROW_TEXT_START), if (timeZoneDate.isVisible) timeZoneDate.id else timeZoneTime.id, hasInfo = false, infoId = 0
    )
    timeZoneTime.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    timeZoneDate.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    arrayOf(timeZoneTime, timeZoneDate).forEach { it.setPadding(0, 0, 0, 0) }
}

/** The buttons move to the glass, their hidden originals keep the logic. */
fun FragmentStopwatchBinding.applyMatteStyle(isRunning: Boolean) {
    val context = root.context
    arrayOf<ImageView>(stopwatchPlayPause, stopwatchReset, stopwatchLap).forEach {
        it.alpha = 0f
        it.updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = 1
            height = 1
            bottomMargin = 0
        }
    }
    val side = context.dp(SIDE)
    stopwatchTime.applyGlassText(CURRENT_SIZE, R.color.glass_bright)
    stopwatchTime.originalTextSize = stopwatchTime.textSize
    if (isRunning) stopwatchTime.setTextColor(context.getProperPrimaryColor())
    stopwatchTime.gravity = android.view.Gravity.START
    stopwatchTime.setPadding(side, context.dp(14), side, context.dp(14))
    stopwatchTime.updateLayoutParams<ConstraintLayout.LayoutParams> {
        topMargin = 0
        bottomMargin = 0
        goneBottomMargin = 0
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
    }
    stopwatchSortingIndicatorsHolder.setPadding(side, 0, side, 0)
    stopwatchList.updateLayoutParams<ConstraintLayout.LayoutParams> {
        bottomMargin = 0
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    }
}

/** The screen of a ringing alarm, only there the time stays big. */
fun ActivityAlarmBinding.applyMatteStyle(hasLabel: Boolean) {
    val context = root.context
    reminderTitle.applyGlassText(ROW_NAME_SIZE, if (hasLabel) R.color.glass_bright else R.color.glass_muted, isBold = hasLabel)
    reminderText.applyGlassText(RINGING_TIME_SIZE, R.color.glass_bright)
}
