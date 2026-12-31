package org.fossify.phone.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.provider.CallLog.Calls
import android.telephony.TelephonyManager
import android.text.SpannableStringBuilder
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.formatTime
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.isDefaultDialer
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.performHapticFeedback
import org.fossify.commons.helpers.KeypadHelper
import org.fossify.commons.models.contacts.Contact
import org.fossify.phone.R
import org.fossify.phone.activities.SimpleActivity
import org.fossify.phone.databinding.ActivityCallBinding
import org.fossify.phone.databinding.ActivityDialpadBinding
import org.fossify.phone.databinding.ActivityMainBinding
import org.fossify.phone.databinding.DialpadBinding
import org.fossify.phone.databinding.ItemRecentCallBinding
import org.fossify.phone.extensions.areMultipleSIMsAvailable
import org.fossify.phone.extensions.config
import org.fossify.phone.extensions.getDayCode
import org.fossify.phone.extensions.startAddContactIntent
import org.fossify.phone.extensions.startCallWithConfirmationCheck
import org.fossify.phone.models.RecentCall

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val SIDE = 13
private const val SCROLLER_PADDING = 36
private const val TIME_WIDTH = 96
private const val DIGIT_SIZE = 20f
private const val LETTERS_SIZE = 10f
private const val NUMBER_SIZE = 26f
private const val CALLER_SIZE = 24f
private const val CALLER_INFO_SIZE = 16f
private const val ERASE_WEIGHT = 0.5f
private const val SCROLLER_WIDTH = 32
private const val THUMB_WIDTH = 56
private const val VERBS_SIDE = 4
private const val WEEK_DAYS = 6
private const val SECRET_CODE_LENGTH = 8
private const val CLEAR_DELAY = 1000L
private const val DISABLED_ALPHA = 0.45f
private const val OFF_SCREEN = 100_000f

private val dialableRegex = "[0-9+*#,; ()./-]+".toRegex()
private val groupedRegex = " \\(\\d+\\)$".toRegex()

// ---------------------------------------------------------------- main screen

