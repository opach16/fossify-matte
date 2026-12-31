package org.fossify.@APP@.helpers

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.ActionMode
import android.view.Gravity
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.WindowCallbackWrapper
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.tabs.TabLayout
import org.fossify.@APP@.R
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.views.MyAppBarLayout
import org.fossify.commons.views.MySearchMenu

/**
 * The look of a terminal, made after fzf and the floating windows of Neovim: plain black, thin rounded frames
 * with a title or tabs in the top line, a prompt for the search and words instead of icons. The same as in the launcher.
 * Everything is built at runtime, so that the upstream files stay easy to rebase.
 */
// the sizes are from the launcher: panelF, row and command in its UiList.java
private const val FRAME_SIDE = 8
private const val FRAME_LINE = 16
private const val FRAME_LABEL = 30
private const val FRAME_GAP = 12
private const val SECOND_INSET = 6
private const val FRAME_END = 5
private const val LABEL_SIDE = 6
private const val LABEL_GAP = 7
private const val TITLE_WIDTH_RATIO = 0.6f
private const val SHEET_PADDING = 7
private const val SHEET_SIDE = 4
private const val SHEET_END = 5
private const val SHEET_MIN_END = 15
private const val KEY_RADIUS = 9f
private const val KEY_GAP = 6
private const val ROW_GAP = 3
private const val MUTED_ALPHA = 0.6f
private const val HEADING_HEIGHT = 34
private const val SCREEN_SIDE = 13
private const val SELECTION_BAR = 4
private const val CURSOR_WIDTH = 10
private const val CURSOR_HEIGHT = 22
private const val HINT_INDENT = "  "
private const val PROMPT = "❯"
private const val SMALL_SIZE = 13f
private const val ACTION_SIZE = 14f
private const val TAB_SIZE = 15f
private const val PROMPT_SIZE = 17f
private const val KEY_TEXT_SIZE = 15f
/** A row with a single line, and one with two. */
const val GLASS_ROW = 42
const val GLASS_ROW_DOUBLE = 57
/** The search, the text field and the keys below a frame. */
const val GLASS_ROW_HEIGHT = 44
const val KEY_HEIGHT = GLASS_ROW_HEIGHT
const val KEY_HEIGHT_BIG = 52

/** These colors belong to the default theme, any other one keeps its own. */
fun Context.hasGlass() = getProperBackgroundColor() == getColor(R.color.matte_background)

fun Context.glassColor(colorId: Int) = when {
    hasGlass() -> getColor(colorId)
    colorId == R.color.glass_muted -> getProperTextColor().adjustAlpha(MUTED_ALPHA)
    else -> getProperTextColor()
}

fun Context.glassFont(isBold: Boolean = false): Typeface =
    Typeface.create(FontHelper.getTypeface(this), if (isBold) Typeface.BOLD else Typeface.NORMAL)

// ---------------------------------------------------------------- background

/** Plain black that is not a color drawable, so commons do not mix it up with their own backgrounds. */
@Suppress("UNUSED_PARAMETER")
class GlassWallpaper(private val context: Context, view: View? = null) : Drawable() {
    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.clipRect(bounds)
        canvas.drawColor(context.getColor(R.color.matte_background))
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** Commons paint the window and the top bars at every resume and scroll, this keeps them transparent. */
fun Application.setupMatteGlass() {
    registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            activity.useEnglish()
            if (activity is BaseSimpleActivity) {
                val decor = activity.window.decorView
                decor.viewTreeObserver.addOnPreDrawListener {
                    activity.keepGlass(decor)
                    true
                }
            }
        }

        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityResumed(activity: Activity) {
            // there is only one language, see useEnglish
            val decor = activity.window.decorView
            decor.post { decor.findViewById<View>(R.id.settings_language_holder)?.isVisible = false }
        }

        override fun onActivityPaused(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    })
}

private fun Activity.keepGlass(decor: View) {
    val background = decor.background
    if (background is ColorDrawable) {
        // the configuration screens of the widgets are transparent, these stay as they are
        if (background.color != getColor(R.color.matte_background) || !hasGlass()) return
        decor.background = GlassWallpaper(applicationContext)
    } else if (background !is GlassWallpaper) {
        return
    }

    val bar = decor.getTag(R.id.matte_app_bar) as? MyAppBarLayout
        ?: decor.findAppBar()?.also { decor.setTag(R.id.matte_app_bar, it) }
        ?: return
    if (bar.background != null) bar.background = null
    bar.children.forEach {
        if (it is MaterialToolbar || it is TabLayout) {
            if (it.background != null) it.background = null
        }
        if (it is MaterialToolbar && it.getTag(R.id.matte_app_bar) == null) {
            it.setTag(R.id.matte_app_bar, true)
            it.applyGlassTitle(it.title, it.subtitle?.toString().orEmpty())
        }
        if (it is MaterialToolbar) it.keepTitleFont()
    }
}

/** The view of a title is created with its first text, that can be a lot later. */
private fun MaterialToolbar.keepTitleFont() = children.filterIsInstance<TextView>().forEach {
    if (it.getTag(R.id.matte_app_bar) == null && it.text.isNotEmpty()) {
        it.setTag(R.id.matte_app_bar, true)
        it.typeface = context.glassFont(isBold = it.text.toString() == title?.toString())
    }
}

