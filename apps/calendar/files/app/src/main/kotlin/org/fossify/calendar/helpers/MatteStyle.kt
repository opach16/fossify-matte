package org.fossify.calendar.helpers

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.materialswitch.MaterialSwitch
import org.fossify.calendar.R
import org.fossify.calendar.activities.MainActivity
import org.fossify.calendar.databinding.ActivityEventBinding
import org.fossify.calendar.databinding.ActivityMainBinding
import org.fossify.calendar.databinding.ActivityTaskBinding
import org.fossify.calendar.databinding.EventListItemBinding
import org.fossify.calendar.databinding.FragmentMonthDayBinding
import org.fossify.calendar.extensions.config
import org.fossify.calendar.fragments.MyFragmentHolder
import org.fossify.calendar.models.Event
import org.fossify.calendar.models.ListEvent
import org.fossify.calendar.models.ListItem
import org.fossify.calendar.models.ListSectionDay
import org.fossify.calendar.models.ListSectionMonth
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beInvisible
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.views.MyRecyclerView
import org.joda.time.DateTime
import org.joda.time.Days
import org.joda.time.LocalDate

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val SIDE = 13
private const val MONTH_GAP = 26
private const val TITLE_SIDE = 4
private const val FORM_PADDING = 9
private const val DASH_RATIO = 0.35f
private const val DAY_RADIUS = 7f
private const val DAYS_IN_YEAR = 365
private const val CONTRAST_THRESHOLD = 0.3
private const val CONTRAST_DARK = 0xFF121212.toInt()

/** Where the number of a day ends inside of its cell. */
const val GLASS_DAY_BASELINE = 0.56f

fun Context.setupMatteCalendar() {
    setupMatteStyle()
    // the month together with the events below it by default, other views can be picked in the menu
    val prefs = getSharedPrefs()
    if (!prefs.contains(VIEW)) {
        prefs.edit { putInt(VIEW, MONTHLY_DAILY_VIEW) }
    }
    // the slider below the week would be covered by the glass, it can be turned on in the settings
    if (!prefs.contains(ALLOW_CUSTOMIZE_DAY_COUNT)) {
        prefs.edit { putBoolean(ALLOW_CUSTOMIZE_DAY_COUNT, false) }
    }
}

/** Replaces the function of the same name in commons, that one puts white texts on the orange too. */
fun Int.getContrastColor() =
    if (ColorUtils.calculateLuminance(this) > CONTRAST_THRESHOLD) CONTRAST_DARK else Color.WHITE

// ---------------------------------------------------------------- month

/** Same parameters as at Canvas.drawCircle, so that the calls in the views differ only by the name. */
fun Canvas.drawGlassSquare(x: Float, y: Float, radius: Float, paint: Paint) =
    drawRoundRect(x - radius, y - radius, x + radius, y + radius, radius / 2, radius / 2, paint)

fun Canvas.drawGlassDash(x: Float, y: Float, radius: Float, paint: Paint) =
    drawRect(x - radius, y - radius * DASH_RATIO, x + radius, y + radius * DASH_RATIO, paint)

/** The whole cell of a day, today is orange and the picked day only brighter. */
fun Canvas.drawGlassDay(context: Context, x: Float, y: Float, width: Float, height: Float, isActive: Boolean) {
    val gap = context.dp(1).toFloat()
    val radius = DAY_RADIUS * context.resources.displayMetrics.density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isActive) context.getProperPrimaryColor() else context.getColor(R.color.glass_key_on)
    }
    drawRoundRect(x + gap, y + gap, x + width - gap, y + height - gap, radius, radius, paint)
}

fun FragmentMonthDayBinding.applyMatteStyle() {
    // the place for the line of the second frame, see splitMonth
    monthDayViewDivider?.apply {
        beInvisible()
        updateLayoutParams<ViewGroup.LayoutParams> { height = root.context.dp(MONTH_GAP) }
        monthDayViewWrapper.updateLayoutParams<ConstraintLayout.LayoutParams> { bottomToTop = ConstraintLayout.LayoutParams.UNSET }
        monthDayListHolder.updateLayoutParams<ConstraintLayout.LayoutParams> {
            matchConstraintDefaultHeight = ConstraintLayout.LayoutParams.MATCH_CONSTRAINT_SPREAD
            matchConstraintPercentHeight = 1f
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        }
    }
    monthDaySelectedDayLabel.beGone()
}