/** The tabs are in the line of the frame, the search and the number keys below it. The keys open with a tap. */
fun ActivityMainBinding.setupMatteGlass(activity: SimpleActivity) {
    val context = root.context
    viewPager.updateLayoutParams<ConstraintLayout.LayoutParams> {
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    }
    val sheet = mainHolder.addGlassSheet(viewPager)
    val header = mainMenu.setupGlassHeader(context.getString(R.string.matte_phone), sheet)
    mainMenu.addGlassTabs(mainTabsHolder)
    val field = mainMenu.binding.topToolbarSearch
    root.viewTreeObserver.addOnGlobalLayoutListener {
        viewPager.children.forEach {
            it.raiseGlassLink(R.id.fragment_placeholder_2)
            it.raiseGlassLink(R.id.recents_placeholder_2)
        }
    }

    fun number() = field.text.toString().trim().takeIf { it.isNotEmpty() && dialableRegex.matches(it) }

    // typing with these keys must not open the keyboard of the system
    fun type(text: String) {
        field.setText(text)
        field.setSelection(field.text?.length ?: 0)
        if (text.isEmpty()) {
            if (mainMenu.isSearchOpen) mainMenu.closeSearch()
        } else {
            // the back button clears the number then
            mainMenu.isSearchOpen = true
            mainMenu.binding.topToolbarSearchIcon.setImageResource(org.fossify.commons.R.drawable.ic_arrow_left_vector)
        }
    }

    fun call(forceSimSelector: Boolean) {
        val number = number()
        if (number != null) {
            activity.startCallWithConfirmationCheck(recipient = number, name = number, forceSimSelector = forceSimSelector)
            root.postDelayed({ type("") }, CLEAR_DELAY)
        } else if (field.text.isNullOrEmpty()) {
            RecentsHelper(activity).getRecentCalls(queryLimit = 1) { calls ->
                val last = calls.firstOrNull()?.phoneNumber
                if (!last.isNullOrEmpty()) activity.runOnUiThread { type(last) }
            }
        }
    }

    val addNumber = context.glassWord(context.getString(R.string.matte_add), context.getProperPrimaryColor()) {
        number()?.let(activity::startAddContactIntent)
    }
    addNumber.contentDescription = context.getString(org.fossify.commons.R.string.add_number_to_contact)
    addNumber.isVisible = false
    // before the word that ends the search
    header.searchRow.addView(
        addNumber, header.searchRow.childCount - 1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )

    val keypad = DialpadBinding.inflate(LayoutInflater.from(context), sheet, false)
    keypad.applyMatteKeys()
    if (context.config.hideDialpadNumbers) keypad.hideNumbers()
    keypad.setupKeys(activity, { field.text.toString() }, ::type)
    keypad.root.setPadding(keypad.root.paddingLeft, context.dp(3), keypad.root.paddingRight, 0)
    sheet.addView(keypad.root)

    val call = GlassButton(context).set(context.getString(R.string.matte_dial), 0, GlassKey.FILLED)
    call.setOnClickListener { call(forceSimSelector = false) }
    call.setOnLongClickListener {
        val hasChoice = activity.areMultipleSIMsAvailable() && number() != null
        if (hasChoice) call(forceSimSelector = true)
        hasChoice
    }
    val erase = GlassButton(context).set(context.getString(R.string.matte_erase), 0, GlassKey.NORMAL)
    erase.setOnClickListener { type(field.text.toString().dropLast(1)) }
    erase.setOnLongClickListener { type(""); true }
    var isKeypadOpen = false
    val close = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            type("")
            isKeypadOpen = false
            remove()
            root.requestLayout()
        }
    }
    val hide = GlassButton(context).set(context.getString(R.string.matte_hide_keys), 0, GlassKey.NORMAL)
    hide.setOnClickListener { close.handleOnBackPressed() }
    val callRow = sheet.addKeyRow(hide to ERASE_WEIGHT, call to 1f, erase to ERASE_WEIGHT)
    val open = header.addSearchAction(context.getString(R.string.matte_keypad)) {
        isKeypadOpen = true
        activity.hideKeyboard()
        activity.onBackPressedDispatcher.addCallback(close)
        root.requestLayout()
    }
    open.id = R.id.matte_keypad

    var isSelecting = false
    val message = GlassVerb(R.id.cab_send_sms, context.getString(R.string.matte_message), GlassKey.PRIMARY)
    val delete = GlassVerb(R.id.cab_delete, context.getString(R.string.matte_delete), GlassKey.DELETE)
    val remove = GlassVerb(R.id.cab_remove, context.getString(R.string.matte_delete), GlassKey.DELETE)
    val details = GlassVerb(R.id.cab_view_details, context.getString(R.string.matte_details))
    val add = GlassVerb(R.id.cab_add_number, context.getString(R.string.matte_add))
    val verbs = GlassVerbs(context)
    sheet.addView(verbs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        setMargins(context.dp(VERBS_SIDE), 0, context.dp(VERBS_SIDE), 0)
    })
    activity.setupGlassSelection(sheet.frame, verbs, listOf(listOf(message), listOf(details, add), listOf(delete, remove))) { isShown ->
        isSelecting = isShown
        header.searchRow.isVisible = !isShown
        root.requestLayout()
    }

    root.viewTreeObserver.addOnGlobalLayoutListener {
        mainDialpadButton.isVisible = false
        val isTyping = ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        val hasNumber = number() != null
        val hasKeys = isKeypadOpen && !isTyping && !isSelecting
        keypad.root.isVisible = hasKeys
        callRow.isVisible = hasKeys || hasNumber && !isSelecting
        hide.isVisible = hasKeys
        open.isVisible = !isKeypadOpen
        addNumber.isVisible = hasNumber
        val canCall = hasNumber || field.text.isNullOrEmpty()
        call.isEnabled = canCall
        call.alpha = if (canCall) 1f else DISABLED_ALPHA
    }
}

/** The names can be typed with the number keys, the same way as at the dialpad. */
fun Contact.matchesKeypad(text: String) = getNameToDisplay().matchesKeypad(text)

fun RecentCall.matchesKeypad(text: String) = !isUnknownNumber && name.matchesKeypad(text)

private fun String.matchesKeypad(text: String): Boolean {
    if (text.isEmpty() || !text.all { it.isDigit() }) return false
    return KeypadHelper.convertKeypadLettersToDigits(normalizeString()).filterNot { it.isWhitespace() }.contains(text)
}

// ---------------------------------------------------------------- number keys

private fun DialpadBinding.holders() = arrayOf(
    dialpad1Holder, dialpad2Holder, dialpad3Holder, dialpad4Holder, dialpad5Holder, dialpad6Holder, dialpad7Holder,
    dialpad8Holder, dialpad9Holder, dialpadAsteriskHolder, dialpad0Holder, dialpadPlusHolder, dialpadHashtagHolder
)

