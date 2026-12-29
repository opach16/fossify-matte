package org.fossify.@APP@.helpers

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.annotation.RequiresApi
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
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
 * The look of the launcher: one surface over a blurred wallpaper, with glass at the bottom that blurs
 * the list below it. Everything is built at runtime, so that the upstream files stay easy to rebase.
 */
private const val BLUR_SCALE = 4
private const val BLUR_RADIUS = 46f
private const val FADE_HEIGHT = 26
private const val SHEET_PADDING = 20
private const val SHEET_SIDE = 3
private const val KEY_RADIUS = 9f
private const val KEY_GAP = 4
private const val ROW_GAP = 5
private const val MUTED_ALPHA = 0.6f
private const val TITLE_HEIGHT = 60
private const val SEARCH_ROW_HEIGHT = 50
private const val SCREEN_SIDE = 18
private const val TITLE_SIZE = 19f
private const val SMALL_SIZE = 13f
private const val TAB_SIZE = 15f
private const val KEY_TEXT_SIZE = 15f
const val KEY_HEIGHT = 46
const val KEY_HEIGHT_BIG = 54

/** The wallpaper belongs to the default colors, any other theme gets its plain background. */
fun Context.hasGlass() = getProperBackgroundColor() == getColor(R.color.matte_background)

/** The bright texts are for the wallpaper only. */
fun Context.glassColor(colorId: Int) = when {
    hasGlass() -> getColor(colorId)
    colorId == R.color.glass_muted -> getProperTextColor().adjustAlpha(MUTED_ALPHA)
    else -> getProperTextColor()
}

fun Context.glassFont(isBold: Boolean = false): Typeface =
    Typeface.create(FontHelper.getTypeface(this), if (isBold) Typeface.BOLD else Typeface.NORMAL)

// ---------------------------------------------------------------- background

/** The wallpaper is blurred and darkened in the file already. It is aligned to the window, not to the view that draws it. */
class GlassWallpaper(private val context: Context, private val view: View? = null) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val target = RectF()
    private val location = IntArray(2)

    override fun draw(canvas: Canvas) {
        val root = view?.rootView
        if (root == null) {
            target.set(bounds)
        } else {
            view!!.getLocationInWindow(location)
            target.set(0f, 0f, root.width.toFloat(), root.height.toFloat())
            target.offset(-location[0].toFloat(), -location[1].toFloat())
        }
        canvas.save()
        canvas.clipRect(bounds)
        canvas.drawBitmap(getBitmap(context), null, target, paint)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    companion object {
        private var bitmap: Bitmap? = null

        private fun getBitmap(context: Context) = bitmap ?: BitmapFactory.decodeResource(
            context.resources, R.drawable.matte_wallpaper, BitmapFactory.Options().apply { inScaled = false }
        ).also { bitmap = it }
    }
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

// ---------------------------------------------------------------- glass

/** Holds the views that are visible through the glass and tells the glass about every change of them. */
class GlassSource(context: Context) : FrameLayout(context) {
    var glass: View? = null

    override fun onDescendantInvalidated(child: View, target: View) {
        super.onDescendantInvalidated(child, target)
        glass?.invalidate()
    }
}

/** The bottom part of a screen. The content continues below it and gets blurred there. */
class GlassSheet @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    private var source: GlassSource? = null
    private val hasGlass = context.hasGlass()
    private val fade = context.dp(FADE_HEIGHT).toFloat()
    private val fadePaint = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, fade, 0, -0x1000000, Shader.TileMode.CLAMP)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val node by lazy { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) createNode() else null }
    private val wallpaper = GlassWallpaper(context.applicationContext)

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
        // touches must not reach the list below
        isClickable = true
        isSoundEffectsEnabled = false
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

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        post { source?.keepAbove(height) }
    }

    /** Moves the view to a container that this glass can see through. */
    fun showThrough(view: View) {
        if (view.parent is GlassSource) return
        val parent = view.parent as ViewGroup
        val index = parent.indexOfChild(view)
        val params = view.layoutParams
        parent.removeView(view)
        source = GlassSource(context).apply {
            addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            glass = this@GlassSheet
            // the pages of a view pager come later
            viewTreeObserver.addOnGlobalLayoutListener { keepAbove(this@GlassSheet.height) }
        }
        parent.addView(source, index, params.apply { height = ViewGroup.LayoutParams.MATCH_PARENT })
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!hasGlass) {
            canvas.drawColor(context.getProperBackgroundColor())
            return
        }

        if (source == null) return
        val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.drawColor(context.getColor(R.color.glass_solid))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canvas.isHardwareAccelerated) {
            drawBlurred(canvas)
        }
        canvas.drawColor(context.getColor(R.color.glass_tint))
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fadePaint)
        canvas.restoreToCount(layer)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun createNode() = RenderNode("glass").apply {
        val radius = BLUR_RADIUS * resources.displayMetrics.density / BLUR_SCALE
        setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }

    /** Blurs a small copy, that is a lot cheaper and looks the same. */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun drawBlurred(canvas: Canvas) {
        val source = source ?: return
        val node = node ?: return
        val smallWidth = (width / BLUR_SCALE).coerceAtLeast(1)
        val smallHeight = (height / BLUR_SCALE).coerceAtLeast(1)
        val scaleX = width / smallWidth.toFloat()
        val scaleY = height / smallHeight.toFloat()
        val own = IntArray(2).also { getLocationInWindow(it) }
        val other = IntArray(2).also { source.getLocationInWindow(it) }

        node.setPosition(0, 0, smallWidth, smallHeight)
        val recording = node.beginRecording(smallWidth, smallHeight)
        recording.scale(1 / scaleX, 1 / scaleY)
        recording.save()
        recording.translate(-own[0].toFloat(), -own[1].toFloat())
        wallpaper.bounds = Rect(0, 0, rootView.width, rootView.height)
        wallpaper.draw(recording)
        recording.restore()
        recording.translate((other[0] - own[0]).toFloat(), (other[1] - own[1]).toFloat())
        source.draw(recording)
        node.endRecording()

        canvas.save()
        canvas.scale(scaleX, scaleY)
        canvas.drawRenderNode(node)
        canvas.restore()
    }
}

