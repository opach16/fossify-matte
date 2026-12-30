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
import org.fossify.messages.databinding.ActivityThreadBinding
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
private const val ROW_HEIGHT = 60
private const val MESSAGE_PADDING = 8
private const val MESSAGE_SIDE = 11
private const val MESSAGE_GAP = 4
private const val MESSAGE_FREE_SIDE = 48
private const val MESSAGE_MIN_WIDTH = 34
private const val MESSAGE_RADIUS = 9f
private const val LINE_HEIGHT = 20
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

/** Every message has its own frame, the ones sent from this phone are orange and at the end. */
fun ItemMessageBinding.applyMatteStyle(message: Message, part: FramePart, screenWidth: Int) {
    val context = root.context
    val primaryColor = context.getProperPrimaryColor()
    val side = context.dp(MESSAGE_SIDE)
    val isSent = !message.isReceivedMessage()
    // the name is needed in groups only
    val hasName = !isSent && part.isFirst && message.participants.size > 1
    threadMessageSenderPhoto.beGone()
    threadMessageHolder.setPadding(side, context.dp(MESSAGE_GAP), side, context.dp(MESSAGE_GAP))
    threadMessageWrapper.apply {
        val padding = context.dp(MESSAGE_PADDING)
        background = MessageFrame(context, part, hasName)
        setPadding(context.dp(12), padding + if (hasName) context.dp(LINE_HEIGHT) else 0, context.dp(12), padding + context.dp(LINE_HEIGHT))
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = ConstraintLayout.LayoutParams.WRAP_CONTENT
            constrainedWidth = true
            matchConstraintDefaultWidth = ConstraintLayout.LayoutParams.MATCH_CONSTRAINT_WRAP
            matchConstraintPercentWidth = 1f
            matchConstraintMinWidth = 0
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            horizontalBias = if (isSent) 1f else 0f
            marginStart = if (isSent) context.dp(MESSAGE_FREE_SIDE) else 0
            marginEnd = if (isSent) 0 else context.dp(MESSAGE_FREE_SIDE)
        }
    }
    val hasAttachments = message.attachment?.attachments?.isNotEmpty() == true
    threadMessageAttachmentsHolder.updateLayoutParams<ViewGroup.LayoutParams> {
        width = if (hasAttachments) ViewGroup.LayoutParams.MATCH_PARENT else 0
    }

    threadMessageBody.apply {
        background = null
        setPadding(0, 0, 0, 0)
        minWidth = context.dp(MESSAGE_MIN_WIDTH)
        maxWidth = screenWidth
        updateLayoutParams<RelativeLayout.LayoutParams> {
            removeRule(RelativeLayout.ALIGN_PARENT_END)
        }
        setTextColor(context.glassColor(R.color.glass_bright))
        setLinkTextColor(primaryColor)
        compoundDrawables.forEach { it?.applyColorFilter(primaryColor) }
    }
}