private fun View.findAppBar(): MyAppBarLayout? {
    if (this is MyAppBarLayout) return this
    if (this !is ViewGroup || this is RecyclerView) return null
    return children.firstNotNullOfOrNull { it.findAppBar() }
}

// ---------------------------------------------------------------- frame

/**
 * A rounded frame around the content. The title or the tabs are in its top line, and the actions at the end of it.
 * It can be split into two frames.
 */
class GlassFrame(context: Context) : FrameLayout(context) {
    val title = context.glassText(TAB_SIZE, R.color.glass_bright, isBold = true)
    val subtitle = context.glassText(ACTION_SIZE, R.color.glass_muted)
    val secondTitle = context.glassText(TAB_SIZE, R.color.glass_bright, isBold = true)

    private val selection = context.glassText(ACTION_SIZE, R.color.glass_muted)
    private val start = LabelBox(context)
    private val actions = LinearLayout(context)
    private val end = LinearLayout(context)
    private var tabs: View? = null

    private val margin = context.dp(FRAME_SIDE)
    private val label = context.dp(FRAME_LABEL)
    private val line = context.dp(FRAME_LINE)
    private val radius = KEY_RADIUS * resources.displayMetrics.density
    private val clip = Path()
    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
        color = context.getColor(R.color.glass_line)
    }

    /** Where the content of the second frame starts, 0 for a single frame. */
    var splitTop = 0
        set(value) {
            if (field == value) return
            field = value
            secondTitle.isVisible = value > 0
            secondTitle.translationY = (value - label).toFloat()
            invalidate()
        }

    /** Takes the place of the actions as long as something is selected. */
    var selectionText: String? = null
        set(value) {
            field = value
            selection.text = value
            selection.isVisible = value != null
            actions.isVisible = value == null
            subtitle.isVisible = value == null && !subtitle.text.isNullOrEmpty()
        }

    init {
        setWillNotDraw(false)
        setPadding(margin + 1, label, margin + 1, 1)
        // the labels are in the padding, the content is cut by the frame
        clipToPadding = false
        arrayOf(title, secondTitle, subtitle, selection).forEach { it.applyLineLabel() }
        start.addView(title, LayoutParams(LayoutParams.WRAP_CONTENT, label))
        arrayOf(subtitle, selection, actions).forEach {
            end.addView(it, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, label))
        }
        addLabel(start, Gravity.START)
        addLabel(secondTitle, Gravity.START)
        addLabel(end, Gravity.END)
        title.setTextColor(context.getProperPrimaryColor())
        secondTitle.setTextColor(context.getProperPrimaryColor())
        // it must not cover the end of the frame above it
        secondTitle.background = InsetDrawable(ColorDrawable(context.getProperBackgroundColor()), 0, context.dp(SECOND_INSET), 0, 0)
        // the background brings its own padding
        secondTitle.setPadding(title.paddingLeft, title.paddingTop, title.paddingRight, 0)
        secondTitle.isVisible = false
        selection.isVisible = false
        // an empty label would only cut the line
        title.isVisible = false
        title.doAfterTextChanged { title.isVisible = tabs == null && !it.isNullOrEmpty() }
        subtitle.isVisible = false
        subtitle.doAfterTextChanged { subtitle.isVisible = selectionText == null && !it.isNullOrEmpty() }
        // the pages of a view pager come later, their lists end at the frame and not below the system bars
        viewTreeObserver.addOnGlobalLayoutListener { keepInFrame() }
    }

    private fun addLabel(view: View, side: Int) {
        super.addView(view, childCount, LayoutParams(LayoutParams.WRAP_CONTENT, label, Gravity.TOP or side).apply {
            topMargin = -label
            // the line starts after the round corner
            marginStart = context.dp(FRAME_SIDE) - 1
            marginEnd = context.dp(FRAME_SIDE) - 1
        })
    }

    fun setContent(view: View) = addView(view, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

    /** The first row of the content, for what does not fit in the line next to the tabs. */
    fun addHeading(): GlassHeading {
        val content = getChildAt(0)
        removeView(content)
        val heading = GlassHeading(context)
        setContent(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(heading, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(HEADING_HEIGHT)))
            addView(content, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        })
        return heading
    }

    /** The tabs replace the title. */
    fun setTabs(view: View) {
        tabs?.let(start::removeView)
        tabs = view
        title.isVisible = false
        start.addView(view, LayoutParams(LayoutParams.WRAP_CONTENT, label))
    }

    /** A word in the line, that can be tapped. */
    fun addAction(text: String, onClick: (View) -> Unit): TextView {
        val action = context.glassText(ACTION_SIZE, R.color.glass_bright)
        action.applyLineLabel()
        action.text = text.lowercase()
        action.applyWordButton(onClick)
        actions.addView(action, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, label).apply {
            marginStart = context.dp(LABEL_SIDE)
        })
        return action
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            // inside of a scroll view the frame takes only the space that is left by the keys
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(minimumHeight, MeasureSpec.EXACTLY))
            return
        }
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        var space = MeasureSpec.getSize(widthMeasureSpec) - 2 * margin - 2 * context.dp(FRAME_SIDE) - context.dp(FRAME_GAP)
        if (actions.isVisible) {
            actions.measure(unspecified, unspecified)
            space -= actions.measuredWidth
        }
        if (selection.isVisible) {
            selection.measure(unspecified, unspecified)
            space -= selection.measuredWidth
        }
        start.maxWidth = if (subtitle.isVisible) (space * TITLE_WIDTH_RATIO).toInt() else space
        start.measure(unspecified, unspecified)
        subtitle.maxWidth = (space - start.measuredWidth).coerceAtLeast(0)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun forEachFrame(action: (RectF) -> Unit) {
        val half = paint.strokeWidth / 2
        val top = line.toFloat()
        val end = height - half
        val left = margin + half
        val right = width - margin - half
        if (splitTop > 0) {
            val second = splitTop - label + top
            action(rect.apply { set(left, top, right, second - context.dp(FRAME_GAP)) })
            action(rect.apply { set(left, second, right, end) })
        } else {
            action(rect.apply { set(left, top, right, end) })
        }
    }

    // the labels are children, so the lines have to be below them
    override fun onDraw(canvas: Canvas) = forEachFrame { canvas.drawRoundRect(it, radius, radius, paint) }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (child == start || child == end || child == secondTitle) return super.drawChild(canvas, child, drawingTime)
        clip.reset()
        forEachFrame {
            it.inset(paint.strokeWidth / 2, paint.strokeWidth / 2)
            clip.addRoundRect(it, radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        val result = super.drawChild(canvas, child, drawingTime)
        canvas.restore()
        return result
    }

    /** The title or the tabs, these leave the place for the actions. */
    private class LabelBox(context: Context) : FrameLayout(context) {
        var maxWidth = Int.MAX_VALUE

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val space = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                maxWidth
            } else {
                minOf(maxWidth, MeasureSpec.getSize(widthMeasureSpec))
            }
            super.onMeasure(MeasureSpec.makeMeasureSpec(space.coerceAtLeast(0), MeasureSpec.AT_MOST), heightMeasureSpec)
        }
    }
}

