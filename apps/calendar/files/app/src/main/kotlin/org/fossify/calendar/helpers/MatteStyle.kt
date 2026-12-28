package org.fossify.calendar.helpers

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import org.fossify.calendar.R
import org.fossify.calendar.databinding.ActivityEventBinding
import org.fossify.calendar.databinding.ActivityTaskBinding
import org.fossify.calendar.databinding.FragmentMonthDayBinding
import org.fossify.calendar.extensions.getEventListItems
import org.fossify.calendar.models.Event
import org.fossify.calendar.models.ListEvent
import org.fossify.calendar.models.ListItem
import org.fossify.calendar.models.ListSectionDay
import org.fossify.calendar.models.ListSectionMonth
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.helpers.FontHelper
import org.joda.time.DateTime

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val ROW_PADDING = 4
private const val FORM_GAP = 12
private const val FORM_FIELD_PADDING = 8
private const val DASH_RATIO = 0.45f
private const val MONTH_LABEL_RATIO = 1.1f
private const val CONTRAST_THRESHOLD = 0.3
private const val CONTRAST_DARK = 0xFF121212.toInt()

fun Context.setupMatteCalendar() {
    setupMatteStyle()
    // the month together with the events below it by default, other views can be picked in the menu
    val prefs = getSharedPrefs()
    if (!prefs.contains(VIEW)) {
        prefs.edit { putInt(VIEW, MONTHLY_DAILY_VIEW) }
    }
}

/** Replaces the function of the same name in commons, that one puts white texts on the orange too. */
fun Int.getContrastColor() =
    if (ColorUtils.calculateLuminance(this) > CONTRAST_THRESHOLD) CONTRAST_DARK else Color.WHITE

/** Same parameters as at Canvas.drawCircle, so that the calls in the views differ only by the name. */
fun Canvas.drawMatteSquare(x: Float, y: Float, radius: Float, paint: Paint) =
    drawRect(x - radius, y - radius, x + radius, y + radius, paint)

fun Canvas.drawMatteDash(x: Float, y: Float, radius: Float, paint: Paint) =
    drawRect(x - radius, y - radius * DASH_RATIO, x + radius, y + radius * DASH_RATIO, paint)

private fun Context.getMatteDayLabel(dayCode: String) = if (dayCode == Formatter.getTodayCode()) {
    getString(org.fossify.commons.R.string.today)
} else {
    Formatter.getDateDayTitle(dayCode)
}

/** The events of a single selected day have a section too, it is used as the label of their frame. */
fun Context.getMatteListItems(events: List<Event>, selectedDayCode: String): ArrayList<ListItem> {
    if (selectedDayCode.isEmpty()) {
        return getEventListItems(events, addSectionDays = true, addSectionMonths = false)
    }

    val items = getEventListItems(events, addSectionDays = false, addSectionMonths = false)
    if (items.isNotEmpty()) {
        val isToday = selectedDayCode == Formatter.getTodayCode()
        items.add(0, ListSectionDay(Formatter.getDateDayTitle(selectedDayCode), selectedDayCode, isToday, false))
    }
    return items
}

/** All events of a day share one frame, the row with the name of the day is replaced by its label. */
fun View.applyMatteStyle(items: List<ListItem>, position: Int) {
    val item = items[position]
    if (item is ListSectionDay) {
        (this as TextView).text = ""
        setPadding(0, 0, 0, 0)
        updateLayoutParams<ViewGroup.LayoutParams> { height = 0 }
    } else if (item is ListSectionMonth) {
        (this as TextView).typeface = FontHelper.getTypeface(context)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.getTextSize() * MONTH_LABEL_RATIO)
    }

    if (item !is ListEvent) {
        return
    }

    var start = position
    while (start > 0 && items[start - 1] is ListEvent) start--
    var end = position
    while (end < items.lastIndex && items[end + 1] is ListEvent) end++
    val section = items.getOrNull(start - 1) as? ListSectionDay
    applyMatteEventStyle(
        label = section?.let { context.getMatteDayLabel(it.code) }.orEmpty(),
        isActive = section?.isToday == true,
        position = position - start,
        count = end - start + 1,
    )
}

fun View.applyMatteStyle(dayCode: String, position: Int, count: Int) = applyMatteEventStyle(
    label = context.getString(R.string.events),
    isActive = dayCode == Formatter.getTodayCode(),
    position = position,
    count = count,
)

private fun View.applyMatteEventStyle(label: String, isActive: Boolean, position: Int, count: Int) {
    val isFirst = position == 0
    val isLast = position == count - 1
    val frame = FrameDrawable(
        context = context,
        label = label,
        endText = count.toString(),
        isActive = isActive,
        isFirst = isFirst,
        isLast = isLast,
        hasDivider = true,
    )
    val gap = if (isFirst) context.dp(SECTION_GAP) else 0
    val top = if (isFirst) gap + frame.contentOffset else 0
    foreground = InsetDrawable(frame, 0, gap, 0, 0)
    setPadding(0, top, 0, 0)
    (this as ViewGroup).getChildAt(0).setPadding(0, context.dp(ROW_PADDING), 0, context.dp(ROW_PADDING))
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        marginStart = context.dp(FRAME_MARGIN)
        marginEnd = context.dp(FRAME_MARGIN)
        bottomMargin = 0
    }
}