private class MessageFrame(private val context: Context, private val part: FramePart, private val hasName: Boolean) : Drawable() {
    private val metrics = context.resources.displayMetrics
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
        color = if (part.isActive) context.getProperPrimaryColor() else context.getColor(R.color.glass_line)
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val half = linePaint.strokeWidth / 2
        val radius = MESSAGE_RADIUS * metrics.density
        canvas.drawRoundRect(bounds.left + half, bounds.top + half, bounds.right - half, bounds.bottom - half, radius, radius, linePaint)
        val start = bounds.left + context.dp(12).toFloat()
        val width = bounds.width() - 2f * context.dp(12)
        if (hasName) {
            textPaint.set(NAME_SIZE, context.getProperPrimaryColor(), isBold = true)
            canvas.drawText(part.label, bounds.top + context.dp(MESSAGE_PADDING) - textPaint.ascent(), start, width)
        }
        textPaint.set(TIME_SIZE, context.glassColor(R.color.glass_muted), isBold = false)
        canvas.drawText(part.endText, bounds.bottom - context.dp(MESSAGE_PADDING) - textPaint.descent(), start, width)
    }

    private fun Canvas.drawText(text: String, baseline: Float, start: Float, width: Float) =
        drawText(TextUtils.ellipsize(text, textPaint, width, TextUtils.TruncateAt.END).toString(), start, baseline, textPaint)

    private fun TextPaint.set(size: Float, newColor: Int, isBold: Boolean) {
        typeface = context.glassFont(isBold)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, metrics)
        color = newColor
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
    conversationImage.beGone()
    conversationAddress.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
    conversationAddress.setTextColor(context.glassColor(R.color.glass_bright))
    conversationBodyShort.alpha = 1f
    conversationBodyShort.setTextColor(context.glassColor(if (isUnread) R.color.glass_text else R.color.glass_muted))
    conversationDate.alpha = 1f
    conversationDate.setTextColor(context.glassColor(R.color.glass_muted))
    unreadCountBadge.setTextColor(context.getColor(R.color.glass_on_accent))
    unreadCountBadge.beVisibleIf(isUnread && conversation.unreadCount > 1)
}

/** The filters go to the top, the search and new messages below the frame. */
fun ActivityMainBinding.setupMatteGlass() {
    val context = root.context
    val sheet = mainCoordinator.addGlassSheet(mainNestedScrollview)
    val header = mainMenu.setupGlassHeader(context.getString(R.string.messages), sheet)
    val add = GlassButton(context).set(context.getString(R.string.matte_new_message), 0, GlassKey.PRIMARY)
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
    mainMenu.addGlassFilters(filters)
    root.viewTreeObserver.addOnGlobalLayoutListener {
        conversationsFab.isVisible = false
        filters.tab(ARCHIVE).isVisible = context.config.isArchiveAvailable
        val unread = adapter()?.unreadConversationsCount ?: 0
        header.setSubtitle(if (unread == 0) "" else context.resources.getQuantityString(R.plurals.matte_unread_count, unread, unread))
    }
}

/** The results cover the conversations, so they need a background too. */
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
    searchResultImage.beGone()
    arrayOf(searchResultTitle, searchResultSnippet).forEach {
        it.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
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

/** The messages are in a frame, the name and the number of a person are in the toolbar. */
fun ActivityThreadBinding.applyMatteStyle() {
    if (threadMessagesFastscroller.parent != threadHolder) return
    val frame = GlassFrame(root.context)
    val params = threadMessagesFastscroller.layoutParams as ConstraintLayout.LayoutParams
    params.bottomMargin = root.context.dp(MESSAGE_GAP)
    params.goneBottomMargin = params.bottomMargin
    // the divider below the toolbar, it has no id
    threadHolder.getChildAt(0).beGone()
    val index = threadHolder.indexOfChild(threadMessagesFastscroller)
    threadHolder.removeView(threadMessagesFastscroller)
    frame.setContent(threadMessagesFastscroller)
    // the other views are aligned to this id
    frame.id = R.id.matte_thread
    threadHolder.addView(frame, index, params)
    arrayOf(scrollToBottomFab, shortCodeHolder.root).forEach { view ->
        view.updateLayoutParams<ConstraintLayout.LayoutParams> {
            if (topToBottom == R.id.thread_messages_fastscroller) topToBottom = frame.id
            if (bottomToBottom == R.id.thread_messages_fastscroller) bottomToBottom = frame.id
            if (endToEnd == R.id.thread_messages_fastscroller) endToEnd = frame.id
        }
    }
}

/** The text field and a key next to it. */
fun LayoutThreadSendMessageHolderBinding.applyMatteStyle() {
    val context = root.context
    root.background = null
    val gap = context.dp(8)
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
        val color = context.getProperPrimaryColor()
        if (threadSendMessage.currentTextColor != color) threadSendMessage.setTextColor(color)
        threadSendMessage.compoundDrawables.forEach { it?.applyColorFilter(color) }
    }
}