/** A name with a muted text at the end. */
class GlassHeading(context: Context) : LinearLayout(context) {
    val title = context.glassText(ROW_NAME_SIZE, R.color.glass_bright, isBold = true)
    val info = context.glassText(ROW_INFO_SIZE, R.color.glass_muted)

    init {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(SCREEN_SIDE), 0, context.dp(SCREEN_SIDE), 0)
        addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(info, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(FRAME_GAP) })
    }

    /** Called at every layout. */
    fun set(titleText: String, infoText: String) {
        if (title.text.toString() != titleText) title.text = titleText
        if (info.text.toString() != infoText) info.text = infoText
    }
}

/** The text is centered at the line and covers it. */
private fun TextView.applyLineLabel() {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(context.dp(LABEL_SIDE), context.dp(2 * FRAME_LINE - FRAME_LABEL), context.dp(LABEL_SIDE), 0)
    setBackgroundColor(context.getProperBackgroundColor())
}

private fun TextView.applyWordButton(onClick: (View) -> Unit) {
    accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = Button::class.java.name
        }
    }
    setOnClickListener(onClick)
}

private fun View.keepInFrame() {
    when {
        this is RecyclerView || this is ScrollView || this is NestedScrollView -> {
            val space = context.dp(FRAME_END)
            if (paddingBottom != space) updatePadding(bottom = space)
        }

        this is ViewGroup -> children.forEach { it.keepInFrame() }
    }
}

/** The space below the last row of a screen, with the system bar. */
fun Context.glassSheetEnd(inset: Int) = maxOf(inset + dp(SHEET_END), dp(SHEET_MIN_END))