/** The end of every list has to be reachable above the glass. */
private fun View.keepAbove(space: Int) {
    when {
        this is RecyclerView || this is ScrollView || this is NestedScrollView -> if (paddingBottom != space) {
            (this as ViewGroup).clipToPadding = false
            updatePadding(bottom = space)
        }

        this is ViewGroup -> children.forEach { it.keepAbove(space) }
    }
}

/** Adds the glass to the bottom of a screen, the content is the view that scrolls below it. */
fun ViewGroup.addGlassSheet(content: View): GlassSheet {
    val sheet = GlassSheet(context)
    val holder = FrameLayout(context)
    val params = content.layoutParams
    val index = indexOfChild(content)
    removeView(content)
    holder.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    holder.addView(
        sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
    )
    // the glass belongs to the bottom of the screen even if the content is short
    if (params.height == ViewGroup.LayoutParams.WRAP_CONTENT) params.height = ViewGroup.LayoutParams.MATCH_PARENT
    addView(holder, index, params)
    sheet.showThrough(content)
    return sheet
}

// ---------------------------------------------------------------- keys

enum class GlassKey { NORMAL, ACTION, ON, PRIMARY, DANGER }

fun Context.glassKeyBackground(look: GlassKey, inset: Int = 0): Drawable {
    val fill = when (look) {
        GlassKey.NORMAL -> getColor(R.color.glass_key)
        GlassKey.ACTION -> getColor(R.color.glass_key_action)
        GlassKey.ON -> getColor(R.color.glass_key_on)
        GlassKey.PRIMARY -> getProperPrimaryColor()
        GlassKey.DANGER -> getColor(R.color.glass_end)
    }
    val line = when (look) {
        GlassKey.PRIMARY, GlassKey.DANGER -> fill
        GlassKey.ON -> getColor(R.color.glass_key_on_line)
        else -> getColor(R.color.glass_key_line)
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
    val ripple = RippleDrawable(ColorStateList.valueOf(getColor(R.color.glass_key_on)), shape, mask)
    return if (inset == 0) ripple else InsetDrawable(ripple, inset)
}

fun Context.glassKeyColor(look: GlassKey) = when (look) {
    GlassKey.PRIMARY -> getColor(R.color.glass_on_accent)
    GlassKey.DANGER -> getColor(android.R.color.white)
    else -> glassColor(R.color.glass_bright)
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
        label.text = text
        label.setTextColor(color)
        label.typeface = context.glassFont(isBold = look == GlassKey.PRIMARY || look == GlassKey.DANGER)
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

/** The title of a screen with a small line below it. The search field goes to the glass. */
class GlassHeader(val title: TextView, val subtitle: TextView, val searchRow: LinearLayout) {
    fun setSubtitle(text: String) {
        // called at every layout
        if (subtitle.text.toString() == text) return
        subtitle.text = text
        subtitle.isVisible = text.isNotEmpty()
    }
}

private fun Context.glassText(size: Float, colorId: Int, isBold: Boolean = false) = TextView(this).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    setTextColor(context.glassColor(colorId))
    typeface = context.glassFont(isBold)
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
    includeFontPadding = false
}

/** Splits the search bar of commons: the menu stays at the top next to the title, the rest moves to the glass. */
fun MySearchMenu.setupGlassHeader(titleText: String, sheet: GlassSheet): GlassHeader {
    val title = context.glassText(TITLE_SIZE, R.color.glass_bright, isBold = true).apply { text = titleText }
    val subtitle = context.glassText(SMALL_SIZE, R.color.glass_muted).apply {
        isVisible = false
        setPadding(0, context.dp(3), 0, 0)
    }
    val texts = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        addView(title)
        addView(subtitle)
    }

    val toolbar = binding.topToolbar
    val icon = binding.topToolbarSearchIcon
    val field = binding.topToolbarSearch
    binding.toolbarContainer.removeAllViews()
    binding.searchBarContainer.removeAllViews()
    binding.searchBarContainer.setPadding(context.dp(SCREEN_SIDE), 0, context.dp(4), 0)
    binding.searchBarContainer.updateLayoutParams<ViewGroup.LayoutParams> { height = context.dp(TITLE_HEIGHT) }
    toolbar.setContentInsetsRelative(0, 0)
    val top = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        // otherwise the search field would get the focus at the start
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
        addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
    binding.searchBarContainer.addView(
        top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )

    val row = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(3), 0, context.dp(3), 0)
        icon.setPadding(context.dp(12), 0, context.dp(4), 0)
        addView(icon, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        field.setPadding(context.dp(10), 0, 0, 0)
        addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }
    sheet.addView(row, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(SEARCH_ROW_HEIGHT)))
    applyGlassSearchColors()
    return GlassHeader(title, subtitle, row)
}