private fun DialpadBinding.hideNumbers() {
    arrayOf(
        dialpad1Holder, dialpad2Holder, dialpad3Holder, dialpad4Holder, dialpad5Holder,
        dialpad6Holder, dialpad7Holder, dialpad8Holder, dialpad9Holder
    ).forEach { it.beGone() }
    dialpadPlusHolder.isVisible = true
    dialpad0Holder.visibility = View.INVISIBLE
}

/** The letters are above the digits, like at the keyboard of the launcher. */
fun DialpadBinding.applyMatteKeys() {
    val context = root.context
    val side = context.dp(2)
    root.setPadding(side, 0, side, 0)
    holders().forEach { holder ->
        holder.background = context.glassKeyBackground(GlassKey.NORMAL)
        holder.setPadding(0, 0, 0, 0)
        holder.updateLayoutParams<ConstraintLayout.LayoutParams> {
            marginStart = side
            marginEnd = side
            // the other keys of a row take the height of the middle one
            if (height != 0) {
                height = context.dp(KEY_HEIGHT)
                topMargin = context.dp(5)
                bottomMargin = context.dp(5)
            }
        }
        val texts = holder.children.filterIsInstance<TextView>().toList()
        texts.forEachIndexed { index, view ->
            view.includeFontPadding = false
            view.alpha = 1f
            view.typeface = context.glassFont()
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (index == 0) DIGIT_SIZE else LETTERS_SIZE)
            view.setTextColor(context.glassColor(if (index == 0) R.color.glass_bright else R.color.glass_muted))
            if (index == 1) view.text = view.text.toString().lowercase()
            view.updateLayoutParams<RelativeLayout.LayoutParams> {
                removeRule(RelativeLayout.BELOW)
                removeRule(RelativeLayout.ALIGN_PARENT_TOP)
                removeRule(RelativeLayout.CENTER_IN_PARENT)
                addRule(RelativeLayout.CENTER_HORIZONTAL)
                bottomMargin = 0
                when {
                    index == 1 -> {
                        addRule(RelativeLayout.ALIGN_PARENT_TOP)
                        topMargin = context.dp(5)
                    }

                    texts.size > 1 -> {
                        addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                        bottomMargin = context.dp(5)
                    }

                    else -> addRule(RelativeLayout.CENTER_IN_PARENT)
                }
            }
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
private fun DialpadBinding.setupKeys(activity: SimpleActivity, getText: () -> String, type: (String) -> Unit) {
    val config = activity.config
    val tones = ToneGeneratorHelper(activity, DIALPAD_TONE_LENGTH_MS)
    "1234567890*#+".toList().zip(
        listOf(
            dialpad1Holder, dialpad2Holder, dialpad3Holder, dialpad4Holder, dialpad5Holder, dialpad6Holder, dialpad7Holder,
            dialpad8Holder, dialpad9Holder, dialpad0Holder, dialpadAsteriskHolder, dialpadHashtagHolder, dialpadPlusHolder
        )
    ).forEach { (char, key) ->
        key.isClickable = true
        key.setOnTouchListener { _, event ->
            if (config.dialpadBeeps) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> tones.startTone(char)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tones.stopTone()
                }
            }
            false
        }
        key.setOnClickListener {
            if (config.dialpadVibration) it.performHapticFeedback()
            val text = getText() + char
            if (!activity.sendSecretCode(text)) type(text) else type("")
        }
        key.setOnLongClickListener {
            when (char) {
                '0' -> {
                    type(getText() + '+')
                    true
                }

                in '1'..'9' -> {
                    val speedDial = config.getSpeedDialValues().firstOrNull { it.id == char.digitToInt() && it.isValid() }
                    val isUsed = speedDial != null && getText().isEmpty()
                    if (isUsed) activity.startCallWithConfirmationCheck(speedDial!!.number, speedDial.getName(activity))
                    isUsed
                }

                else -> false
            }
        }
    }
}

/** Codes like *#*#4636#*#* are not numbers, the system handles them. */
private fun SimpleActivity.sendSecretCode(text: String): Boolean {
    if (text.length <= SECRET_CODE_LENGTH || !text.startsWith("*#*#") || !text.endsWith("#*#*") || !isDefaultDialer()) return false
    getSystemService(TelephonyManager::class.java)?.sendDialerSpecialCode(text.substring(4, text.length - 4))
    return true
}