/** The bottom part of a screen, with the search and the keys. */
class GlassSheet(context: Context, val frame: GlassFrame) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        val side = context.dp(SHEET_SIDE)
        setPadding(side, context.dp(SHEET_PADDING), side, 0)
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            requestLayout()
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val types = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
        val inset = ViewCompat.getRootWindowInsets(this)?.getInsets(types)?.bottom ?: 0
        updatePadding(bottom = context.glassSheetEnd(inset))
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** Puts the content into a frame with the search and the keys below it. */
fun ViewGroup.addGlassSheet(content: View): GlassSheet {
    val frame = GlassFrame(context)
    val sheet = GlassSheet(context, frame)
    val holder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val params = content.layoutParams
    val index = indexOfChild(content)
    removeView(content)
    frame.setContent(content)
    holder.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    holder.addView(sheet, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    // the keys belong to the bottom of the screen even if the content is short
    if (params.height == ViewGroup.LayoutParams.WRAP_CONTENT) params.height = ViewGroup.LayoutParams.MATCH_PARENT
    addView(holder, index, params)
    return sheet
}

// ---------------------------------------------------------------- keys

/** Only the outline shows the kind of a key, FILLED is for the single most important one. */
enum class GlassKey { NORMAL, ACTION, ON, PRIMARY, FILLED, DANGER, DELETE }

fun Context.glassKeyBackground(look: GlassKey, inset: Int = 0): Drawable {
    val fill = when (look) {
        GlassKey.ON -> getColor(R.color.glass_key_on)
        GlassKey.FILLED -> getProperPrimaryColor()
        GlassKey.DANGER -> getColor(R.color.glass_end)
        else -> Color.TRANSPARENT
    }
    val line = when (look) {
        GlassKey.DANGER -> fill
        GlassKey.ON, GlassKey.PRIMARY, GlassKey.FILLED -> getProperPrimaryColor()
        else -> getColor(R.color.glass_line)
    }
    val radius = KEY_RADIUS * resources.displayMetrics.density
    val shape = GradientDrawable().apply {
        setColor(fill)
        setStroke(dp(1), line)
        cornerRadius = radius
    }
    val mask = GradientDrawable().apply {
        setColor(-1)
        cornerRadius = radius
    }
    val ripple = RippleDrawable(ColorStateList.valueOf(getColor(R.color.glass_ripple)), shape, mask)
    return if (inset == 0) ripple else InsetDrawable(ripple, inset)
}

fun Context.glassKeyColor(look: GlassKey) = when (look) {
    GlassKey.ACTION, GlassKey.ON, GlassKey.PRIMARY -> getProperPrimaryColor()
    GlassKey.FILLED -> getColor(R.color.glass_on_accent)
    GlassKey.DANGER -> getColor(android.R.color.white)
    GlassKey.DELETE -> getColor(R.color.glass_red)
    GlassKey.NORMAL -> glassColor(R.color.glass_bright)
}

fun View.applyGlassKey(look: GlassKey) {
    background = context.glassKeyBackground(look)
    when (this) {
        is TextView -> setTextColor(context.glassKeyColor(look))
        is ImageView -> {
            colorFilter = null
            imageTintList = ColorStateList.valueOf(context.glassKeyColor(look))
        }
    }
}

/** A key with an icon, a text or both. */
class GlassButton(context: Context) : LinearLayout(context) {
    private val icon = ImageView(context)
    private val label = TextView(context)

    init {
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        addView(icon, LayoutParams(context.dp(20), context.dp(20)))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, KEY_TEXT_SIZE)
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun set(text: String, iconId: Int, look: GlassKey, showText: Boolean = true): GlassButton {
        background = context.glassKeyBackground(look)
        contentDescription = text
        val color = context.glassKeyColor(look)
        icon.isVisible = iconId != 0
        if (iconId != 0) icon.setImageResource(iconId)
        icon.imageTintList = ColorStateList.valueOf(color)
        label.isVisible = showText
        label.text = text.lowercase()
        label.setTextColor(color)
        label.typeface = context.glassFont(isBold = look != GlassKey.NORMAL)
        label.updateLayoutParams<LayoutParams> { marginStart = if (iconId != 0) context.dp(9) else 0 }
        return this
    }

    /** For icons that change later, it keeps the color of the key. */
    fun setIcon(drawable: Drawable?) {
        icon.setImageDrawable(drawable)
        icon.isVisible = drawable != null
        label.updateLayoutParams<LayoutParams> { marginStart = if (drawable != null) context.dp(9) else 0 }
    }
}

/** A row of keys, the weights divide its width. */
fun GlassSheet.addKeyRow(vararg keys: Pair<View, Float>, height: Int = KEY_HEIGHT): LinearLayout {
    val row = LinearLayout(context)
    keys.forEach { (key, weight) ->
        (key.parent as? ViewGroup)?.removeView(key)
        row.addView(key, LinearLayout.LayoutParams(0, context.dp(height), weight).apply {
            marginStart = context.dp(KEY_GAP) / 2
            marginEnd = context.dp(KEY_GAP) / 2
        })
    }
    addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = context.dp(ROW_GAP)
        bottomMargin = context.dp(ROW_GAP)
        // together with the half of a gap the keys start at the frame
        marginStart = context.dp(FRAME_SIDE - SHEET_SIDE - KEY_GAP / 2)
        marginEnd = context.dp(FRAME_SIDE - SHEET_SIDE - KEY_GAP / 2)
    })
    return row
}

// ---------------------------------------------------------------- header

/** The title or the tabs are in the line of the frame, together with the menu. */
class GlassHeader(val title: TextView, val subtitle: TextView, val searchRow: LinearLayout, private val words: LinearLayout) {
    fun setSubtitle(text: String) {
        // called at every layout
        if (subtitle.text.toString() != text) subtitle.text = text
    }

    /** A word at the end of the search. */
    fun addSearchAction(text: String, onClick: (View) -> Unit): TextView {
        val word = words.context.glassWord(text, words.context.getProperPrimaryColor(), onClick)
        words.addView(
            word, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        return word
    }
}

/** An action in the search or in a text field. */
fun Context.glassWord(text: String, color: Int, onClick: (View) -> Unit) = glassText(TAB_SIZE, R.color.glass_bright).apply {
    this.text = text.lowercase()
    setTextColor(color)
    gravity = Gravity.CENTER
    setPadding(dp(10), 0, dp(10), 0)
    applyWordButton(onClick)
}

fun Context.glassPrompt() = glassText(PROMPT_SIZE, R.color.glass_bright, isBold = true).apply {
    text = PROMPT
    gravity = Gravity.CENTER
    setTextColor(context.getProperPrimaryColor())
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
}

/** The hint is after the cursor, that is there without the focus too. */
fun EditText.applyGlassCursor(hintText: String) {
    hint = HINT_INDENT + hintText.lowercase()
    if (background !is RestingCursor) background = RestingCursor(this)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        textCursorDrawable = GradientDrawable().apply {
            setColor(context.glassColor(R.color.glass_bright))
            setSize(context.dp(CURSOR_WIDTH), 0)
        }
    }
}

