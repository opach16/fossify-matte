package org.fossify.phone.helpers

import android.provider.CallLog.Calls
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.views.MySearchMenu
import org.fossify.phone.R
import org.fossify.phone.databinding.ActivityCallBinding
import org.fossify.phone.databinding.ActivityDialpadBinding
import org.fossify.phone.databinding.ItemRecentCallBinding
import org.fossify.phone.extensions.getDayCode
import org.fossify.phone.models.CallLogItem
import org.fossify.phone.models.RecentCall

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val ROW_MARGIN = 9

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

fun MySearchMenu.applyMatteStyle() = applyMatteSearchStyle()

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