/** The dialpad opened by other apps, the found contacts are in the frame. */
fun ActivityDialpadBinding.applyMatteStyle() {
    val context = root.context
    val parent = ConstraintLayout.LayoutParams.PARENT_ID
    arrayOf(dialpadInput, dialpadClearChar, dialpadWrapper.root, dialpadCallButton).forEach { (it.parent as ViewGroup).removeView(it) }
    // the letters belong to the frame too
    val list = FrameLayout(context)
    val index = dialpadHolder.indexOfChild(dialpadList)
    val fullSize = ViewGroup.LayoutParams.MATCH_PARENT
    listOf(dialpadList to fullSize, letterFastscroller to context.dp(SCROLLER_WIDTH), letterFastscrollerThumb to context.dp(THUMB_WIDTH)).forEach { (view, width) ->
        dialpadHolder.removeView(view)
        list.addView(view, FrameLayout.LayoutParams(width, fullSize, Gravity.END).apply {
            if (view == letterFastscrollerThumb) marginEnd = context.dp(SCROLLER_WIDTH)
        })
    }
    dialpadHolder.addView(list, index, ConstraintLayout.LayoutParams(0, 0).apply {
        startToStart = parent
        endToEnd = parent
        topToTop = parent
        bottomToBottom = parent
    })
    dialpadDivider.beGone()

    val sheet = dialpadHolder.addGlassSheet(list)
    sheet.frame.title.setText(R.string.dialpad)
    sheet.frame.takeToolbar(dialpadToolbar, listOf(R.id.add_number_to_contact to context.getString(R.string.matte_add)))
    dialpadInput.background = null
    dialpadInput.setPadding(0, context.dp(4), 0, context.dp(8))
    dialpadInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, NUMBER_SIZE)
    sheet.addView(dialpadInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    dialpadWrapper.applyMatteKeys()
    sheet.addView(dialpadWrapper.root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val call = GlassButton(context).set(context.getString(R.string.matte_dial), 0, GlassKey.FILLED)
    call.setOnClickListener { dialpadCallButton.performClick() }
    call.setOnLongClickListener { dialpadCallButton.performLongClick() }
    val erase = GlassButton(context).set(context.getString(R.string.matte_erase), 0, GlassKey.NORMAL)
    erase.setOnClickListener { dialpadClearChar.performClick() }
    erase.setOnLongClickListener { dialpadClearChar.performLongClick() }
    sheet.addKeyRow(call to 1f, erase to ERASE_WEIGHT)
}

// ---------------------------------------------------------------- rows

private fun isToday(dayCode: String) = dayCode == System.currentTimeMillis().getDayCode()

/** Every call shows its day, there are no separators. */
fun TextView.applyMatteDateStyle() {
    beGone()
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        height = 0
        setMargins(0, 0, 0, 0)
    }
}