fun FragmentMonthDayBinding.applyMatteStyle(dayCode: String, onLabelClick: () -> Unit) {
    val context = root.context
    val month = Formatter.getDateTimeFromCode(dayCode)
    val now = DateTime()
    val isThisMonth = month.year == now.year && month.monthOfYear == now.monthOfYear
    monthDaySelectedDayLabel.beGone()
    monthDayFrame.background = FrameDrawable(
        context = context,
        label = "${Formatter.getMonthName(context, month.monthOfYear)} ${month.year}",
        endText = if (isThisMonth) context.getString(R.string.matte_week, now.weekOfWeekyear) else "",
    )
    monthDayFrame.setOnClickListener { onLabelClick() }
}

fun FragmentMonthDayBinding.applyMattePlaceholder(selectedDayCode: String) {
    val context = root.context
    monthDayNoEventsPlaceholder.apply {
        val label = if (selectedDayCode.isEmpty()) {
            context.getString(R.string.events)
        } else {
            context.getMatteDayLabel(selectedDayCode)
        }
        val frame = FrameDrawable(context, label, "0", selectedDayCode == Formatter.getTodayCode())
        background = frame
        setPadding(context.dp(FRAME_PADDING), frame.contentOffset + context.dp(FORM_FIELD_PADDING), context.dp(FRAME_PADDING), context.dp(FORM_GAP))
    }
}

fun ActivityEventBinding.applyMatteStyle() {
    eventHolder.applyMatteForm(
        innerDividers = listOf(eventTimeZoneDivider, calendarDivider),
        FormGroup(org.fossify.commons.R.string.title, eventTitle, isActive = true),
        FormGroup(R.string.location, eventLocation, eventShowOnMap),
        FormGroup(R.string.description, eventDescription),
        FormGroup(R.string.matte_when, eventAllDayHolder, eventStartDate, eventEndDate, eventTimeZone),
        FormGroup(R.string.reminders, eventReminder1, eventReminder2, eventReminder3),
        FormGroup(R.string.repetition, eventRepetition, eventRepetitionRuleHolder, eventRepetitionLimitHolder),
        FormGroup(R.string.matte_attendees, eventAttendeesHolder),
        FormGroup(R.string.matte_status, eventStatus),
        FormGroup(R.string.matte_visibility, eventAccessLevel),
        FormGroup(R.string.matte_availability, eventAvailability),
        FormGroup(R.string.matte_calendar, eventCalendarHolder, eventColorHolder),
    )
}

fun ActivityTaskBinding.applyMatteStyle() {
    taskHolder.applyMatteForm(
        innerDividers = listOf(calendarDivider),
        FormGroup(org.fossify.commons.R.string.title, taskTitle, isActive = true),
        FormGroup(R.string.description, taskDescription),
        FormGroup(R.string.matte_when, taskAllDayHolder, taskDate, taskTime),
        FormGroup(R.string.reminders, taskReminder1, taskReminder2, taskReminder3),
        FormGroup(R.string.repetition, taskRepetition, taskRepetitionRuleHolder, taskRepetitionLimitHolder),
        FormGroup(R.string.matte_calendar, calendarHolder, taskColorHolder),
    )
}

private class FormGroup(val labelId: Int, vararg val views: View, val isActive: Boolean = false)

/** The lines between the parts of the form become gaps, the frames are drawn around the parts that are visible. */
private fun RelativeLayout.applyMatteForm(innerDividers: List<View>, vararg groups: FormGroup) {
    val frames = groups.map { it to FrameDrawable(context, context.getString(it.labelId), isActive = it.isActive) }
    val gap = frames.first().second.contentOffset + context.dp(FORM_GAP)

    val dividerHeight = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.divider_height)
    children.filter { it is ImageView && it.layoutParams.height == dividerHeight }.forEach { divider ->
        divider.background = null
        divider.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            height = if (divider in innerDividers) 0 else gap
            topMargin = 0
            bottomMargin = 0
        }
    }

    groups.flatMap { it.views.toList() }.filterIsInstance<EditText>().forEach { field ->
        // the label of the frame says the same, the hint stays there for screen readers
        field.setHintTextColor(Color.TRANSPARENT)
        field.background = null
        field.setPadding(context.dp(FRAME_INNER_MARGIN), context.dp(FORM_FIELD_PADDING), 0, context.dp(FORM_FIELD_PADDING))
        field.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = gap }
    }

    // the highlight of a pressed row stays inside of the frame
    groups.flatMap { it.views.toList() }
        .filter { it !is EditText && it.layoutParams.width == ViewGroup.LayoutParams.MATCH_PARENT }
        .forEach { row -> row.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginEnd = context.dp(FRAME_MARGIN + 1) } }

    background = FormDrawable(frames, context.dp(FRAME_MARGIN))
    viewTreeObserver.addOnGlobalLayoutListener { invalidate() }
}

private class FormDrawable(
    private val frames: List<Pair<FormGroup, FrameDrawable>>,
    private val margin: Int,
) : Drawable() {
    override fun draw(canvas: Canvas) {
        frames.forEach { (group, frame) ->
            val views = group.views.filter { it.isVisible }
            if (views.isNotEmpty()) {
                frame.setBounds(
                    bounds.left + margin,
                    views.minOf { it.top } - frame.contentOffset,
                    bounds.right - margin,
                    views.maxOf { it.bottom },
                )
                frame.draw(canvas)
            }
        }
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
