package org.fossify.messages.helpers

import android.annotation.SuppressLint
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
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.marginBottom
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.extensions.getTimeFormat
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.views.MySearchMenu
import org.fossify.messages.R
import org.fossify.messages.adapters.BaseConversationsAdapter
import org.fossify.messages.databinding.ActivityArchivedConversationsBinding
import org.fossify.messages.databinding.ActivityMainBinding
import org.fossify.messages.databinding.ActivityRecycleBinConversationsBinding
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
import kotlin.math.ceil

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val ROW_HEIGHT = 57
private const val ROW_LINE_GAP = 2
private const val ROW_INFO_RATIO = 13f / 16f
private const val MESSAGE_PADDING = 8
private const val MESSAGE_SIDE = 11
private const val MESSAGE_GAP = 4
private const val MESSAGE_FREE_SIDE = 48
private const val MESSAGE_MIN_WIDTH = 34
private const val MESSAGE_RADIUS = 9f
private const val LINE_HEIGHT = 20
private const val NAME_SIZE = 14f
private const val TIME_SIZE = 12f
private const val SEND_SIZE = 15f
private const val FIELD_SIDE = 8
private const val FIELD_GAP = 7
private const val FIELD_PADDING = 8
private const val PROMPT_START = 22
private const val PROMPT_GAP = 9
private const val WORD_SIDE = 10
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
    threadMessageHolder.background = context.glassRowBackground()
    threadMessageHolder.foreground = null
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
        minWidth = maxOf(context.dp(MESSAGE_MIN_WIDTH), context.timeWidth(part.endText))
        maxWidth = screenWidth
        updateLayoutParams<RelativeLayout.LayoutParams> {
            removeRule(RelativeLayout.ALIGN_PARENT_END)
        }
        setTextColor(context.glassColor(R.color.glass_bright))
        setLinkTextColor(primaryColor)
        compoundDrawables.forEach { it?.applyColorFilter(primaryColor) }
    }
}

/** The time is drawn by the frame, so a short message has to leave the space for it. */
private fun Context.timeWidth(time: String) = Paint().run {
    typeface = glassFont()
    textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TIME_SIZE, resources.displayMetrics)
    ceil(measureText(time)).toInt() + 1
}

private class MessageFrame(private val context: Context, private val part: FramePart, private val hasName: Boolean) : Drawable() {
    private val metrics = context.resources.displayMetrics
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
        color = if (part.isActive) context.getProperPrimaryColor() else context.getColor(R.color.glass_line)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getProperBackgroundColor() }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val half = linePaint.strokeWidth / 2
        val radius = MESSAGE_RADIUS * metrics.density
        // the row behind it is gray when the message is selected
        canvas.drawRoundRect(bounds.left + half, bounds.top + half, bounds.right - half, bounds.bottom - half, radius, radius, fillPaint)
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

/** Two lines like in the inbox of the launcher: the name with the number of new messages, and the text below it. */
fun ItemConversationBinding.applyMatteStyle(conversation: Conversation) {
    val context = root.context
    val isUnread = !conversation.read
    root.applyGlassRow(ROW_HEIGHT)
    conversationImage.beGone()
    unreadCountBadge.beGone()
    conversationAddress.apply {
        if (isUnread && conversation.unreadCount > 1) text = "${conversation.title} · ${conversation.unreadCount}"
        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.getTextSize())
        setTextColor(context.glassColor(R.color.glass_bright))
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            marginStart = 0
            verticalChainStyle = ConstraintLayout.LayoutParams.CHAIN_PACKED
        }
    }
    arrayOf(conversationBodyShort, conversationDate, draftIndicator).forEach {
        it.alpha = 1f
        it.setTextSize(TypedValue.COMPLEX_UNIT_PX, context.getTextSize() * ROW_INFO_RATIO)
        it.includeFontPadding = false
    }
    conversationAddress.includeFontPadding = false
    arrayOf(conversationBodyShort, conversationDate).forEach {
        it.typeface = context.glassFont()
        it.setTextColor(context.glassMutedInRow())
    }
    if (isUnread) conversationBodyShort.setTextColor(context.glassColor(R.color.glass_text))
    conversationBodyShort.updateLayoutParams<ConstraintLayout.LayoutParams> { topMargin = context.dp(ROW_LINE_GAP) }
}