fun FragmentMonthDayBinding.applyMattePlaceholder(selectedDayCode: String) {
    val context = root.context
    monthDayNoEventsPlaceholder.apply {
        val day = if (selectedDayCode.isEmpty()) {
            ""
        } else {
            context.getRelativeDay(Formatter.getLocalDateTimeFromCode(selectedDayCode).toLocalDate()) + ", "
        }
        text = (day + context.getString(R.string.matte_no_events)).replaceFirstChar { it.uppercase() }
        applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
        alpha = 1f
        setPadding(context.dp(SIDE), context.dp(SIDE), context.dp(SIDE), 0)
    }
}

/** The month and the events below it have their own frames. */
private fun GlassFrame.splitMonth(pages: View) {
    val divider = pages.findViewById<View>(R.id.month_day_view_divider)
    val list = pages.findViewById<View>(R.id.month_day_list_holder)
    if (divider == null || list == null) {
        splitTop = 0
        return
    }
    if (!list.isLaidOut) return
    val place = Rect()
    offsetDescendantRectToMyCoords(list, place)
    splitTop = place.top
}

/** The events of a month start with the ones that are not over yet, the older ones are above them. */
fun MyRecyclerView.scrollToUpcoming(items: List<ListItem>) {
    val index = items.indexOfFirst { it is ListEvent && !it.isPastEvent }
    if (index > 0) scrollToPosition(index)
}

// ---------------------------------------------------------------- main screen

