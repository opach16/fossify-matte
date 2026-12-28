package org.fossify.messages.helpers

import android.content.Context
import android.graphics.drawable.InsetDrawable
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getTimeFormat
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.views.MySearchMenu
import org.fossify.messages.R
import org.fossify.messages.databinding.ItemConversationBinding
import org.fossify.messages.databinding.ItemMessageBinding
import org.fossify.messages.databinding.LayoutThreadSendMessageHolderBinding
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Message
import org.fossify.messages.models.ThreadItem
import java.time.Instant
import java.time.ZoneId

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val FRAME_WIDTH_RATIO = 0.88f
private const val ROW_MARGIN = 9
private const val ROW_HEIGHT = 58
private const val MILLIS = 1000L
private const val DATE_ALPHA = 0.55f
private const val DATE_SIZE_RATIO = 0.8f

/** The part of a frame that belongs to a single list item. */
data class FramePart(
    val label: String,
    val endText: String = "",
    val isActive: Boolean = false,
    val isFirst: Boolean = true,
    val isLast: Boolean = true,
)

/** Unread conversations go first, they have a frame of their own. */
fun List<Conversation>.unreadFirst() = sortedBy { it.read }

fun List<Conversation>.toFrameParts(context: Context): Map<Long, FramePart> {
    val (unread, read) = partition { !it.read }
    val readLabel = if (unread.isEmpty()) R.string.matte_conversations else R.string.matte_earlier
    val unreadCount = unread.sumOf { it.unreadCount.coerceAtLeast(1) }
    return unread.toFrameParts(context.getString(R.string.matte_new), unreadCount.toString(), true) +
        read.toFrameParts(context.getString(readLabel), "", false)
}

private fun List<Conversation>.toFrameParts(label: String, endText: String, isActive: Boolean) =
    withIndex().associate { (index, conversation) ->
        conversation.threadId to FramePart(label, endText, isActive, index == 0, index == lastIndex)
    }

/** Consecutive messages of the same person share a frame. */
fun List<ThreadItem>.toMessageFrameParts(context: Context): Map<Long, FramePart> {
    val parts = HashMap<Long, FramePart>()
    forEachIndexed { index, item ->
        if (item is Message) {
            val previous = getOrNull(index - 1) as? Message
            val next = getOrNull(index + 1) as? Message
            parts[item.getStableId()] = FramePart(
                label = item.getFrameLabel(context),
                endText = DateFormat.format(context.getTimeFormat(), item.millis()).toString(),
                isActive = !item.isReceivedMessage(),
                isFirst = previous?.isFromSameSender(item) != true,
                isLast = next?.isFromSameSender(item) != true,
            )
        }
    }
    return parts
}

private fun Message.isFromSameSender(other: Message): Boolean {
    return isReceivedMessage() == other.isReceivedMessage() &&
        (!isReceivedMessage() || senderPhoneNumber == other.senderPhoneNumber)
}

private fun Message.getFrameLabel(context: Context): String {
    return when {
        !isReceivedMessage() -> context.getString(R.string.matte_me)
        // the full name is in the title of one-to-one conversations already
        participants.size <= 1 && senderName.none { it.isDigit() } -> senderName.substringBefore(' ')
        else -> senderName
    }
}

fun ItemMessageBinding.applyMatteStyle(message: Message, part: FramePart, screenWidth: Int) {
    val context = root.context
    val primaryColor = context.getProperPrimaryColor()
    val frame = FrameDrawable(
        context = context,
        label = part.label,
        endText = part.endText,
        isActive = part.isActive,
        isFirst = part.isFirst,
        isLast = part.isLast,
    )

    val padding = context.dp(FRAME_PADDING)
    val frameWidth = (screenWidth * FRAME_WIDTH_RATIO).toInt()
    val hasAttachments = message.attachment?.attachments?.isNotEmpty() == true
    threadMessageSenderPhoto.beGone()
    threadMessageWrapper.apply {
        background = frame
        val top = if (part.isFirst) frame.contentOffset + context.dp(FRAME_INNER_MARGIN) else 0
        setPadding(padding, top, padding, context.dp(if (part.isLast) FRAME_INNER_MARGIN else 0))
        minimumWidth = frame.fullLabelWidth.coerceAtMost(frameWidth)
        updateLayoutParams<ViewGroup.LayoutParams> {
            // a frame shared by several items needs the same width at all of them
            width = if (part.isFirst && part.isLast && !hasAttachments) {
                ViewGroup.LayoutParams.WRAP_CONTENT
            } else {
                frameWidth
            }
        }
    }
    val margin = context.dp(FRAME_MARGIN)
    threadMessageHolder.setPadding(margin, if (part.isFirst) margin else 0, margin, 0)

    threadMessageBody.apply {
        background = null
        setPadding(0, 0, 0, 0)
        maxWidth = frameWidth - 2 * padding
        updateLayoutParams<RelativeLayout.LayoutParams> {
            removeRule(RelativeLayout.ALIGN_PARENT_END)
        }
        setTextColor(if (part.isActive) context.getColor(R.color.matte_bright) else context.getProperTextColor())
        setLinkTextColor(primaryColor)
        compoundDrawables.forEach { it?.applyColorFilter(primaryColor) }
    }
}