private fun Context.archiveVerb(isArchived: Boolean) = if (isArchived) {
    GlassVerb(R.id.cab_unarchive, getString(R.string.matte_do_unarchive), GlassKey.PRIMARY)
} else {
    GlassVerb(R.id.cab_archive, getString(R.string.matte_do_archive), GlassKey.PRIMARY)
}

private fun Context.deleteVerb() = GlassVerb(R.id.cab_delete, getString(R.string.matte_delete), GlassKey.DELETE)

/** The filters and the menu are in the line of the frame, the search and new messages below it. */
fun ActivityMainBinding.setupMatteGlass(activity: AppCompatActivity) {
    val context = root.context
    val sheet = mainCoordinator.addGlassSheet(mainNestedScrollview)
    val header = mainMenu.setupGlassHeader(context.getString(R.string.messages), sheet)
    header.addSearchAction(context.getString(R.string.matte_new)) {
        mainMenu.requireToolbar().menu.performIdentifierAction(R.id.new_message, 0)
    }.contentDescription = context.getString(R.string.matte_new_message)
    val verbs = listOf(
        listOf(context.archiveVerb(isArchived = false)),
        listOf(
            GlassVerb(R.id.cab_mark_as_read, context.getString(R.string.matte_mark_read)),
            GlassVerb(R.id.cab_mark_as_unread, context.getString(R.string.matte_mark_unread)),
        ),
        listOf(context.deleteVerb()),
    )
    sheet.addSelection(activity, header.searchRow, verbs)

    fun adapter() = conversationsList.adapter as? BaseConversationsAdapter
    val names = listOf(R.string.matte_all, R.string.matte_unread, R.string.matte_archive).map(context::getString)
    lateinit var filters: GlassFilters
    filters = GlassFilters(context, names) { index ->
        // the selected rows could disappear with another filter
        adapter()?.finishActMode()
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
    }
}

/** The archive and the recycle bin: the title and the menu are in the line of the frame. */
fun ActivityArchivedConversationsBinding.setupMatteGlass(activity: AppCompatActivity) {
    val sheet = archiveCoordinator.addGlassSheet(archiveNestedScrollview)
    sheet.frame.takeToolbar(archiveToolbar)
    sheet.addSelection(activity, null, listOf(listOf(activity.archiveVerb(isArchived = true)), listOf(activity.deleteVerb())))
}

fun ActivityRecycleBinConversationsBinding.setupMatteGlass(activity: AppCompatActivity) {
    val sheet = recycleBinCoordinator.addGlassSheet(recycleBinNestedScrollview)
    sheet.frame.takeToolbar(recycleBinToolbar)
    val restore = GlassVerb(R.id.cab_restore, activity.getString(R.string.matte_restore), GlassKey.PRIMARY)
    sheet.addSelection(activity, null, listOf(listOf(restore), listOf(activity.deleteVerb())))
}

/** Commons paint all texts at every resume. The results cover the conversations, so they need a background too. */
@SuppressLint("NotifyDataSetChanged")
fun ActivityMainBinding.restoreMatteColors() {
    val context = root.context
    conversationsList.adapter?.notifyDataSetChanged()
    searchHolder.background = if (context.hasGlass()) {
        GlassWallpaper(context.applicationContext, searchHolder)
    } else {
        ColorDrawable(context.getProperBackgroundColor())
    }
}

fun ItemSearchResultBinding.applyMatteStyle() {
    val context = root.context
    root.applyGlassRow(ROW_HEIGHT)
    val size = context.getTextSize()
    searchResultTitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
    searchResultTitle.setTextColor(context.glassColor(R.color.glass_bright))
    arrayOf(searchResultSnippet, searchResultDate).forEach {
        it.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * ROW_INFO_RATIO)
        it.setTextColor(context.glassColor(R.color.glass_muted))
        it.alpha = 1f
        it.includeFontPadding = false
    }
    searchResultTitle.includeFontPadding = false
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