private class RestingCursor(private val field: EditText) : Drawable() {
    private val paint = Paint().apply { color = field.context.glassColor(R.color.glass_bright) }

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        if (field.isFocused || field.text.isNotEmpty()) return
        val start = bounds.left + field.paddingLeft + field.context.dp(1).toFloat()
        val half = field.context.dp(CURSOR_HEIGHT) / 2f
        canvas.drawRect(start, bounds.exactCenterY() - half, start + field.context.dp(CURSOR_WIDTH), bounds.exactCenterY() + half, paint)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

fun Context.glassText(size: Float, colorId: Int, isBold: Boolean = false) = TextView(this).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    setTextColor(context.glassColor(colorId))
    typeface = context.glassFont(isBold)
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
    includeFontPadding = false
}

/** Moves the search bar of commons below the frame, its menu is behind a word in the line of the frame. */
fun MySearchMenu.setupGlassHeader(titleText: String, sheet: GlassSheet): GlassHeader {
    sheet.frame.title.text = titleText
    setTag(R.id.matte_tabs, sheet.frame)
    val toolbar = binding.topToolbar
    val icon = binding.topToolbarSearchIcon
    val field = binding.topToolbarSearch
    binding.toolbarContainer.removeAllViews()
    binding.searchBarContainer.removeAllViews()
    // only for its menu
    binding.searchBarContainer.addView(toolbar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    binding.searchBarContainer.isVisible = false
    sheet.frame.addAction(context.getString(R.string.matte_more)) { toolbar.menu.showAsGlass(it) }

    val prompt = context.glassPrompt().apply { setOnClickListener { icon.performClick() } }
    val words = LinearLayout(context)
    val cancel = context.glassWord(context.getString(R.string.matte_cancel), context.glassColor(R.color.glass_muted)) { closeSearch() }
    val row = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = context.glassKeyBackground(GlassKey.NORMAL)
        // otherwise the search field would get the focus at the start
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
        setPadding(context.dp(14), 0, context.dp(6), 0)
        val fullHeight = ViewGroup.LayoutParams.MATCH_PARENT
        addView(prompt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, fullHeight))
        field.setPadding(context.dp(9), 0, 0, 0)
        addView(field, LinearLayout.LayoutParams(0, fullHeight, 1f))
        addView(words, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, fullHeight))
        addView(cancel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, fullHeight))
    }
    cancel.isVisible = false
    row.viewTreeObserver.addOnGlobalLayoutListener {
        if (cancel.isVisible != isSearchOpen) cancel.isVisible = isSearchOpen
        if (words.isVisible == isSearchOpen) words.isVisible = !isSearchOpen
    }
    sheet.addView(row, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(GLASS_ROW_HEIGHT)).apply {
        setMargins(context.dp(FRAME_SIDE - SHEET_SIDE), 0, context.dp(FRAME_SIDE - SHEET_SIDE), 0)
    })
    applyGlassSearchColors()
    return GlassHeader(sheet.frame.title, sheet.frame.subtitle, row, words)
}

/** The tabs are in the line of the frame, setupGlassHeader has to be called before. */
fun MySearchMenu.addGlassFilters(view: View) = (getTag(R.id.matte_tabs) as GlassFrame).setTabs(view)

/** Commons set these colors at every resume. */
fun MySearchMenu.applyGlassSearchColors() {
    binding.topToolbarSearch.apply {
        setTextColor(context.glassColor(R.color.glass_bright))
        setHintTextColor(context.glassColor(R.color.glass_muted))
        typeface = context.glassFont()
    }
    binding.topToolbarSearch.applyGlassCursor(context.getString(R.string.matte_search_hint))
}

fun MaterialToolbar.applyGlassTitle(titleText: CharSequence?, subtitleText: String = "") {
    setTitleTextAppearance(context, R.style.GlassTitle)
    setSubtitleTextAppearance(context, R.style.GlassSubtitle)
    title = titleText
    subtitle = subtitleText.ifEmpty { null }
    children.filterIsInstance<TextView>().forEach {
        it.typeface = context.glassFont(isBold = it.text.toString() == titleText?.toString())
    }
}

/**
 * The title and the menu of a toolbar go to the line of the frame. The toolbar stays hidden as their source,
 * the activities change it later. The items from [words] have their own place, the others are in the menu.
 * The main screens have no [onBack].
 */
fun GlassFrame.takeToolbar(
    toolbar: MaterialToolbar,
    words: List<Pair<Int, String>> = emptyList(),
    onBack: ((Activity) -> Unit)? = Activity::finish,
) {
    toolbar.isVisible = false
    val shown = words.map { (id, text) -> id to addAction(text) { toolbar.menu.performIdentifierAction(id, 0) } }
    val ids = words.map { it.first }
    val more = addAction(context.getString(R.string.matte_more)) { toolbar.menu.showAsGlass(it, ids) }
    if (onBack != null) addAction(context.getString(R.string.matte_back)) {
        // the views in an app bar have a theme around the activity
        generateSequence(toolbar.context) { (it as? ContextWrapper)?.baseContext }.firstNotNullOfOrNull { it as? Activity }?.apply {
            hideKeyboard()
            onBack(this)
        }
    }
    viewTreeObserver.addOnGlobalLayoutListener {
        val text = toolbar.title?.toString().orEmpty()
        if (text.isNotEmpty() && title.text.toString() != text) title.text = text
        shown.forEach { (id, view) ->
            val isShown = toolbar.menu.findItem(id)?.isVisible == true
            if (view.isVisible != isShown) view.isVisible = isShown
        }
        val hasMore = toolbar.menu.children.any { it.isVisible && it.itemId !in ids }
        if (more.isVisible != hasMore) more.isVisible = hasMore
    }
}