private fun RecentCall.getDay(context: Context): String = when {
    isToday(dayCode) -> startTS.formatTime(context)
    dayCode == (System.currentTimeMillis() - DateUtils.DAY_IN_MILLIS).getDayCode() ->
        context.getString(org.fossify.commons.R.string.yesterday).lowercase()

    System.currentTimeMillis() - startTS < WEEK_DAYS * DateUtils.DAY_IN_MILLIS ->
        DateUtils.formatDateTime(context, startTS, DateUtils.FORMAT_SHOW_WEEKDAY)

    else -> DateUtils.formatDateTime(context, startTS, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
}

private fun RecentCall.getInfo(context: Context, location: String?): String {
    val typeId = when (type) {
        Calls.OUTGOING_TYPE -> R.string.matte_outgoing
        Calls.MISSED_TYPE -> R.string.matte_missed
        Calls.REJECTED_TYPE -> R.string.matte_rejected
        Calls.BLOCKED_TYPE -> R.string.matte_blocked
        else -> R.string.matte_incoming
    }
    val count = groupedCalls?.size ?: 1
    return listOfNotNull(
        context.getString(typeId),
        if (count > 1) context.resources.getQuantityString(R.plurals.matte_times, count, count) else null,
        when {
            duration <= 0 -> null
            duration < DateUtils.MINUTE_IN_MILLIS / DateUtils.SECOND_IN_MILLIS -> context.getString(R.string.matte_seconds, duration)
            else -> context.getString(R.string.matte_minutes, duration / 60)
        },
        if (isToday(dayCode)) null else startTS.formatTime(context),
        location?.takeIf { it.isNotBlank() },
    ).joinToString(", ")
}

fun ItemRecentCallBinding.applyMatteStyle(call: RecentCall) {
    val context = root.context
    val isMissed = call.type == Calls.MISSED_TYPE
    val location = itemRecentsLocation.takeIf { it.isVisible }?.text?.toString()
    val hasSim = itemRecentsSimId.isVisible
    root.applyGlassRow(GLASS_ROW_DOUBLE)
    arrayOf(
        itemRecentsImage, itemRecentsType, itemRecentsLocation, itemRecentsDateTimeDurationSeparator, itemRecentsSimImage, overflowMenuIcon
    ).forEach { it.beGone() }

    val start = context.dp(ROW_TEXT_START)
    itemRecentsName.apply {
        // the number of calls is in the line below
        groupedRegex.find(text)?.takeIf { call.groupedCalls != null }?.let {
            text = SpannableStringBuilder(text).delete(it.range.first, it.range.last + 1)
        }
        typeface = context.glassFont()
        setTextColor(context.glassColor(R.color.glass_bright))
        includeFontPadding = false
        setPadding(0, 0, 0, 0)
        placeRow(start, itemRecentsDuration.id)
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToTop = itemRecentsDateTime.id
            verticalChainStyle = ConstraintLayout.LayoutParams.CHAIN_PACKED
        }
    }
    itemRecentsDateTime.apply {
        text = listOfNotNull(if (hasSim) "SIM ${call.simID}" else null, call.getInfo(context, location)).joinToString(", ")
        typeface = context.glassFont()
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        if (isMissed) setTextColor(context.getColor(R.color.glass_red)) else setTextColor(context.glassMutedInRow())
        includeFontPadding = false
        setPadding(0, 0, 0, 0)
        placeRow(start, itemRecentsDuration.id)
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            topToBottom = itemRecentsName.id
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            topMargin = context.dp(3)
        }
    }
    itemRecentsSimId.beGone()
    itemRecentsDuration.apply {
        isVisible = true
        text = call.getDay(context)
        alpha = 1f
        typeface = context.glassFont()
        maxWidth = context.dp(TIME_WIDTH + SIDE)
        maxLines = 1
        setTextColor(context.glassMutedInRow())
        setPadding(0, 0, 0, 0)
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = ViewGroup.LayoutParams.WRAP_CONTENT
            startToEnd = ConstraintLayout.LayoutParams.UNSET
            startToStart = ConstraintLayout.LayoutParams.UNSET
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            marginStart = 0
            marginEnd = 0
        }
    }
}

private fun TextView.placeRow(start: Int, endId: Int) = updateLayoutParams<ConstraintLayout.LayoutParams> {
    width = 0
    startToStart = ConstraintLayout.LayoutParams.PARENT_ID
    startToEnd = ConstraintLayout.LayoutParams.UNSET
    endToEnd = ConstraintLayout.LayoutParams.UNSET
    endToStart = endId
    marginStart = start
    marginEnd = context.dp(12)
    topMargin = 0
    bottomMargin = 0
}

/** The avatar is loaded later, so it is hidden. The details of the contact are in the menu of a selected row. */
fun ConstraintLayout.applyMatteContactStyle(isStarred: Boolean) {
    val name = findViewById<TextView>(org.fossify.commons.R.id.item_contact_name)
    applyGlassRow(GLASS_ROW, SCROLLER_PADDING)
    findViewById<ImageView>(org.fossify.commons.R.id.item_contact_image).beGone()
    glassStar(isStarred)
    name.updateLayoutParams<ConstraintLayout.LayoutParams> {
        marginStart = 0
        goneStartMargin = 0
    }
    name.typeface = context.glassFont()
    name.setTextColor(context.glassColor(R.color.glass_bright))
}

// ---------------------------------------------------------------- call

/** Shows the state of a hidden button of the original layout, its click does the work. */
private class CallKey(private val original: ImageView, private val textId: Int) {
    val button = GlassButton(original.context)
    private var isActive: Boolean? = null

    init {
        button.setOnClickListener { original.performClick() }
    }

    fun update() {
        val isShown = original.isVisible
        if (button.isVisible != isShown) button.isVisible = isShown
        if (button.isEnabled != original.isEnabled) {
            button.isEnabled = original.isEnabled
            button.alpha = if (original.isEnabled) 1f else DISABLED_ALPHA
        }
        if (isActive != original.isActivated) {
            isActive = original.isActivated
            button.set(button.context.getString(textId), 0, if (original.isActivated) GlassKey.ON else GlassKey.NORMAL)
        }
        if (button.contentDescription != original.contentDescription) button.contentDescription = original.contentDescription
    }
}