/** The messages are in a frame, the name of the person and the actions are in its line. */
fun ActivityThreadBinding.applyMatteStyle(activity: AppCompatActivity) {
    if (threadMessagesFastscroller.parent != threadHolder) return
    val frame = GlassFrame(root.context)
    val params = threadMessagesFastscroller.layoutParams as ConstraintLayout.LayoutParams
    params.bottomMargin = root.context.dp(FIELD_GAP)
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
    frame.takeToolbar(threadToolbar, listOf(R.id.dial_number to activity.getString(R.string.matte_call)))

    val keys = GlassVerbs(activity)
    val side = activity.dp(FIELD_SIDE)
    threadHolder.addView(keys, ConstraintLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        setMargins(side, 0, side, 0)
    })
    val verbs = listOf(
        listOf(GlassVerb(R.id.cab_copy_to_clipboard, activity.getString(R.string.matte_copy), GlassKey.PRIMARY)),
        listOf(GlassVerb(R.id.cab_share, activity.getString(R.string.matte_share))),
        listOf(activity.deleteVerb()),
    )
    // there is no place for the keys without the text field
    activity.setupGlassSelection(frame, keys, verbs, isReady = { messageHolder.root.isVisible }) { isShown ->
        messageHolder.root.isInvisible = isShown
        keys.updateLayoutParams<ConstraintLayout.LayoutParams> {
            bottomMargin = activity.glassSheetEnd(messageHolder.root.paddingBottom)
        }
    }
}

/** The text field looks like the search: a prompt at the start and words at the end. */
fun LayoutThreadSendMessageHolderBinding.applyMatteStyle() {
    val context = root.context
    root.background = null
    if (threadAddAttachment.parent == null || threadAddAttachment.getTag(R.id.matte_icon) != null) return
    threadAddAttachment.setTag(R.id.matte_icon, true)
    threadAddAttachment.beGone()
    val side = context.dp(FIELD_SIDE)
    val height = context.dp(GLASS_ROW_HEIGHT)
    messageFieldBackground.background = context.glassKeyBackground(GlassKey.NORMAL)
    messageFieldBackground.updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(side, 0, side, 0) }

    val prompt = context.glassPrompt().apply { id = View.generateViewId() }
    root.addView(prompt, ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, height).apply {
        startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        topToTop = threadTypeMessage.id
        marginStart = context.dp(PROMPT_START)
    })
    val attach = context.glassWord(context.getString(R.string.matte_attach), context.glassColor(R.color.glass_muted)) {
        threadAddAttachment.performClick()
    }.apply { id = View.generateViewId() }
    root.addView(attach, ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, height).apply {
        endToStart = threadSendMessage.id
        bottomToBottom = threadTypeMessage.id
    })

    threadTypeMessage.apply {
        minHeight = height
        minimumHeight = height
        setPadding(context.dp(PROMPT_GAP), context.dp(FIELD_PADDING), 0, context.dp(FIELD_PADDING))
        includeFontPadding = false
        applyGlassCursor(context.getString(R.string.matte_message_hint))
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            startToEnd = prompt.id
            marginStart = 0
        }
    }
    threadCharacterCounter.updateLayoutParams<ConstraintLayout.LayoutParams> { endToStart = attach.id }
    threadSendMessage.apply {
        background = null
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        gravity = Gravity.CENTER
        typeface = context.glassFont()
        setTextSize(TypedValue.COMPLEX_UNIT_SP, SEND_SIZE)
        setPadding(context.dp(WORD_SIDE), 0, context.dp(WORD_SIDE), 0)
        contentDescription = null
        updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = ViewGroup.LayoutParams.WRAP_CONTENT
            this.height = height
            topToTop = ConstraintLayout.LayoutParams.UNSET
            marginEnd = side + context.dp(PROMPT_START - FIELD_SIDE - WORD_SIDE + 2)
        }
    }
    // the icon and the color of the word change later
    root.viewTreeObserver.addOnGlobalLayoutListener {
        val end = context.glassSheetEnd(root.paddingBottom) - root.paddingBottom
        if (threadTypeMessage.marginBottom != end) threadTypeMessage.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = end }
        val color = context.getProperPrimaryColor()
        threadSendMessage.apply {
            if (currentTextColor != color) setTextColor(color)
            if (compoundDrawables.any { it != null }) setCompoundDrawables(null, null, null, null)
        }
        val attachColor = if (attachmentPickerHolder.isVisible) color else context.glassColor(R.color.glass_muted)
        if (attach.currentTextColor != attachColor) attach.setTextColor(attachColor)
    }
}
