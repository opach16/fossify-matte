package org.fossify.@APP@.helpers

import android.app.Activity
import android.app.Application
import android.content.Context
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
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.tabs.TabLayout
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.views.MyAppBarLayout
import org.fossify.commons.views.MySearchMenu
import org.fossify.@APP@.R

/**
 * The look of a terminal, made after fzf and the floating windows of Neovim: plain black, thin rounded frames
 * with an orange title in the top line, a prompt for the search and outlined keys at the bottom.
 * Everything is built at runtime, so that the upstream files stay easy to rebase.
 */
private const val FRAME_SIDE = 8
private const val FRAME_LABEL = 20
private const val FRAME_GAP = 12
private const val FRAME_END = 4
private const val TITLE_WIDTH_RATIO = 0.6f
private const val SHEET_PADDING = 10
private const val SHEET_SIDE = 4
private const val KEY_RADIUS = 10f
private const val KEY_GAP = 4
private const val ROW_GAP = 4
private const val MUTED_ALPHA = 0.6f
private const val TITLE_HEIGHT = 56
private const val SEARCH_ROW_HEIGHT = 48
private const val SCREEN_SIDE = 13
private const val CURSOR_WIDTH = 9
private const val PROMPT = "❯"
private const val SMALL_SIZE = 13f
private const val TAB_SIZE = 15f
private const val PROMPT_SIZE = 17f
private const val KEY_TEXT_SIZE = 15f
const val KEY_HEIGHT = 48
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
            if (activity is BaseSimpleActivity) {
                val decor = activity.window.decorView
                decor.viewTreeObserver.addOnPreDrawListener {
                    activity.keepGlass(decor)
                    true
                }
            }
        }

        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityResumed(activity: Activity) {}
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

/** A rounded frame around the content with the labels in its top line. It can be split into two frames. */
class GlassFrame(context: Context) : FrameLayout(context) {
    val title = context.glassText(TAB_SIZE, R.color.glass_bright, isBold = true)
    val subtitle = context.glassText(SMALL_SIZE, R.color.glass_muted)
    val secondTitle = context.glassText(TAB_SIZE, R.color.glass_bright, isBold = true)

    private val margin = context.dp(FRAME_SIDE)
    private val label = context.dp(FRAME_LABEL)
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

    init {
        setWillNotDraw(false)
        setPadding(margin + 1, label, margin + 1, 1)
        // the labels are in the padding, the content is cut by the frame
        clipToPadding = false
        arrayOf(title, secondTitle).forEach { addLabel(it, Gravity.START) }
        addLabel(subtitle, Gravity.END)
        title.setTextColor(context.getProperPrimaryColor())
        secondTitle.setTextColor(context.getProperPrimaryColor())
        secondTitle.isVisible = false
        // an empty label would only cut the line
        arrayOf(title, subtitle).forEach { label ->
            label.isVisible = false
            label.doAfterTextChanged { label.isVisible = !it.isNullOrEmpty() }
        }
        // the pages of a view pager come later, their lists end at the frame and not below the system bars
        viewTreeObserver.addOnGlobalLayoutListener { keepInFrame() }
    }

    private fun addLabel(view: TextView, side: Int) {
        view.gravity = Gravity.CENTER_VERTICAL
        view.setPadding(context.dp(7), 0, context.dp(7), 0)
        view.setBackgroundColor(context.getProperBackgroundColor())
        super.addView(view, childCount, LayoutParams(LayoutParams.WRAP_CONTENT, label, Gravity.TOP or side).apply {
            topMargin = -label
            marginStart = context.dp(11)
            marginEnd = context.dp(11)
        })
    }

    fun setContent(view: View) = addView(view, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            // inside of a scroll view the frame takes only the space that is left by the keys
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(minimumHeight, MeasureSpec.EXACTLY))
            return
        }
        val space = MeasureSpec.getSize(widthMeasureSpec) - 2 * margin - 2 * context.dp(11)
        title.maxWidth = (space * TITLE_WIDTH_RATIO).toInt()
        if (title.isVisible) title.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        subtitle.maxWidth = space - context.dp(FRAME_GAP) - if (title.isVisible) title.measuredWidth else 0
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun forEachFrame(action: (RectF) -> Unit) {
        val half = paint.strokeWidth / 2
        val top = label / 2f
        val end = height - half
        val left = margin + half
        val right = width - margin - half
        if (splitTop > 0) {
            val second = splitTop - label / 2f
            action(rect.apply { set(left, top, right, second - context.dp(FRAME_GAP)) })
            action(rect.apply { set(left, second, right, end) })
        } else {
            action(rect.apply { set(left, top, right, end) })
        }
    }

    // the labels are children, so the lines have to be below them
    override fun onDraw(canvas: Canvas) = forEachFrame { canvas.drawRoundRect(it, radius, radius, paint) }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (child == title || child == subtitle || child == secondTitle) return super.drawChild(canvas, child, drawingTime)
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
        updatePadding(bottom = inset + context.dp(ROW_GAP))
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
enum class GlassKey { NORMAL, ACTION, ON, PRIMARY, FILLED, DANGER }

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
        marginStart = context.dp(2)
        marginEnd = context.dp(2)
    })
    return row
}

// ---------------------------------------------------------------- header

/** The title and the small text are in the line of the frame, the tabs and the menu above it. */
class GlassHeader(val title: TextView, val subtitle: TextView, val searchRow: LinearLayout) {
    fun setSubtitle(text: String) {
        // called at every layout
        if (subtitle.text.toString() != text) subtitle.text = text
    }
}

fun Context.glassText(size: Float, colorId: Int, isBold: Boolean = false) = TextView(this).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    setTextColor(context.glassColor(colorId))
    typeface = context.glassFont(isBold)
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
    includeFontPadding = false
}

