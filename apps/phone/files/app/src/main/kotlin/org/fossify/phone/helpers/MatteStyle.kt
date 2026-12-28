package org.fossify.phone.helpers

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.InsetDrawable
import android.provider.CallLog.Calls
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.edit
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.helpers.CUSTOM_FONT_FILE_NAME
import org.fossify.commons.helpers.CUSTOM_FONT_TYPE
import org.fossify.commons.helpers.FONT_TYPE_CUSTOM
import org.fossify.commons.helpers.FONT_TYPE_MONOSPACE
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.helpers.IS_SYSTEM_THEME_ENABLED
import org.fossify.commons.helpers.letterBackgroundColors
import org.fossify.commons.views.MySearchMenu
import org.fossify.phone.R
import org.fossify.phone.databinding.ActivityCallBinding
import org.fossify.phone.databinding.ActivityDialpadBinding
import org.fossify.phone.databinding.ItemRecentCallBinding
import org.fossify.phone.extensions.getDayCode
import org.fossify.phone.models.CallLogItem
import org.fossify.phone.models.RecentCall
import java.io.IOException

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val MATTE_FONT = "CaskaydiaMonoNerdFontMono-Regular.ttf"
private const val FRAME_PAYLOAD = "frame"
private const val FRAME_PADDING = 12
private const val FRAME_MARGIN = 10
private const val FRAME_INNER_MARGIN = 6
private const val SECTION_GAP = 14
private const val ROW_MARGIN = 9
private const val CONTACT_ROW_HEIGHT = 48
private const val SEARCH_HEIGHT = 46
private const val TAB_PADDING = 5
private const val TAB_MARGIN = 10

/** the letters used for fast scrolling are next to the contacts */
private const val FAST_SCROLLER_MARGIN = 34

private val matteAvatarColors = listOf(
    0xFF333333,
    0xFF46341A,
    0xFF452B2B,
    0xFF443C1E,
    0xFF2F373B,
)

fun Context.setupMatteStyle() {
    // used by commons for every letter avatar, including the ones at notifications
    letterBackgroundColors.clear()
    letterBackgroundColors.addAll(matteAvatarColors)

    // the defaults are set only once, later changes made by the user in the settings are kept
    val prefs = getSharedPrefs()
    if (!prefs.contains(IS_SYSTEM_THEME_ENABLED)) {
        prefs.edit { putBoolean(IS_SYSTEM_THEME_ENABLED, false) }
    }

    if (!prefs.contains(CUSTOM_FONT_TYPE)) {
        val isFontSaved = try {
            val fontData = assets.open("fonts/$MATTE_FONT").use { it.readBytes() }
            FontHelper.saveFontData(this, fontData, MATTE_FONT)
        } catch (_: IOException) {
            false
        }

        prefs.edit {
            putInt(CUSTOM_FONT_TYPE, if (isFontSaved) FONT_TYPE_CUSTOM else FONT_TYPE_MONOSPACE)
            putString(CUSTOM_FONT_FILE_NAME, if (isFontSaved) MATTE_FONT else "")
        }
    }
}

/** The part of a frame that belongs to a single list item. */
data class FramePart(val isFirst: Boolean, val isLast: Boolean)

/** The calls of a day share a frame, its top line is drawn by the date item above them. */
fun List<CallLogItem>.toCallFrameParts(): Map<Int, FramePart> {
    val parts = HashMap<Int, FramePart>()
    forEachIndexed { index, item ->
        if (item is RecentCall) {
            parts[item.getItemId()] = FramePart(
                isFirst = getOrNull(index - 1) !is RecentCall,
                isLast = getOrNull(index + 1) !is RecentCall,
            )
        }
    }
    return parts
}

/** Only the items whose part of a frame has changed have to be drawn again. */
fun RecyclerView.Adapter<*>.notifyFramesChanged(items: List<CallLogItem>, old: Map<Int, FramePart>, new: Map<Int, FramePart>) {
    items.forEachIndexed { index, item ->
        val oldPart = old[item.getItemId()]
        if (oldPart != null && oldPart != new[item.getItemId()]) {
            notifyItemChanged(index, FRAME_PAYLOAD)
        }
    }
}

/** Items that got moved or removed can leave the first or the last line of the frame at a wrong place. */
fun RecyclerView.Adapter<*>.refreshFrames(recyclerView: RecyclerView) {
    recyclerView.post { notifyItemRangeChanged(0, itemCount, FRAME_PAYLOAD) }
}

fun RecyclerView.Adapter<*>.refreshFramesOnRemoval(recyclerView: RecyclerView) {
    registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = refreshFrames(recyclerView)
    })
}

private fun isToday(dayCode: String) = dayCode == System.currentTimeMillis().getDayCode()

fun TextView.applyMatteDateStyle(dayCode: String) {
    val label = text.toString()
    val frame = FrameDrawable(context, label, isActive = isToday(dayCode), isLast = false)
    text = ""
    contentDescription = label
    background = frame
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        height = frame.contentOffset
        setMargins(context.dp(FRAME_MARGIN), context.dp(SECTION_GAP), context.dp(FRAME_MARGIN), 0)
    }
}

