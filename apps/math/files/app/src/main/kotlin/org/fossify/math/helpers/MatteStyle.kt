package org.fossify.math.helpers

import android.content.res.Configuration
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.NestedScrollView
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.helpers.FontHelper
import org.fossify.math.R
import org.fossify.math.databinding.ActivityMainBinding
import org.fossify.math.databinding.ItemUnitTypeBinding
import org.fossify.math.databinding.ViewConverterBinding
import org.fossify.math.databinding.ViewUnitConverterBinding
import org.fossify.math.helpers.converters.Converter
import org.fossify.math.helpers.converters.ValueWithUnit
import org.fossify.math.models.History
import java.math.BigDecimal

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val DIGIT_SIZE = 22f
private const val HISTORY_SIZE = 17f
private const val HISTORY_COUNT = 3
private const val HISTORY_DELAY = 400L
private const val DISPLAY_SIDE = 13
private const val DISPLAY_WEIGHT = 5f
private const val DISPLAY_WEIGHT_LANDSCAPE = 1.6f
private const val RESULT_LINES = 3
private const val RESULT_WIDTH_RATIO = 0.6f
private const val KEY_SIDE_MARGIN = 2
private const val KEY_TOP_MARGIN = 5
private const val UNIT_HEIGHT = 46
private const val VALUE_MIN_SIZE = 9
private const val UNITS_WEIGHT = 5f
private const val TILE_PADDING = 4
private const val TILE_TEXT_SIZE = 12f

/** The views are shared with the widget, so they are plain ones that ignore the font from the settings. */
fun View.applyMatteFont() {
    when (this) {
        is TextView -> typeface = FontHelper.getTypeface(context)
        is ViewGroup -> children.forEach { it.applyMatteFont() }
    }
}

private fun TextView.applyMatteKey(look: GlassKey) {
    applyGlassKey(look)
    typeface = context.glassFont(isBold = look != GlassKey.NORMAL)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, DIGIT_SIZE)
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        val side = context.dp(KEY_SIDE_MARGIN)
        val top = context.dp(KEY_TOP_MARGIN)
        setMargins(side, top, side, top)
    }
}

/** Every row of the keys gets the same height, the rest belongs to the display. */
private fun ViewGroup.splitHeight(display: View, weight: Float) {
    val side = context.dp(KEY_SIDE_MARGIN + 3)
    setPadding(0, 0, 0, side)
    // the original sum is bigger than these weights
    (this as? LinearLayout)?.weightSum = 0f
    children.forEach {
        val isDisplay = it == display
        it.updateLayoutParams<LinearLayout.LayoutParams> {
            height = 0
            this.weight = if (isDisplay) weight else 1f
        }
        if (!isDisplay) it.setPadding(side, 0, side, 0)
    }
}

fun ActivityMainBinding.applyMatteStyle() {
    val holder = calculatorHolder ?: return
    val formula = formula ?: return
    val result = result ?: return
    val context = root.context
    mainToolbar.applyGlassTitle("")
    if (mainToolbar.findViewById<View>(R.id.matte_tabs) == null) {
        val names = listOf(R.string.matte_counting, R.string.matte_converter).map { context.getString(it) }
        val tabs = GlassFilters(context, names) {
            if (it == 1) mainToolbar.menu.performIdentifierAction(R.id.unit_converter, 0)
        }
        tabs.id = R.id.matte_tabs
        mainToolbar.menu.findItem(R.id.unit_converter).isVisible = false
        mainToolbar.setContentInsetsRelative(0, 0)
        mainToolbar.addView(tabs)
    }

    if (formula.parent == holder) {
        holder.addMatteDisplay(formula, result) { mainToolbar.menu.performIdentifierAction(R.id.history, 0) }
    }

    arrayOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9, btnDecimal)
        .forEach { it?.applyMatteKey(GlassKey.NORMAL) }
    arrayOf(btnPercent, btnPower, btnRoot, btnClear, btnReset, btnDivide, btnMultiply, btnPlus, btnMinus)
        .forEach { it?.applyMatteKey(GlassKey.ACTION) }
    btnEquals?.applyMatteKey(GlassKey.FILLED)

    formula.setTextColor(context.getColor(R.color.glass_bright))
    formula.typeface = context.glassFont()
    result.setTextColor(context.getProperPrimaryColor())
    result.typeface = context.glassFont(isBold = true)
}