/** The views are in the line of the frame and the month in its first row, the search and new events below it. */
fun ActivityMainBinding.setupMatteGlass(activity: MainActivity) {
    swipeRefreshLayout.updateLayoutParams<ConstraintLayout.LayoutParams> {
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    }

    val sheet = mainCoordinator.addGlassSheet(calendarCoordinator)
    val header = mainMenu.setupGlassHeader("", sheet)
    sheet.frame.secondTitle.setText(R.string.matte_events)
    val heading = sheet.frame.addHeading()
    heading.setOnClickListener { activity.showGoToDateDialog() }
    val views = listOf(MONTHLY_DAILY_VIEW, WEEKLY_VIEW, EVENTS_LIST_VIEW)
    val names = listOf(R.string.matte_month, R.string.matte_week_view, R.string.matte_list).map { activity.getString(it) }
    val filters = GlassFilters(activity, names) { activity.changeView(views[it]) }
    mainMenu.addGlassFilters(filters)

    (quickCalendarFilter.parent as ViewGroup).removeView(quickCalendarFilter)
    sheet.addView(quickCalendarFilter, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    header.addSearchAction(activity.getString(R.string.matte_new)) { fabEventLabel.performClick() }
        .contentDescription = activity.getString(R.string.new_event)
    val task = header.addSearchAction(activity.getString(R.string.task)) { fabTaskLabel.performClick() }
    task.contentDescription = activity.getString(R.string.new_task)
    task.setTextColor(activity.glassColor(R.color.glass_muted))

    // the list of a day, and the results of the search
    sheet.addSelection(
        activity, header.searchRow, listOf(
            listOf(GlassVerb(R.id.cab_share, activity.getString(R.string.matte_share), GlassKey.PRIMARY)),
            listOf(GlassVerb(R.id.cab_delete, activity.getString(R.string.matte_delete), GlassKey.DELETE)),
        )
    )
    val menu = mainMenu.requireToolbar().menu
    val today = sheet.frame.addAction(activity.getString(org.fossify.commons.R.string.today)) {
        menu.performIdentifierAction(R.id.go_to_today, 0)
    }
    // the menu stays the last one
    (today.parent as ViewGroup).apply {
        removeView(today)
        addView(today, 0)
    }

    var selected = -2
    root.viewTreeObserver.addOnPreDrawListener {
        // the fragments paint their own background
        fragmentsHolder.children.forEach {
            val color = (it.background as? ColorDrawable)?.color
            if (color == activity.getColor(R.color.matte_background) && activity.hasGlass()) it.background = null
        }
        calendarFab.isVisible = false
        task.isVisible = activity.config.allowCreatingTasks
        today.isVisible = menu.findItem(R.id.go_to_today).isVisible

        val fragment = activity.supportFragmentManager.findFragmentById(R.id.fragments_holder) as? MyFragmentHolder
        val view = fragment?.viewType ?: activity.config.storedView
        val index = if (view == MONTHLY_VIEW) 0 else views.indexOf(view)
        if (index != selected) {
            selected = index
            filters.select(index)
        }
        sheet.frame.splitMonth(fragmentsHolder)
        heading.showDate(view, fragment?.getCurrentDate())
        true
    }
}

/** Called before every frame, so the texts are set only when they are different. */
private fun GlassHeading.showDate(view: Int, date: DateTime?) {
    val now = DateTime()
    val shown = date ?: now
    val text = if (view == YEARLY_VIEW) {
        shown.year.toString()
    } else {
        "${Formatter.getMonthName(context, shown.monthOfYear)} ${shown.year}".replaceFirstChar { it.uppercase() }
    }

    val isThisMonth = shown.year == now.year && shown.monthOfYear == now.monthOfYear
    val week = when (view) {
        // the fourth day of a week decides about its number
        WEEKLY_VIEW -> shown.plusDays(3).weekOfWeekyear
        DAILY_VIEW -> shown.weekOfWeekyear
        YEARLY_VIEW -> 0
        else -> if (isThisMonth) now.weekOfWeekyear else 0
    }
    set(text, if (week == 0) "" else context.getString(R.string.matte_week, week))
}

// ---------------------------------------------------------------- events

private fun Context.getRelativeDay(date: LocalDate): String {
    val today = LocalDate.now()
    val days = Days.daysBetween(today, date).days
    return when {
        days == 0 -> getString(org.fossify.commons.R.string.today).lowercase()
        days == 1 -> getString(org.fossify.commons.R.string.tomorrow).lowercase()
        days in 2..6 -> date.toString("EEEE")
        days < -DAYS_IN_YEAR / 2 || days > DAYS_IN_YEAR / 2 -> date.toString("d MMMM yyyy")
        else -> date.toString("EEEE, d MMMM")
    }
}

/** The day is a part of every row, only the months stay as headings. */
fun View.applyMatteStyle(item: ListItem, isPrintVersion: Boolean) {
    when (item) {
        is ListSectionDay -> {
            setPadding(0, 0, 0, 0)
            updateLayoutParams<ViewGroup.LayoutParams> { height = 0 }
        }

        is ListSectionMonth -> (this as TextView).apply {
            isAllCaps = false
            applyGlassText(ROW_INFO_SIZE, R.color.glass_muted, isBold = true)
            setPadding(context.dp(SIDE), context.dp(SIDE), context.dp(SIDE), context.dp(4))
        }

        is ListEvent -> EventListItemBinding.bind(this)
            .applyMatteEvent(item.startTS, item.endTS, item.isAllDay, item.isTask, item.color, item.location, isPrintVersion)
    }
}

fun View.applyMatteStyle(event: Event, isPrintVersion: Boolean) = EventListItemBinding.bind(this)
    .applyMatteEvent(event.startTS, event.endTS, event.getIsAllDay(), event.isTask(), event.color, event.location, isPrintVersion)

private fun EventListItemBinding.applyMatteEvent(
    startTS: Long,
    endTS: Long,
    isAllDay: Boolean,
    isTask: Boolean,
    color: Int,
    location: String,
    isPrintVersion: Boolean,
) {
    val context = root.context
    val row = eventItemTitle.parent as ConstraintLayout
    if (eventItemColorBar.isVisible) {
        // only once, the views are recycled
        root.foreground = null
        root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = 0
            marginEnd = 0
            bottomMargin = 0
        }
        row.applyGlassRow(GLASS_ROW_DOUBLE)
        row.background = null
        root.background = context.glassRowBackground()
        eventItemColorBar.beGone()
        placeEventTexts()
    }
    eventItemTaskImage.beGone()
    // the adapters change this margin at every bind because of the icon for tasks
    eventItemTitle.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = context.dp(ROW_TEXT_START) }

    // the adapters decide which events are dimmed and which ones are going on
    val primaryColor = context.getProperPrimaryColor()
    val titleColor = eventItemTitle.currentTextColor
    val isActive = titleColor == primaryColor
    row.alpha = Color.alpha(titleColor) / 255f

    val start = Formatter.getDateFromTS(startTS)
    val end = Formatter.getDateFromTS(endTS)
    val days = context.getRelativeDay(start) + if (start == end) "" else " – ${context.getRelativeDay(end)}"
    val extra = when {
        !context.config.displayDescription -> ""
        location.isNotEmpty() -> location
        else -> eventItemDescription.text.toString()
    }
    eventItemDescription.isVisible = true
    eventItemDescription.text = listOf(days, extra).filter { it.isNotEmpty() }.joinToString(", ")
    eventItemTime.text = if (isAllDay) {
        context.getString(R.string.all_day).lowercase()
    } else {
        Formatter.getTimeFromTS(context, startTS)
    }

    eventItemTitle.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    eventItemTitle.includeFontPadding = false
    arrayOf(eventItemDescription, eventItemTime).forEach {
        it.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
        it.setTextColor(context.glassMutedInRow())
        it.includeFontPadding = false
        it.alpha = 1f
    }
    if (isPrintVersion) {
        arrayOf(eventItemTitle, eventItemDescription, eventItemTime).forEach { it.setTextColor(CONTRAST_DARK) }
    }

    val iconColor = when {
        color != primaryColor -> color
        isActive || start <= LocalDate.now() && end >= LocalDate.now() -> primaryColor
        else -> context.glassColor(R.color.glass_muted)
    }
    if (!isPrintVersion && iconColor != context.glassColor(R.color.glass_muted)) eventItemTime.setTextColor(iconColor)
    if (isTask) {
        val isDone = eventItemTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG != 0
        eventItemTitle.text = TextUtils.concat(if (isDone) "[x] " else "[ ] ", eventItemTitle.text)
    }
}