/** The person at the top, all the keys at the bottom. Answering and declining works like in the original. */
fun ActivityCallBinding.applyMatteStyle() {
    val context = root.context
    callerNameLabel.applyGlassText(CALLER_SIZE, R.color.glass_bright, isBold = true)
    callerNumber.applyGlassText(CALLER_INFO_SIZE, R.color.glass_muted)
    callStatusLabel.applyGlassText(CALLER_INFO_SIZE, R.color.glass_bright)
    callStatusLabel.setTextColor(context.getProperPrimaryColor())
    holdStatusLabel.applyGlassText(CALLER_INFO_SIZE, R.color.glass_bright)
    onHoldStatusHolder.background = context.glassKeyBackground(GlassKey.NORMAL)

    val gap = context.dp(5)
    callEnd.updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = 0
        height = context.dp(KEY_HEIGHT_BIG)
        setMargins(gap, gap, gap, gap)
    }
    val end = GlassButton(context).set(context.getString(R.string.matte_end), 0, GlassKey.DANGER)
    end.id = View.generateViewId()
    end.setOnClickListener { callEnd.performClick() }

    val firstRow = listOf(
        CallKey(callToggleMicrophone, R.string.matte_mute), CallKey(callToggleSpeaker, R.string.matte_speaker), CallKey(callDialpad, R.string.matte_digits)
    )
    val secondRow = listOf(
        CallKey(callToggleHold, R.string.matte_hold), CallKey(callAdd, R.string.matte_add), CallKey(callSwap, R.string.matte_swap),
        CallKey(callMerge, R.string.matte_merge), CallKey(callManage, R.string.matte_people)
    )
    val rows = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        listOf(firstRow, secondRow).forEach { keys ->
            val row = LinearLayout(context)
            keys.forEach { key ->
                row.addView(key.button, LinearLayout.LayoutParams(0, context.dp(KEY_HEIGHT_BIG), 1f).apply {
                    marginStart = context.dp(2)
                    marginEnd = context.dp(2)
                })
            }
            addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = gap
                bottomMargin = gap
            })
        }
    }

    // below the dialpad, that covers these keys
    val index = root.indexOfChild(ongoingCallHolder)
    root.addView(rows, index, ConstraintLayout.LayoutParams(0, ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        bottomToTop = callEnd.id
        marginStart = context.dp(3)
        marginEnd = context.dp(3)
    })
    root.addView(end, ConstraintLayout.LayoutParams(0, 0).apply {
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        topToTop = callEnd.id
        bottomToBottom = callEnd.id
        marginStart = gap
        marginEnd = gap
    })
    ongoingCallHolder.translationX = OFF_SCREEN
    callEnd.translationX = OFF_SCREEN

    dialpadWrapper.background = if (context.hasGlass()) GlassWallpaper(context.applicationContext, dialpadWrapper) else dialpadWrapper.background
    // the call can be ended when the digits are open too
    dialpadWrapper.elevation = 0f
    end.stateListAnimator = null
    end.bringToFront()
    dialpadInclude.applyMatteKeys()
    dialpadInput.background = null
    dialpadInput.typeface = context.glassFont()

    root.viewTreeObserver.addOnPreDrawListener {
        (firstRow + secondRow).forEach { it.update() }
        // a second call can ring during the first one, its keys are at the same place
        val hasRows = ongoingCallHolder.isVisible && !incomingCallHolder.isVisible
        if (rows.isVisible != hasRows) rows.isVisible = hasRows
        if (end.isVisible != callEnd.isVisible) end.isVisible = callEnd.isVisible
        if (end.isEnabled != callEnd.isEnabled) {
            end.isEnabled = callEnd.isEnabled
            end.alpha = if (callEnd.isEnabled) 1f else DISABLED_ALPHA
        }
        true
    }
}

/** A plain outline when there is no photo. */
fun ImageView.applyMatteAvatar(hasPhoto: Boolean) {
    background = null
    if (hasPhoto) return
    clearColorFilter()
    setImageResource(org.fossify.commons.R.drawable.ic_person_outline_vector)
    applyColorFilter(context.glassColor(R.color.glass_text))
}