fun ItemConversationBinding.applyMatteStyle(conversation: Conversation, part: FramePart) {
    val context = root.context
    val frame = FrameDrawable(
        context = context,
        label = part.label,
        endText = part.endText,
        isActive = part.isActive,
        isFirst = part.isFirst,
        isLast = part.isLast,
        hasDivider = true,
    )

    val gap = if (part.isFirst) context.dp(SECTION_GAP) else 0
    val top = if (part.isFirst) gap + frame.contentOffset else 0
    val padding = context.dp(FRAME_PADDING)
    root.apply {
        // the highlight of a selected item stays inside of the frame
        background = background?.let { InsetDrawable(it, 0, if (part.isFirst) gap + frame.lineOffset else 0, 0, 0) }
        foreground = InsetDrawable(frame, 0, gap, 0, 0)
        setPadding(padding, top + context.dp(ROW_MARGIN), padding, context.dp(ROW_MARGIN))
        minHeight = top + context.dp(ROW_HEIGHT)
        updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = context.dp(FRAME_MARGIN)
            marginEnd = context.dp(FRAME_MARGIN)
            bottomMargin = 0
        }
    }

    conversationImage.beGone()
    conversationAddress.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
    if (!conversation.read) {
        conversationAddress.setTextColor(context.getColor(R.color.matte_bright))
    }
    unreadCountBadge.setTextColor(context.getProperBackgroundColor())
    unreadCountBadge.beVisibleIf(!conversation.read && conversation.unreadCount > 1)
}

/** Only the items whose part of a frame has changed have to be drawn again. */
fun <T> RecyclerView.Adapter<*>.notifyFramesChanged(items: List<T>, old: Map<Long, FramePart>, new: Map<Long, FramePart>, getId: (T) -> Long?) {
    items.forEachIndexed { index, item ->
        val id = getId(item) ?: return@forEachIndexed
        val oldPart = old[id]
        if (oldPart != null && oldPart != new[id]) {
            notifyItemChanged(index, FRAME_PAYLOAD)
        }
    }
}

fun TextView.applyMatteDateStyle(seconds: Int) {
    text = DateUtils.formatDateTime(
        context, seconds * MILLIS, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE
    )
    typeface = FontHelper.getTypeface(context)
    alpha = DATE_ALPHA
    setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize * DATE_SIZE_RATIO)
}

/** The frames show the time, so the separators are needed for new days only. */
fun isSameDay(firstSeconds: Int, secondSeconds: Int): Boolean {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochSecond(firstSeconds.toLong()).atZone(zone).toLocalDate() ==
        Instant.ofEpochSecond(secondSeconds.toLong()).atZone(zone).toLocalDate()
}

fun MySearchMenu.applyMatteStyle() {
    applyMatteSearchStyle()
    requireToolbar().menu.findItem(R.id.new_message)?.icon?.applyColorFilter(context.getProperPrimaryColor())
}

fun LayoutThreadSendMessageHolderBinding.applyMatteStyle() {
    val context = root.context
    val frame = FrameDrawable(context, context.getString(R.string.matte_message), isActive = true)
    root.setBackgroundColor(context.getProperBackgroundColor())
    messageFieldBackground.background = frame
    val margin = context.dp(FRAME_PADDING)
    threadTypeMessage.updatePadding(top = margin + frame.lineOffset, bottom = margin)
    arrayOf(threadAddAttachment, threadSelectSimIcon, threadSelectSimNumber, threadCharacterCounter, threadSendMessage).forEach {
        it.translationY = frame.lineOffset / 2f
    }
}