/** The last calculations continue into the current one, that is a single line. */
private fun ViewGroup.addMatteDisplay(formula: TextView, result: TextView, openHistory: () -> Unit) {
    val lines = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.BOTTOM
    }
    val current = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    val display = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(DISPLAY_SIDE), 0, context.dp(DISPLAY_SIDE), context.dp(10))
        addView(lines, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(current, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    removeView(formula)
    removeView(result)
    arrayOf(formula, result).forEach {
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, DIGIT_SIZE)
        it.setPadding(0, context.dp(6), 0, context.dp(6))
    }
    formula.gravity = Gravity.START or Gravity.CENTER_VERTICAL
    result.gravity = Gravity.END or Gravity.CENTER_VERTICAL
    result.isSingleLine = false
    result.maxLines = RESULT_LINES
    result.maxWidth = (resources.displayMetrics.widthPixels * RESULT_WIDTH_RATIO).toInt()
    current.addView(formula, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(12) })
    current.addView(result, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val frame = GlassFrame(context).apply {
        setContent(display)
        title.text = context.getString(R.string.app_launcher_name)
        subtitle.text = context.getString(org.fossify.math.R.string.history).lowercase()
        subtitle.setOnClickListener { openHistory() }
    }
    addView(frame, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    splitHeight(frame, if (isLandscape) DISPLAY_WEIGHT_LANDSCAPE else DISPLAY_WEIGHT)

    val refresh = Runnable {
        HistoryHelper(context.applicationContext).getHistory { lines.showMatteHistory(it, formula, result) }
    }
    refresh.run()
    // the entry is saved in the background after the result has been shown
    result.doAfterTextChanged {
        result.removeCallbacks(refresh)
        result.postDelayed(refresh, HISTORY_DELAY)
    }
}

private fun LinearLayout.showMatteHistory(history: List<History>, formula: TextView, result: TextView) {
    removeAllViews()
    val isCurrentSaved = history.firstOrNull()?.let {
        it.result == result.text.toString() && it.formula == formula.text.toString()
    } == true
    history.drop(if (isCurrentSaved) 1 else 0).take(HISTORY_COUNT).reversed().forEach { entry ->
        val row = LinearLayout(context)
        val texts = arrayOf(entry.formula, entry.result).map { value ->
            TextView(context).apply {
                text = value
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                typeface = context.glassFont()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, HISTORY_SIZE)
                setTextColor(context.getColor(R.color.glass_muted))
                setPadding(0, context.dp(6), 0, context.dp(6))
            }
        }
        row.addView(texts[0], LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(texts[1])
        addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}

/** The longest names have to fit in the tiles with the wider font too. */
fun ItemUnitTypeBinding.applyMatteStyle() {
    root.applyMatteFont()
    val side = root.context.dp(TILE_PADDING)
    unitBackground.background = root.context.glassKeyBackground(GlassKey.NORMAL)
    unitBackground.setPadding(side, unitBackground.paddingTop, side, unitBackground.paddingBottom)
    unitLabel.textSize = TILE_TEXT_SIZE
}

fun ViewUnitConverterBinding.applyMatteStyle() {
    val context = converterHolder.context
    arrayOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9, btnDecimal)
        .forEach { it.applyMatteKey(GlassKey.NORMAL) }
    arrayOf(btnClear, btnPlusMinus).forEach { it.applyMatteKey(GlassKey.ACTION) }

    if (converterHolder.findViewById<View>(R.id.matte_swap) == null) {
        val swap = GlassButton(context)
        swap.id = R.id.matte_swap
        swap.setOnClickListener { viewConverter.root.switch() }
        converterHolder.addView(swap, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val units = viewConverter.root
        converterHolder.removeView(units)
        val frame = GlassFrame(context)
        frame.setContent(units)
        converterHolder.addView(frame, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        converterHolder.splitHeight(frame, UNITS_WEIGHT)
        swap.updateLayoutParams<LinearLayout.LayoutParams> {
            weight = 0f
            height = context.dp(KEY_HEIGHT)
            val side = context.dp(KEY_SIDE_MARGIN + 5)
            setMargins(side, context.dp(KEY_TOP_MARGIN), side, 0)
        }
    }
    // the activity changes the colors of all the texts at every resume
    converterHolder.findViewById<GlassButton>(R.id.matte_swap)
        .set(context.getString(R.string.matte_swap), R.drawable.ic_swap_vertical_vector, GlassKey.PRIMARY)
}

fun ViewConverterBinding.applyMatteStyle() {
    val context = root.context
    root.orientation = LinearLayout.VERTICAL
    swapButton?.beGone()
    topUnitHolder.applyMatteUnit(topUnitName, topUnitText, isSource = true)
    bottomUnitHolder.applyMatteUnit(bottomUnitName, bottomUnitText, isSource = false)
    arrayOf(topUnitSymbol, bottomUnitSymbol).forEach { it.beGone() }
    topUnitHolder.setBackgroundColor(context.getColor(R.color.glass_key_action))
}

private fun ConstraintLayout.applyMatteUnit(name: TextView, value: TextView, isSource: Boolean) {
    updateLayoutParams<LinearLayout.LayoutParams> {
        width = ViewGroup.LayoutParams.MATCH_PARENT
        height = context.dp(UNIT_HEIGHT)
        weight = 0f
        setMargins(0, 0, 0, 0)
    }
    val side = context.dp(DISPLAY_SIDE)
    setPadding(side, 0, side, 0)
    arrayOf(name, value).forEach {
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, HISTORY_SIZE)
        it.setTextColor(context.getColor(R.color.glass_bright))
        it.typeface = context.glassFont(isBold = !isSource)
    }
    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
        value, VALUE_MIN_SIZE, HISTORY_SIZE.toInt(), 1, TypedValue.COMPLEX_UNIT_SP
    )
    name.setPadding(0, 0, name.paddingRight, 0)
    name.gravity = Gravity.CENTER_VERTICAL
    name.updateLayoutParams<ConstraintLayout.LayoutParams> {
        setMargins(0, 0, 0, 0)
        marginStart = 0
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    }
    value.updateLayoutParams<ConstraintLayout.LayoutParams> {
        setMargins(0, 0, 0, 0)
        marginEnd = 0
        topToBottom = ConstraintLayout.LayoutParams.UNSET
        topToTop = ConstraintLayout.LayoutParams.PARENT_ID
        startToStart = ConstraintLayout.LayoutParams.UNSET
        startToEnd = name.id
        endToStart = ConstraintLayout.LayoutParams.UNSET
        endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        marginStart = context.dp(12)
    }
}

/** All the other units are below the chosen two, a tap makes one of them the source. */
fun ViewConverterBinding.showMatteUnits(
    converter: Converter,
    value: ValueWithUnit<Converter.Unit>,
    target: Converter.Unit,
    format: (BigDecimal) -> String,
    onPicked: (Converter.Unit) -> Unit,
) {
    val context = root.context
    val list = root.findViewById(R.id.matte_units) ?: LinearLayout(context).also {
        it.id = R.id.matte_units
        it.orientation = LinearLayout.VERTICAL
        val scroll = NestedScrollView(context).apply {
            isVerticalFadingEdgeEnabled = true
            addView(it)
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    val units = converter.units.filter { it != value.unit && it != target }
    while (list.childCount > units.size) list.removeViewAt(list.childCount - 1)
    while (list.childCount < units.size) list.addView(createMatteUnitRow())
    units.forEachIndexed { index, unit ->
        val row = list.getChildAt(index) as LinearLayout
        (row.getChildAt(0) as TextView).text = context.getString(unit.nameResId)
        (row.getChildAt(1) as TextView).text = format(converter.convert(value, unit).value)
        row.setOnClickListener { onPicked(unit) }
    }
    list.isVisible = true
}

private fun ViewConverterBinding.createMatteUnitRow() = LinearLayout(root.context).apply {
    val side = context.dp(DISPLAY_SIDE)
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = context.dp(UNIT_HEIGHT)
    setPadding(side, 0, side, 0)
    background = context.getDrawable(org.fossify.commons.R.drawable.ripple_background)
    repeat(2) { index ->
        addView(TextView(context).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            typeface = context.glassFont()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, HISTORY_SIZE)
            setTextColor(context.getColor(R.color.glass_text))
            gravity = if (index == 0) Gravity.START else Gravity.END
        }, LinearLayout.LayoutParams(if (index == 0) ViewGroup.LayoutParams.WRAP_CONTENT else 0, ViewGroup.LayoutParams.WRAP_CONTENT, index.toFloat()).apply {
            marginStart = if (index == 0) 0 else context.dp(12)
        })
    }
}