// ---------------------------------------------------------------- menu

/** The visible items in a frame of their own. */
fun Menu.showAsGlass(anchor: View, except: List<Int> = emptyList(), onClick: (MenuItem) -> Unit = { performIdentifierAction(it.itemId, 0) }) {
    val context = anchor.context
    val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val scroll = ScrollView(context).apply {
        background = GradientDrawable().apply {
            setColor(context.getProperBackgroundColor())
            setStroke(context.dp(1), context.getColor(R.color.glass_line))
            cornerRadius = KEY_RADIUS * resources.displayMetrics.density
        }
        setPadding(context.dp(1), context.dp(FRAME_END), context.dp(1), context.dp(FRAME_END))
        addView(list)
    }
    val popup = PopupWindow(scroll, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)
    children.filter { it.isVisible && it.itemId !in except }.forEach { item ->
        val row = context.glassText(ROW_NAME_SIZE, R.color.glass_bright)
        row.text = item.title
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(context.dp(SCREEN_SIDE), 0, context.dp(SCREEN_SIDE), 0)
        row.background = context.glassRowBackground()
        row.applyWordButton {
            popup.dismiss()
            onClick(item)
        }
        list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(GLASS_ROW)))
    }
    if (list.childCount == 0) return
    // with a fixed size it ends at the word, and opens upwards at the bottom of the screen
    scroll.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
    popup.width = scroll.measuredWidth
    popup.height = minOf(scroll.measuredHeight, popup.getMaxAvailableHeight(anchor))
    popup.showAsDropDown(anchor, 0, 0, Gravity.END)
}

// ---------------------------------------------------------------- selection

/** A key for an item of the selection menu. */
class GlassVerb(val id: Int, val text: String, val look: GlassKey = GlassKey.NORMAL)

/** The keys that are shown instead of the search or of the text field, they share the whole width. */
class GlassVerbs(context: Context) : LinearLayout(context) {
    init {
        isVisible = false
    }

    fun add(text: String, look: GlassKey, onClick: (View) -> Unit): GlassButton {
        val key = GlassButton(context).set(text, 0, look)
        key.setOnClickListener(onClick)
        key.setPadding(context.dp(4), 0, context.dp(4), 0)
        // the free space is divided equally, so the longer words get more of it
        addView(key, LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(GLASS_ROW_HEIGHT), 1f).apply {
            marginStart = if (childCount > 0) context.dp(KEY_GAP) else 0
        })
        return key
    }
}

/**
 * Replaces the bar with icons, that Android shows at the top as long as something is selected. From every group of
 * [verbs] the first visible item gets a key, the rest of the menu is behind the last one.
 */
fun AppCompatActivity.setupGlassSelection(
    frame: GlassFrame,
    keys: GlassVerbs,
    verbs: List<List<GlassVerb>>,
    isReady: () -> Boolean = { true },
    onShown: (Boolean) -> Unit,
) {
    window.callback = object : WindowCallbackWrapper(window.callback) {
        override fun onWindowStartingActionMode(callback: ActionMode.Callback, type: Int): ActionMode? {
            if (type != ActionMode.TYPE_PRIMARY || !isReady()) return super.onWindowStartingActionMode(callback, type)
            return GlassSelection(this@setupGlassSelection, frame, keys, verbs, callback, onShown).takeIf { it.start() }
        }
    }
}

private class GlassSelection(
    private val activity: AppCompatActivity,
    private val frame: GlassFrame,
    private val keys: GlassVerbs,
    private val verbs: List<List<GlassVerb>>,
    private val callback: Callback,
    private val onShown: (Boolean) -> Unit,
) : ActionMode() {
    // never shown, it is only the simplest way to a menu
    private val items = PopupMenu(activity, keys).menu
    private var counter: View? = null
    private var isActive = false
    private val onBack = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = finish()
    }

    fun start(): Boolean {
        if (!callback.onCreateActionMode(this, items)) return false
        isActive = true
        activity.onBackPressedDispatcher.addCallback(onBack)
        keys.isVisible = true
        onShown(true)
        invalidate()
        return true
    }

    override fun invalidate() {
        if (!isActive) return
        callback.onPrepareActionMode(this, items)
        // commons write it like "1 / 12"
        val count = (counter as? TextView)?.text?.toString()?.substringBefore(" /")?.trim().orEmpty()
        frame.selectionText = activity.getString(R.string.matte_selected, count.ifEmpty { "1" })
        val shown = verbs.mapNotNull { group -> group.firstOrNull { items.findItem(it.id)?.isVisible == true } }
        keys.removeAllViews()
        shown.forEach { verb -> keys.add(verb.text, verb.look) { click(items.findItem(verb.id)) } }
        val ids = shown.map { it.id }
        if (items.children.any { it.isVisible && it.itemId !in ids }) {
            keys.add(activity.getString(R.string.matte_more), GlassKey.NORMAL) { items.showAsGlass(it, ids, ::click) }
        }
    }

    private fun click(item: MenuItem) {
        callback.onActionItemClicked(this, item)
    }

    override fun finish() {
        if (!isActive) return
        isActive = false
        onBack.remove()
        keys.isVisible = false
        frame.selectionText = null
        onShown(false)
        callback.onDestroyActionMode(this)
    }

    override fun getMenu(): Menu = items
    override fun getMenuInflater(): MenuInflater = activity.menuInflater
    override fun getCustomView(): View? = counter
    override fun setCustomView(view: View?) {
        counter = view
    }

    override fun getTitle(): CharSequence? = null
    override fun setTitle(title: CharSequence?) {}
    override fun setTitle(resId: Int) {}
    override fun getSubtitle(): CharSequence? = null
    override fun setSubtitle(subtitle: CharSequence?) {}
    override fun setSubtitle(resId: Int) {}
}