private fun EventListItemBinding.placeEventTexts() {
    val parent = ConstraintLayout.LayoutParams.PARENT_ID
    val unset = ConstraintLayout.LayoutParams.UNSET
    val start = root.context.dp(ROW_TEXT_START)
    val gap = root.context.dp(10)
    eventItemTime.updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = ViewGroup.LayoutParams.WRAP_CONTENT
        startToEnd = unset
        topToBottom = unset
        endToEnd = parent
        topToTop = parent
        bottomToBottom = parent
        marginStart = 0
    }
    eventItemTitle.updateLayoutParams<ConstraintLayout.LayoutParams> {
        startToEnd = unset
        endToEnd = unset
        startToStart = parent
        endToStart = eventItemTime.id
        topToTop = parent
        bottomToTop = eventItemDescription.id
        verticalChainStyle = ConstraintLayout.LayoutParams.CHAIN_PACKED
        marginEnd = gap
    }
    eventItemDescription.updateLayoutParams<ConstraintLayout.LayoutParams> {
        startToEnd = unset
        endToEnd = unset
        startToStart = parent
        endToStart = eventItemTime.id
        topToBottom = eventItemTitle.id
        bottomToBottom = parent
        marginStart = start
        marginEnd = gap
        topMargin = root.context.dp(3)
    }
    arrayOf(eventItemTitle, eventItemDescription, eventItemTime).forEach { it.setPadding(0, 0, 0, 0) }
}

// ---------------------------------------------------------------- forms

private class FormRow(val icon: ImageView?, val content: View, vararg val ends: View, val canChange: Boolean = false)

