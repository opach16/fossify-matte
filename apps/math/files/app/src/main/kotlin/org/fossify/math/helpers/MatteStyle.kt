package org.fossify.math.helpers

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.helpers.FontHelper
import org.fossify.math.R
import org.fossify.math.databinding.ActivityMainBinding
import org.fossify.math.databinding.ItemUnitTypeBinding
import org.fossify.math.databinding.ViewConverterBinding
import org.fossify.math.databinding.ViewUnitConverterBinding

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val DISPLAY_PADDING = 12
private const val TILE_PADDING = 4
private const val TILE_TEXT_SIZE = 12f

private enum class KeyStyle { DIGIT, ACTION, PRIMARY }

/** The views are shared with the widget, so they are plain ones that ignore the font from the settings. */
fun View.applyMatteFont() {
    when (this) {
        is TextView -> typeface = FontHelper.getTypeface(context)
        is ViewGroup -> children.forEach { it.applyMatteFont() }
    }
}

private fun TextView.applyMatteKey(style: KeyStyle) {
    val line = context.getColor(R.color.matte_line)
    val primary = context.getProperPrimaryColor()
    background = GradientDrawable().apply {
        setColor(
            when (style) {
                KeyStyle.DIGIT -> Color.TRANSPARENT
                KeyStyle.ACTION -> line
                KeyStyle.PRIMARY -> primary
            }
        )
        setStroke(context.dp(1), if (style == KeyStyle.PRIMARY) primary else line)
    }
    foreground = context.getDrawable(org.fossify.commons.R.drawable.ripple_background)
    setTextColor(if (style == KeyStyle.PRIMARY) context.getProperBackgroundColor() else context.getProperTextColor())
}

private fun View.setMatteSidePadding() {
    // together with the margins of the keys it is the same as at the frames in the other apps
    val side = (context.dp(FRAME_MARGIN) - resources.getDimensionPixelSize(R.dimen.button_layout_margin)).coerceAtLeast(0)
    setPadding(side, 0, side, side)
}

fun ActivityMainBinding.applyMatteStyle() {
    val holder = calculatorHolder ?: return
    val context = root.context
    holder.applyMatteFont()
    holder.setMatteSidePadding()

    arrayOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9, btnDecimal)
        .forEach { it?.applyMatteKey(KeyStyle.DIGIT) }
    arrayOf(btnPercent, btnPower, btnRoot, btnClear, btnReset, btnDivide, btnMultiply, btnPlus, btnMinus)
        .forEach { it?.applyMatteKey(KeyStyle.ACTION) }
    btnEquals?.applyMatteKey(KeyStyle.PRIMARY)

    // the formula and the result are two views at the same frame
    val label = context.getString(R.string.matte_result)
    val margin = root.resources.getDimensionPixelSize(R.dimen.button_layout_margin)
    val padding = context.dp(DISPLAY_PADDING)
    formula?.apply {
        val frame = FrameDrawable(context, label, isActive = true, isLast = false)
        background = frame
        // the label is at the other side, in landscape every bit of the height is needed
        includeFontPadding = false
        setPadding(padding, frame.lineOffset, padding, 0)
        updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(margin, 0, margin, 0) }
    }
    result?.apply {
        background = FrameDrawable(context, label, isActive = true, isFirst = false)
        setPadding(padding, 0, padding, 0)
        updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(margin, 0, margin, context.dp(FRAME_INNER_MARGIN)) }
    }
}

/** The longest names have to fit in the tiles with the wider font too. */
fun ItemUnitTypeBinding.applyMatteStyle() {
    root.applyMatteFont()
    val side = root.context.dp(TILE_PADDING)
    unitBackground.setPadding(side, unitBackground.paddingTop, side, unitBackground.paddingBottom)
    unitLabel.textSize = TILE_TEXT_SIZE
}

fun ViewUnitConverterBinding.applyMatteStyle() {
    converterHolder.applyMatteFont()
    converterHolder.setMatteSidePadding()
    arrayOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9, btnDecimal)
        .forEach { it.applyMatteKey(KeyStyle.DIGIT) }
    arrayOf(btnClear, btnPlusMinus).forEach { it.applyMatteKey(KeyStyle.ACTION) }
}

fun ViewConverterBinding.applyMatteStyle() {
    topUnitHolder.applyMatteUnit(R.string.matte_from, isActive = true)
    bottomUnitHolder.applyMatteUnit(R.string.matte_to, isActive = false)
    arrayOf(topUnitSymbol, bottomUnitSymbol).forEach { it.applyMatteKey(KeyStyle.ACTION) }
}

private fun View.applyMatteUnit(labelId: Int, isActive: Boolean) {
    val frame = FrameDrawable(context, context.getString(labelId), isActive = isActive)
    val margin = resources.getDimensionPixelSize(R.dimen.button_layout_margin)
    background = frame
    foreground = context.getDrawable(org.fossify.commons.R.drawable.ripple_background)
    setPadding(paddingLeft, frame.contentOffset, paddingRight, 0)
    updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(margin, 0, margin, margin) }
}