fun ItemRecentCallBinding.applyMatteStyle(call: RecentCall, part: FramePart) {
    val context = root.context
    itemRecentsImage.beGone()
    root.foreground = FrameDrawable(
        context = context,
        label = "",
        isActive = isToday(call.dayCode),
        isFirst = false,
        isLast = part.isLast,
        hasDivider = !part.isFirst,
    )
    root.updatePadding(left = context.dp(FRAME_INNER_MARGIN), top = context.dp(ROW_MARGIN), bottom = context.dp(ROW_MARGIN))
    root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        marginStart = context.dp(FRAME_MARGIN)
        marginEnd = context.dp(FRAME_MARGIN)
    }

    if (call.type == Calls.MISSED_TYPE) {
        itemRecentsName.setTextColor(context.getProperPrimaryColor())
    }
}

fun ConstraintLayout.applyMatteContactStyle(image: View, name: View, label: String, position: Int, count: Int) {
    val isFirst = position == 0
    val frame = FrameDrawable(
        context = context,
        label = label,
        endText = count.toString(),
        isFirst = isFirst,
        isLast = position == count - 1,
        hasDivider = true,
    )

    val gap = if (isFirst) context.dp(SECTION_GAP) else 0
    val top = if (isFirst) gap + frame.contentOffset else 0
    val padding = context.dp(FRAME_PADDING)
    // the highlight of a selected item stays inside of the frame
    background = background?.let { InsetDrawable(it, 0, if (isFirst) gap + frame.lineOffset else 0, 0, 0) }
    foreground = InsetDrawable(frame, 0, gap, 0, 0)
    setPadding(padding, top, padding, 0)
    minHeight = top + context.dp(CONTACT_ROW_HEIGHT)
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        marginStart = context.dp(FRAME_MARGIN)
        marginEnd = context.dp(FAST_SCROLLER_MARGIN)
        bottomMargin = 0
    }

    image.beGone()
    name.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
}

/** Replaces the function of the same name in commons, the tabs are plain labels here. */
@Suppress("UNUSED_PARAMETER")
fun Context.updateBottomTabItemColors(view: View?, isActive: Boolean, drawableId: Int? = null) {
    view?.findViewById<ImageView>(R.id.tab_item_icon)?.beGone()
    (view?.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, dp(TAB_MARGIN), 0, dp(TAB_MARGIN))
    view?.findViewById<TextView>(R.id.tab_item_label)?.apply {
        typeface = Typeface.create(FontHelper.getTypeface(context), if (isActive) Typeface.BOLD else Typeface.NORMAL)
        setBackgroundColor(if (isActive) getProperPrimaryColor() else getColor(R.color.matte_line))
        setTextColor(if (isActive) getProperBackgroundColor() else getProperTextColor())
        setPadding(dp(FRAME_PADDING), dp(TAB_PADDING), dp(FRAME_PADDING), dp(TAB_PADDING))
    }
}

fun MySearchMenu.applyMatteStyle() {
    val frame = FrameDrawable(context, context.getString(org.fossify.commons.R.string.search))
    binding.searchBarContainer.apply {
        setPadding(context.dp(FRAME_MARGIN), context.dp(FRAME_INNER_MARGIN), context.dp(FRAME_MARGIN), 0)
        updateLayoutParams<ViewGroup.LayoutParams> {
            height = context.dp(SEARCH_HEIGHT) + frame.lineOffset + context.dp(FRAME_INNER_MARGIN)
        }
    }
    binding.toolbarContainer.apply {
        updateLayoutParams<ViewGroup.LayoutParams> { height = ViewGroup.LayoutParams.MATCH_PARENT }
        background = frame
        defaultFocusHighlightEnabled = false
        setPadding(0, frame.lineOffset, 0, 0)
    }
    // these two are centered regardless of the padding
    arrayOf(binding.topToolbarSearchIcon, binding.topToolbarSearch).forEach {
        it.translationY = frame.lineOffset / 2f
    }
    updateHintText(context.getString(R.string.matte_search_hint))
}

fun ActivityDialpadBinding.applyMatteStyle() {
    val context = root.context
    val frame = FrameDrawable(context, context.getString(R.string.matte_number), isActive = true)
    dialpadInputFrame.background = frame
    dialpadInput.background = null
    dialpadInput.setPadding(0, frame.lineOffset + context.dp(FRAME_INNER_MARGIN), 0, context.dp(FRAME_INNER_MARGIN))
    dialpadClearChar.translationY = frame.lineOffset / 2f
}

fun ActivityCallBinding.applyMatteStyle() {
    val context = root.context
    val frame = FrameDrawable(context, context.getString(R.string.matte_call), isActive = true)
    callFrame.background = frame
    callerNameLabel.updatePadding(top = frame.contentOffset + context.dp(FRAME_PADDING))
    holdStatusLabel.updatePadding(bottom = context.dp(FRAME_PADDING))
}

private fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