/** The actions of a screen without a search. */
fun GlassSheet.addWords(): GlassVerbs = GlassVerbs(context).also {
    it.isVisible = true
    addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        setMargins(context.dp(FRAME_SIDE - SHEET_SIDE), 0, context.dp(FRAME_SIDE - SHEET_SIDE), 0)
    })
}

/** The keys take the place of the search, or are below the frame when there is none. */
fun GlassSheet.addSelection(activity: AppCompatActivity, searchRow: View?, verbs: List<List<GlassVerb>>) {
    val keys = GlassVerbs(context)
    addView(keys, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        setMargins(context.dp(FRAME_SIDE - SHEET_SIDE), 0, context.dp(FRAME_SIDE - SHEET_SIDE), 0)
    })
    activity.setupGlassSelection(frame, keys, verbs) { isShown -> searchRow?.isVisible = !isShown }
}

// ---------------------------------------------------------------- tabs

fun TabLayout.applyGlassTabs() {
    tabMode = TabLayout.MODE_SCROLLABLE
    tabGravity = TabLayout.GRAVITY_START
    isTabIndicatorFullWidth = false
    setSelectedTabIndicator(null)
    setPadding(0, 0, 0, 0)
    // the first one starts right after the corner of the frame
    getChildAt(0)?.setPadding(0, 0, 0, 0)
    background = null
    // commons paint it like a bar at the bottom
    viewTreeObserver.addOnGlobalLayoutListener { if (background != null) background = null }
}

/** Moves the tabs of commons from the bottom to the line of the frame. */
fun MySearchMenu.addGlassTabs(tabs: TabLayout) {
    (tabs.parent as ViewGroup).removeView(tabs)
    addGlassFilters(tabs)
    tabs.applyGlassTabs()
}

private fun TextView.applyGlassTab(isActive: Boolean) {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, TAB_SIZE)
    isAllCaps = false
    // the original stays for the screen readers
    if (contentDescription == null) contentDescription = text
    if (text.toString() != text.toString().lowercase()) text = text.toString().lowercase()
    typeface = context.glassFont(isActive)
    setTextColor(if (isActive) context.getProperPrimaryColor() else context.glassColor(R.color.glass_muted))
    applyLineLabel()
}

/** Replaces updateBottomTabItemColors of commons, the tabs are at the top here. */
@Suppress("UNUSED_PARAMETER")
fun Context.updateGlassTab(view: View?, isActive: Boolean, drawableId: Int? = null) {
    view?.findViewById<ImageView>(org.fossify.commons.R.id.tab_item_icon)?.isVisible = false
    (view?.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
    (view?.parent as? View)?.apply {
        minimumWidth = 0
        setPadding(0, 0, 0, 0)
    }
    view?.setPadding(0, 0, 0, 0)
    view?.findViewById<TextView>(org.fossify.commons.R.id.tab_item_label)?.apply {
        (layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, context.dp(LABEL_GAP), 0)
        applyGlassTab(isActive)
    }
}

/** The same tabs for filters that are not pages. */
class GlassFilters(context: Context, names: List<String>, private val onSelected: (Int) -> Unit) : HorizontalScrollView(context) {
    private val row = LinearLayout(context)

    init {
        isHorizontalScrollBarEnabled = false
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        names.forEachIndexed { index, name ->
            row.addView(TextView(context).apply {
                text = name
                setOnClickListener { onSelected(index) }
            }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(FRAME_LABEL)).apply {
                marginStart = if (index > 0) context.dp(LABEL_GAP) else 0
            })
        }
        select(0)
    }

    fun tab(index: Int): View = row.getChildAt(index)

    fun select(index: Int) {
        row.children.forEachIndexed { i, view -> (view as TextView).applyGlassTab(i == index) }
        // on narrow screens not all of them fit in the line
        row.getChildAt(index)?.let { tab -> post { smoothScrollTo((tab.right - width).coerceAtLeast(0), 0) } }
    }
}

// ---------------------------------------------------------------- rows