fun ActivityEventBinding.applyMatteStyle() {
    val hadFocus = eventTitle.hasFocus()
    eventTimeImage.setImageResource(R.drawable.ic_calendar_vector)
    eventHolder.applyMatteForm(
        FormRow(eventTimeImage, eventStartDate, eventStartTime),
        FormRow(null, eventEndDate, eventEndTime),
        FormRow(root.context.formIcon(R.drawable.ic_matte_sun), eventAllDayHolder),
        FormRow(eventTimeZoneImage, eventTimeZone),
        FormRow(root.context.formIcon(org.fossify.commons.R.drawable.ic_place_vector), eventLocation, eventShowOnMap),
        FormRow(eventReminderImage, eventReminder1, eventReminder1Type),
        FormRow(null, eventReminder2, eventReminder2Type),
        FormRow(null, eventReminder3, eventReminder3Type),
        FormRow(eventRepetitionImage, eventRepetition, canChange = true),
        FormRow(null, eventRepetitionRuleHolder),
        FormRow(null, eventRepetitionLimitHolder),
        FormRow(eventCalendarImage, eventCalendarHolder, canChange = true),
        FormRow(eventColorImage, eventColorHolder),
        FormRow(root.context.formIcon(R.drawable.ic_matte_text), eventDescription),
        FormRow(eventAttendeesImage, eventAttendeesHolder),
        FormRow(eventStatusImage, eventStatus),
        FormRow(eventAccessLevelImage, eventAccessLevel),
        FormRow(eventAvailabilityImage, eventAvailability),
    )
    eventAllDay.applyGlassShape()
    eventCalendarSubtitle.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    eventTimeImage.colorFilter = null
    eventTimeImage.imageTintList = ColorStateList.valueOf(root.context.getProperPrimaryColor())
    eventCoordinator.addFormGlass(eventNestedScrollview, eventTitle, hadFocus, eventToolbar)
}

fun ActivityTaskBinding.applyMatteStyle() {
    val hadFocus = taskTitle.hasFocus()
    taskTimeImage.setImageResource(R.drawable.ic_calendar_vector)
    taskHolder.applyMatteForm(
        FormRow(taskTimeImage, taskDate, taskTime),
        FormRow(root.context.formIcon(R.drawable.ic_matte_sun), taskAllDayHolder),
        FormRow(taskReminderImage, taskReminder1),
        FormRow(null, taskReminder2),
        FormRow(null, taskReminder3),
        FormRow(taskRepetitionImage, taskRepetition, canChange = true),
        FormRow(null, taskRepetitionRuleHolder),
        FormRow(null, taskRepetitionLimitHolder),
        FormRow(calendarImage, calendarHolder, canChange = true),
        FormRow(taskColorImage, taskColorHolder),
        FormRow(root.context.formIcon(R.drawable.ic_matte_text), taskDescription),
    )
    taskAllDay.applyGlassShape()
    calendarSubtitle.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    taskTimeImage.colorFilter = null
    taskTimeImage.imageTintList = ColorStateList.valueOf(root.context.getProperPrimaryColor())

    // the original button stays in an empty holder, it knows when it is available and what it does
    val holder = FrameLayout(root.context).apply { addView(toggleMarkComplete) }
    taskCoordinator.addView(holder, ViewGroup.LayoutParams(0, 0))
    val done = GlassButton(root.context)
    done.setOnClickListener { toggleMarkComplete.performClick() }
    taskCoordinator.addFormGlass(taskNestedScrollview, taskTitle, hadFocus, taskToolbar, done)
    done.isVisible = false
    root.viewTreeObserver.addOnGlobalLayoutListener {
        done.isVisible = toggleMarkComplete.isVisible
        val text = toggleMarkComplete.text.toString()
        if (done.contentDescription != text) done.set(text, 0, GlassKey.NORMAL)
    }
}

/** The day comes first here, the original starts with the name of the month. */
fun getGlassDate(date: DateTime): String = date.toString(if (date.year == DateTime().year) "EEE, d MMMM" else "EEE, d MMMM yyyy")

private fun Context.formIcon(drawableId: Int) = ImageView(this).apply { setImageResource(drawableId) }

