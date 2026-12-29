package org.fossify.messages.helpers

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getTimeFormat
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.views.MySearchMenu
import org.fossify.messages.R
import org.fossify.messages.adapters.BaseConversationsAdapter
import org.fossify.messages.databinding.ActivityMainBinding
import org.fossify.messages.databinding.ItemConversationBinding
import org.fossify.messages.databinding.ItemMessageBinding
import org.fossify.messages.databinding.ItemSearchResultBinding
import org.fossify.messages.databinding.LayoutThreadSendMessageHolderBinding
import org.fossify.messages.extensions.config
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Message
import org.fossify.messages.models.ThreadItem
import java.time.Instant
import java.time.ZoneId

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val SIDE = 18
private const val ROW_HEIGHT = 60
private const val MESSAGE_PADDING = 8
private const val HEADER_HEIGHT = 22
private const val NAME_SIZE = 14f
private const val TIME_SIZE = 12f
private const val SEND_WIDTH = 60
private const val UNREAD = 1
private const val ARCHIVE = 2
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

/** A message is a row with the name and the time above the text, without any bubbles. */
fun ItemMessageBinding.applyMatteStyle(message: Message, part: FramePart, screenWidth: Int) {
    val context = root.context
    val primaryColor = context.getProperPrimaryColor()
    val side = context.dp(SIDE)
    threadMessageSenderPhoto.beGone()
    threadMessageHolder.setPadding(side, 0, side, 0)
    threadMessageWrapper.apply {
        background = if (part.isFirst) MessageHeader(context, part) else null
        setPadding(0, context.dp(if (part.isFirst) MESSAGE_PADDING + HEADER_HEIGHT else 0), 0, context.dp(if (part.isLast) MESSAGE_PADDING else 0))
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = 0
            matchConstraintPercentWidth = 1f
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        }
    }

    threadMessageBody.apply {
        background = null
        setPadding(0, 0, 0, 0)
        maxWidth = screenWidth - 2 * side
        updateLayoutParams<RelativeLayout.LayoutParams> {
            removeRule(RelativeLayout.ALIGN_PARENT_END)
        }
        setTextColor(context.glassColor(R.color.glass_bright))
        setLinkTextColor(primaryColor)
        compoundDrawables.forEach { it?.applyColorFilter(primaryColor) }
    }
}

private class MessageHeader(private val context: Context, private val part: FramePart) : Drawable() {
    private val metrics = context.resources.displayMetrics
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.glassFont(isBold = true)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, NAME_SIZE, metrics)
        color = if (part.isActive) context.getProperPrimaryColor() else context.glassColor(R.color.glass_bright)
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.glassFont()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TIME_SIZE, metrics)
        color = context.glassColor(R.color.glass_muted)
    }

    override fun draw(canvas: Canvas) {
        val baseline = bounds.top + context.dp(MESSAGE_PADDING) - namePaint.ascent()
        val timeWidth = timePaint.measureText(part.endText)
        val gap = context.dp(8)
        val name = TextUtils.ellipsize(part.label, TextPaint(namePaint), bounds.width() - timeWidth - gap, TextUtils.TruncateAt.END).toString()
        canvas.drawText(name, bounds.left.toFloat(), baseline, namePaint)
        canvas.drawText(part.endText, bounds.left + namePaint.measureText(name) + gap, baseline, timePaint)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

fun ItemConversationBinding.applyMatteStyle(conversation: Conversation) {
    val context = root.context
    val isUnread = !conversation.read
    root.applyGlassRow(ROW_HEIGHT)
    val iconId = if (conversation.isGroupConversation) {
        org.fossify.commons.R.drawable.ic_people_outline_vector
    } else {
        org.fossify.commons.R.drawable.ic_person_outline_vector
    }
    root.glassIcon(iconId, if (isUnread) context.getProperPrimaryColor() else context.glassColor(R.color.glass_muted))
    conversationImage.beGone()
    conversationAddress.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = context.dp(ROW_TEXT_START) }
    conversationAddress.setTextColor(context.glassColor(R.color.glass_bright))
    conversationBodyShort.alpha = 1f
    conversationBodyShort.setTextColor(context.glassColor(if (isUnread) R.color.glass_text else R.color.glass_muted))
    conversationDate.alpha = 1f
    conversationDate.setTextColor(context.glassColor(R.color.glass_muted))
    unreadCountBadge.setTextColor(context.getColor(R.color.glass_on_accent))
    unreadCountBadge.beVisibleIf(isUnread && conversation.unreadCount > 1)
}