/** Splits the search bar of commons: the menu stays at the top next to the tabs, the rest goes below the frame. */
fun MySearchMenu.setupGlassHeader(titleText: String, sheet: GlassSheet): GlassHeader {
    sheet.frame.title.text = titleText
    val toolbar = binding.topToolbar
    val icon = binding.topToolbarSearchIcon
    val field = binding.topToolbarSearch
    binding.toolbarContainer.removeAllViews()
    binding.searchBarContainer.removeAllViews()
    binding.searchBarContainer.setPadding(context.dp(3), 0, context.dp(4), 0)
    binding.searchBarContainer.updateLayoutParams<ViewGroup.LayoutParams> { height = context.dp(TITLE_HEIGHT) }
    toolbar.setContentInsetsRelative(0, 0)
    val tabs = FrameLayout(context).apply { id = R.id.matte_tabs }
    val top = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        // otherwise the search field would get the focus at the start
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
        addView(tabs, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
    binding.searchBarContainer.addView(
        top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )

    val prompt = context.glassText(PROMPT_SIZE, R.color.glass_bright).apply {
        text = PROMPT
        gravity = Gravity.CENTER
        setTextColor(context.getProperPrimaryColor())
        setPadding(context.dp(14), 0, 0, 0)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { icon.performClick() }
    }
    val row = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = context.glassKeyBackground(GlassKey.NORMAL)
        icon.setPadding(context.dp(12), 0, 0, 0)
        addView(prompt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(icon, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        field.setPadding(context.dp(10), 0, 0, 0)
        addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }
    // the icon is only the arrow for closing the search
    row.viewTreeObserver.addOnGlobalLayoutListener {
        if (icon.isVisible != isSearchOpen) icon.isVisible = isSearchOpen
        if (prompt.isVisible == isSearchOpen) prompt.isVisible = !isSearchOpen
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        field.textCursorDrawable = GradientDrawable().apply {
            setColor(context.glassColor(R.color.glass_bright))
            setSize(context.dp(CURSOR_WIDTH), 0)
        }
    }
    sheet.addView(row, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(SEARCH_ROW_HEIGHT)).apply {
        setMargins(context.dp(FRAME_SIDE - SHEET_SIDE), 0, context.dp(FRAME_SIDE - SHEET_SIDE), context.dp(ROW_GAP))
    })
    applyGlassSearchColors()
    return GlassHeader(sheet.frame.title, sheet.frame.subtitle, row)
}

/** The tabs are next to the menu, setupGlassHeader has to be called before. */
fun MySearchMenu.addGlassFilters(view: View) =
    findViewById<FrameLayout>(R.id.matte_tabs).addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

/** Commons set these colors at every resume. */
fun MySearchMenu.applyGlassSearchColors() {
    binding.topToolbarSearch.apply {
        setTextColor(context.glassColor(R.color.glass_bright))
        setHintTextColor(context.glassColor(R.color.glass_muted))
        typeface = context.glassFont()
    }
    updateHintText(context.getString(R.string.matte_search_hint).lowercase())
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

// ---------------------------------------------------------------- tabs

fun TabLayout.applyGlassTabs() {
    tabMode = TabLayout.MODE_SCROLLABLE
    tabGravity = TabLayout.GRAVITY_START
    isTabIndicatorFullWidth = false
    setSelectedTabIndicator(null)
    setPadding(0, 0, 0, 0)
    // the padding of the layout itself would make it scroll
    getChildAt(0)?.setPadding(context.dp(7), 0, context.dp(7), 0)
    background = null
    // commons paint it like a bar at the bottom
    viewTreeObserver.addOnGlobalLayoutListener { if (background != null) background = null }
}

/** Moves the tabs of commons from the bottom to the top. */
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
    background = null
    setPadding(context.dp(10), context.dp(12), context.dp(10), context.dp(12))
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
        (layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
        applyGlassTab(isActive)
    }
}

/** The same tabs for filters that are not pages. */
class GlassFilters(context: Context, names: List<String>, private val onSelected: (Int) -> Unit) : HorizontalScrollView(context) {
    private val row = LinearLayout(context)

    init {
        isHorizontalScrollBarEnabled = false
        row.setPadding(context.dp(7), 0, context.dp(7), 0)
        addView(row)
        names.forEachIndexed { index, name ->
            row.addView(TextView(context).apply {
                text = name
                setOnClickListener { onSelected(index) }
            })
        }
        select(0)
    }

    fun tab(index: Int): View = row.getChildAt(index)

    fun select(index: Int) = row.children.forEachIndexed { i, view -> (view as TextView).applyGlassTab(i == index) }
}

// ---------------------------------------------------------------- rows

/** Plain rows, the frame is around the whole list. */
fun View.applyGlassRow(minHeight: Int, endPadding: Int = SCREEN_SIDE) {
    setPadding(context.dp(SCREEN_SIDE), context.dp(6), context.dp(endPadding), context.dp(6))
    minimumHeight = context.dp(minHeight)
    (this as? ConstraintLayout)?.minHeight = context.dp(minHeight)
    (layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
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
    applyGlassRow(if (info == null) 48 else 56, endPadding)
    glassStar(isStarred)
    image.isVisible = hasAvatar
    val start = context.dp(if (hasAvatar) 12 else 0)
    arrayOf(name, info).forEach { view ->
        view?.updateLayoutParams<ConstraintLayout.LayoutParams> {
            marginStart = start
            goneStartMargin = start
        }
        view?.typeface = context.glassFont()
    }
    name.setTextColor(context.glassColor(R.color.glass_bright))
    info?.setTextColor(context.glassColor(R.color.glass_muted))
    info?.alpha = 1f
}