/** The parts of the form become plain rows, the dividers between them are not used anymore. */
private fun RelativeLayout.applyMatteForm(vararg rows: FormRow) {
    removeAllViews()
    val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    addView(column, RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val holders = rows.map { row ->
        val holder = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(GLASS_ROW)
            setPadding(context.dp(SIDE), 0, context.dp(SIDE), 0)
        }
        row.icon?.apply {
            setPadding(0, 0, 0, 0)
            colorFilter = null
            imageTintList = ColorStateList.valueOf(context.glassColor(R.color.glass_muted))
            holder.addView(this, LinearLayout.LayoutParams(context.dp(20), context.dp(20)))
        }
        holder.addView(row.content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(if (row.icon == null) ICON_TEXT_START else ICON_TEXT_START - 20)
        })
        row.content.applyFormTexts(isRoot = true)
        row.ends.forEach {
            if (it is TextView) {
                it.applyFormTexts(isRoot = true)
                holder.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            } else {
                it.setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
                holder.addView(it, LinearLayout.LayoutParams(context.dp(36), context.dp(36)))
            }
        }
        if (row.canChange) {
            val change = TextView(context).apply {
                setText(R.string.matte_change)
                applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
                setPadding(context.dp(10), context.dp(FORM_PADDING), 0, context.dp(FORM_PADDING))
                setOnClickListener { row.content.performClick() }
            }
            holder.addView(change)
        }
        column.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        holder to row.content
    }
    viewTreeObserver.addOnGlobalLayoutListener {
        holders.forEach { (holder, content) -> holder.isVisible = content.isVisible }
    }
}

private fun View.applyFormTexts(isRoot: Boolean) {
    if (isRoot) {
        setPadding(0, context.dp(FORM_PADDING), 0, context.dp(FORM_PADDING))
    } else {
        (layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
            marginStart = 0
            marginEnd = 0
        }
        if (this !is ImageView) setPadding(0, 0, 0, 0)
    }
    when (this) {
        is MaterialSwitch -> {
            typeface = context.glassFont()
            setTextColor(context.glassColor(R.color.glass_bright))
        }

        is TextView -> {
            if (this is EditText) {
                background = null
                setHintTextColor(context.glassColor(R.color.glass_muted))
            }
            applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
        }

        is ViewGroup -> children.forEach { it.applyFormTexts(isRoot = false) }
    }
}

/** The title is the first thing to write, so it is next to the keyboard together with the word for saving. */
private fun ViewGroup.addFormGlass(content: View, title: EditText, hadFocus: Boolean, toolbar: MaterialToolbar, vararg keys: View) {
    val sheet = addGlassSheet(content)
    toolbar.menu.findItem(R.id.save).isVisible = false
    sheet.frame.takeToolbar(toolbar) { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
    (title.parent as? ViewGroup)?.removeView(title)
    title.applyFormTexts(isRoot = true)
    title.applyGlassCursor(title.hint?.toString().orEmpty())
    title.setPadding(context.dp(9), 0, 0, 0)
    val save = context.glassWord(context.getString(org.fossify.commons.R.string.save), context.getProperPrimaryColor()) {
        toolbar.menu.performIdentifierAction(R.id.save, 0)
    }
    save.id = R.id.save
    val fullHeight = ViewGroup.LayoutParams.MATCH_PARENT
    val row = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(14), 0, context.dp(6), 0)
        background = context.glassKeyBackground(GlassKey.NORMAL)
        addView(context.glassPrompt(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, fullHeight))
        addView(title, LinearLayout.LayoutParams(0, fullHeight, 1f))
        addView(save, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, fullHeight))
    }
    sheet.addView(row, LinearLayout.LayoutParams(fullHeight, context.dp(GLASS_ROW_HEIGHT)).apply {
        setMargins(context.dp(TITLE_SIDE), 0, context.dp(TITLE_SIDE), 0)
    })
    keys.forEach { sheet.addKeyRow(it to 1f) }
    if (hadFocus) title.requestFocus()
}