/** Plain rows, the frame is around the whole list. */
fun View.applyGlassRow(minHeight: Int, endPadding: Int = SCREEN_SIDE) {
    setPadding(context.dp(SCREEN_SIDE), context.dp(6), context.dp(endPadding), context.dp(6))
    minimumHeight = context.dp(minHeight)
    (this as? ConstraintLayout)?.minHeight = context.dp(minHeight)
    (layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
    background = context.glassRowBackground()
    foreground = null
}

/** The muted texts would not be readable on the gray of a selected row. */
fun Context.glassMutedInRow() = ColorStateList(
    arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
    intArrayOf(glassColor(R.color.glass_text), glassColor(R.color.glass_muted))
)

/** A selected row is gray with an orange bar at the start. */
fun Context.glassRowBackground(): Drawable {
    val bar = LayerDrawable(arrayOf(ColorDrawable(getColor(R.color.glass_line)), ColorDrawable(getProperPrimaryColor()))).apply {
        setLayerWidth(1, dp(SELECTION_BAR))
        setLayerGravity(1, Gravity.START or Gravity.FILL_VERTICAL)
    }
    val states = StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_selected), bar) }
    return RippleDrawable(ColorStateList.valueOf(getColor(R.color.glass_ripple)), states, ColorDrawable(-1))
}

/** The outlined icon at the start of a row. */
fun ImageView.applyGlassRowIcon(drawableId: Int, color: Int) {
    isVisible = true
    background = null
    setPadding(0, 0, 0, 0)
    if (drawableId != 0) setImageResource(drawableId)
    colorFilter = null
    imageTintList = ColorStateList.valueOf(color)
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        width = context.dp(20)
        height = context.dp(20)
        marginStart = 0
        marginEnd = 0
    }
}

/** Adds the icon once, the texts get their start margin from the caller. */
fun ConstraintLayout.glassIcon(drawableId: Int, color: Int): ImageView {
    val icon = findViewById(R.id.matte_icon) ?: ImageView(context).also {
        it.id = R.id.matte_icon
        addView(it, ConstraintLayout.LayoutParams(context.dp(20), context.dp(20)).apply {
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        })
    }
    icon.setImageResource(drawableId)
    icon.imageTintList = ColorStateList.valueOf(color)
    return icon
}

/** The rows of the lists have no icons, these are only in the forms and at the cards. */
const val ROW_TEXT_START = 0
const val ICON_TEXT_START = 33
const val ROW_NAME_SIZE = 17f
const val ROW_INFO_SIZE = 13f

fun TextView.applyGlassText(size: Float, colorId: Int, isBold: Boolean = false) {
    TextViewCompat.setAutoSizeTextTypeWithDefaults(this, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    setTextColor(context.glassColor(colorId))
    typeface = context.glassFont(isBold)
}

/** A switch that looks like the check boxes in a terminal. */
fun MaterialSwitch.applyGlassShape() {
    trackDecorationDrawable = null
    thumbIconDrawable = null
    thumbDrawable = GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        setSize(1, context.dp(24))
    }
    trackDrawable = BracketTrack(context)
    switchMinWidth = context.dp(34)
}

private class BracketTrack(private val context: Context) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.glassFont()
        textAlign = Paint.Align.RIGHT
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TAB_SIZE, context.resources.displayMetrics)
    }

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        val isChecked = android.R.attr.state_checked in state
        paint.color = if (isChecked) context.getProperPrimaryColor() else context.glassColor(R.color.glass_muted)
        val baseline = bounds.exactCenterY() - (paint.ascent() + paint.descent()) / 2
        canvas.drawText(if (isChecked) "[x]" else "[ ]", bounds.right.toFloat(), baseline, paint)
    }

    override fun getIntrinsicWidth() = context.dp(34)

    override fun getIntrinsicHeight() = context.dp(24)

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** The mark of a favorite at the end of a row. */
fun ConstraintLayout.glassStar(isShown: Boolean) {
    val star = findViewById(R.id.matte_icon) ?: ImageView(context).also {
        it.id = R.id.matte_icon
        it.setImageResource(org.fossify.commons.R.drawable.ic_star_vector)
        it.imageTintList = ColorStateList.valueOf(context.getProperPrimaryColor())
        addView(it, ConstraintLayout.LayoutParams(context.dp(14), context.dp(14)).apply {
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        })
    }
    star.isVisible = isShown
}

/** A row of commons with a contact, without the avatar when these are turned off. */
fun ConstraintLayout.applyGlassContact(
    image: ImageView,
    name: TextView,
    info: TextView?,
    isStarred: Boolean,
    hasAvatar: Boolean,
    endPadding: Int = SCREEN_SIDE,
) {
    applyGlassRow(if (info == null) GLASS_ROW else GLASS_ROW_DOUBLE, endPadding)
    glassStar(isStarred)
    image.isVisible = hasAvatar
    val start = context.dp(if (hasAvatar) 12 else 0)
    arrayOf(name, info).forEach { view ->
        view?.updateLayoutParams<ConstraintLayout.LayoutParams> {
            marginStart = start
            goneStartMargin = start
        }
        view?.typeface = context.glassFont()
        (view as? TextView)?.includeFontPadding = false
    }
    name.setTextColor(context.glassColor(R.color.glass_bright))
    info?.setTextColor(context.glassMutedInRow())
    info?.alpha = 1f
    info?.setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_INFO_SIZE)
}

/** The empty list lies over the link below "nothing here" and takes its taps. */
fun View.raiseGlassLink(id: Int) {
    val link = findViewById<View>(id) ?: return
    val parent = link.parent as ViewGroup
    if (parent.indexOfChild(link) != parent.childCount - 1) link.bringToFront()
}