/** The filters go to the title, the search and new messages to the glass. */
fun ActivityMainBinding.setupMatteGlass() {
    val context = root.context
    val sheet = mainCoordinator.addGlassSheet(mainNestedScrollview)
    val header = mainMenu.setupGlassHeader(context.getString(R.string.messages), sheet)
    val add = GlassButton(context).set(context.getString(R.string.matte_new_message), org.fossify.commons.R.drawable.ic_plus_vector, GlassKey.PRIMARY)
    add.setOnClickListener { mainMenu.requireToolbar().menu.performIdentifierAction(R.id.new_message, 0) }
    sheet.addKeyRow(add to 1f)

    fun adapter() = conversationsList.adapter as? BaseConversationsAdapter
    val names = listOf(R.string.matte_all, R.string.matte_unread, R.string.matte_archive).map(context::getString)
    lateinit var filters: GlassFilters
    filters = GlassFilters(context, names) { index ->
        if (index == ARCHIVE) {
            mainMenu.requireToolbar().menu.performIdentifierAction(R.id.show_archived, 0)
        } else {
            filters.select(index)
            adapter()?.filterUnread(index == UNREAD) {
                val isEmpty = conversationsList.adapter?.itemCount == 0
                conversationsFastscroller.isVisible = !isEmpty
                noConversationsPlaceholder.isVisible = isEmpty
                noConversationsPlaceholder2.isVisible = isEmpty && index != UNREAD
                conversationsList.scrollToPosition(0)
            }
        }
    }
    mainMenu.addView(filters)
    root.viewTreeObserver.addOnGlobalLayoutListener {
        conversationsFab.isVisible = false
        filters.getChildAt(ARCHIVE).isVisible = context.config.isArchiveAvailable
        val unread = adapter()?.unreadConversationsCount ?: 0
        header.setSubtitle(if (unread == 0) "" else context.resources.getQuantityString(R.plurals.matte_unread_count, unread, unread))
    }
}

/** The results cover the conversations, so they need the wallpaper too. */
fun ActivityMainBinding.applyMatteSearchBackground() {
    val context = root.context
    searchHolder.background = if (context.hasGlass()) {
        GlassWallpaper(context.applicationContext, searchHolder)
    } else {
        ColorDrawable(context.getProperBackgroundColor())
    }
}

fun ItemSearchResultBinding.applyMatteStyle() {
    val context = root.context
    root.applyGlassRow(ROW_HEIGHT)
    root.glassIcon(org.fossify.commons.R.drawable.ic_person_outline_vector, context.glassColor(R.color.glass_muted))
    searchResultImage.beGone()
    arrayOf(searchResultTitle, searchResultSnippet).forEach {
        it.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = context.dp(ROW_TEXT_START) }
    }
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
    applyGlassSearchColors()
    // it is a key in the glass
    requireToolbar().menu.findItem(R.id.new_message)?.isVisible = false
}

/** The text field and an orange key next to it. */
fun LayoutThreadSendMessageHolderBinding.applyMatteStyle() {
    val context = root.context
    root.background = null
    val gap = context.dp(5)
    messageFieldBackground.background = context.glassKeyBackground(GlassKey.NORMAL)
    messageFieldBackground.updateLayoutParams<ConstraintLayout.LayoutParams> {
        endToEnd = ConstraintLayout.LayoutParams.UNSET
        endToStart = threadSendMessage.id
        marginStart = gap
        marginEnd = gap
    }
    threadSendMessage.background = context.glassKeyBackground(GlassKey.PRIMARY)
    threadSendMessage.updateLayoutParams<ConstraintLayout.LayoutParams> {
        width = context.dp(SEND_WIDTH)
        marginEnd = gap
    }
    // the type and the icon of the button change later
    root.viewTreeObserver.addOnGlobalLayoutListener {
        val color = context.getColor(R.color.glass_on_accent)
        if (threadSendMessage.currentTextColor != color) threadSendMessage.setTextColor(color)
        threadSendMessage.compoundDrawables.forEach { it?.applyColorFilter(color) }
    }
}