/** Commons set these colors at every resume. */
fun MySearchMenu.applyGlassSearchColors() {
    binding.topToolbarSearch.apply {
        setTextColor(context.glassColor(R.color.glass_bright))
        setHintTextColor(context.glassColor(R.color.glass_muted))
        typeface = context.glassFont()
    }
    updateHintText(context.getString(R.string.matte_search_hint).replaceFirstChar { it.uppercase() })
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
    getChildAt(0)?.setPadding(context.dp(7), 0, context.dp(7), context.dp(4))
}

/** Moves the tabs of commons from the bottom to the title. */
fun MySearchMenu.addGlassTabs(tabs: TabLayout) {
    (tabs.parent as ViewGroup).removeView(tabs)
    addView(tabs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    tabs.applyGlassTabs()
}

private fun TextView.applyGlassTab(isActive: Boolean) {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, TAB_SIZE)
    typeface = context.glassFont(isActive)
    setTextColor(if (isActive) context.getColor(R.color.glass_on_accent) else context.glassColor(R.color.glass_text))
    background = if (isActive) {
        GradientDrawable().apply {
            setColor(context.getProperPrimaryColor())
            cornerRadius = 8 * resources.displayMetrics.density
        }
    } else {
        null
    }
    setPadding(context.dp(10), context.dp(5), context.dp(10), context.dp(5))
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
class GlassFilters(context: Context, names: List<String>, private val onSelected: (Int) -> Unit) : LinearLayout(context) {
    init {
        setPadding(context.dp(7), 0, context.dp(7), context.dp(8))
        names.forEachIndexed { index, name ->
            addView(TextView(context).apply {
                text = name
                setOnClickListener { onSelected(index) }
            })
        }
        select(0)
    }

    fun select(index: Int) = children.forEachIndexed { i, view -> (view as TextView).applyGlassTab(i == index) }
}

// ---------------------------------------------------------------- rows

/** Plain rows without any frames, the padding is the same as at the title. */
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

const val ROW_TEXT_START = 33
const val ROW_NAME_SIZE = 17f
const val ROW_INFO_SIZE = 13f

fun TextView.applyGlassText(size: Float, colorId: Int, isBold: Boolean = false) {
    TextViewCompat.setAutoSizeTextTypeWithDefaults(this, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    setTextColor(context.glassColor(colorId))
    typeface = context.glassFont(isBold)
}

/** A flat switch with slightly rounded corners, the colors come from commons. */
fun MaterialSwitch.applyGlassShape() {
    val density = resources.displayMetrics.density
    trackDecorationDrawable = null
    thumbIconDrawable = null
    trackDrawable = GradientDrawable().apply {
        setColor(-1)
        cornerRadius = 6 * density
        setSize(context.dp(40), context.dp(22))
    }
    val thumb = GradientDrawable().apply {
        setColor(-1)
        cornerRadius = 3 * density
        setSize(context.dp(14), context.dp(14))
    }
    thumbDrawable = InsetDrawable(thumb, context.dp(4))
    switchMinWidth = context.dp(40)
}

/** A row of commons with a contact: a plain icon instead of the avatar, when these are turned off. */
fun ConstraintLayout.applyGlassContact(
    image: ImageView,
    name: TextView,
    info: TextView?,
    drawableId: Int,
    iconColor: Int,
    hasAvatar: Boolean,
    endPadding: Int = SCREEN_SIDE,
) {
    applyGlassRow(if (info == null) 48 else 60, endPadding)
    if (!hasAvatar) image.applyGlassRowIcon(drawableId, iconColor)
    val start = context.dp(if (hasAvatar) 12 else ROW_TEXT_START - 20)
    arrayOf(name, info).forEach { view ->
        view?.updateLayoutParams<ConstraintLayout.LayoutParams> { marginStart = start }
        view?.typeface = context.glassFont()
    }
    name.setTextColor(context.glassColor(R.color.glass_bright))
    info?.setTextColor(context.glassColor(R.color.glass_muted))
    info?.alpha = 1f
}
