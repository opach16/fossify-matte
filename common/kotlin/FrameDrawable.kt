package org.fossify.@APP@.helpers

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.helpers.FontHelper
import org.fossify.@APP@.R

/**
 * A thin rectangular frame with a filled label sitting on its top line. One frame can span several
 * list items: the first one draws the top line, the last one the bottom line, all of them the sides.
 */
class FrameDrawable(
    private val context: Context,
    private val label: String,
    private val endText: String = "",
    private val isActive: Boolean = false,
    private val isFirst: Boolean = true,
    private val isLast: Boolean = true,
    private val hasDivider: Boolean = false,
) : Drawable() {
    private val density = context.resources.displayMetrics.density
    private val textHeight = context.getTextSize() * LABEL_SIZE_RATIO
    private val labelPadding = LABEL_PADDING * density
    private val backgroundColor = context.getProperBackgroundColor()
    private val labelColor =
        if (isActive) context.getProperPrimaryColor() else context.getColor(R.color.matte_line)

    private val linePaint = Paint().apply {
        style = Paint.Style.FILL
        color = if (isActive) context.getProperPrimaryColor() else context.getColor(R.color.matte_line)
    }

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = FontHelper.getTypeface(context)
        textSize = textHeight
    }

    private val labelPaint = TextPaint(textPaint).apply {
        typeface = Typeface.create(textPaint.typeface, Typeface.BOLD)
        color = if (isActive) backgroundColor else context.getProperTextColor()
    }

    private val labelHeight = labelPaint.fontMetrics.run { descent - ascent } + 2 * density

    /** the distance between the top of the view and the top line */
    val lineOffset = (labelHeight / 2).toInt()

    /** the space at the top that has to be kept free of any content */
    val contentOffset = labelHeight.toInt()

    /** the smallest width that fits both texts */
    val fullLabelWidth: Int
        get() {
            val endWidth = if (endText.isEmpty()) 0f else textPaint.measureText(endText) + 2 * labelPadding
            return (labelPaint.measureText(label) + endWidth + 2 * labelPadding + 4 * LABEL_MARGIN * density).toInt()
        }

    override fun draw(canvas: Canvas) {
        val stroke = density.coerceAtLeast(1f)
        val left = bounds.left.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        val top = bounds.top + if (isFirst) lineOffset.toFloat() else 0f

        canvas.drawRect(left, top, left + stroke, bottom, linePaint)
        canvas.drawRect(right - stroke, top, right, bottom, linePaint)
        if (isLast) {
            canvas.drawRect(left, bottom - stroke, right, bottom, linePaint)
        }

        if (isFirst) {
            canvas.drawRect(left, top, right, top + stroke, linePaint)
            drawLabels(canvas, left, right)
        } else if (hasDivider) {
            linePaint.withAlpha(DIVIDER_ALPHA) {
                canvas.drawRect(left + stroke, top, right - stroke, top + stroke, it)
            }
        }
    }

    private fun drawLabels(canvas: Canvas, left: Float, right: Float) {
        val margin = LABEL_MARGIN * density
        val top = bounds.top.toFloat()
        val baseline = top + density - labelPaint.fontMetrics.ascent
        var end = right - margin
        if (endText.isNotEmpty()) {
            val start = end - textPaint.measureText(endText) - 2 * labelPadding
            textPaint.color = backgroundColor
            canvas.drawRect(start, top, end, top + labelHeight, textPaint)
            textPaint.color = context.getColor(R.color.matte_muted)
            canvas.drawText(endText, start + labelPadding, baseline, textPaint)
            end = start - margin
        }

        val start = left + margin
        val available = (end - start - 2 * labelPadding).coerceAtLeast(0f)
        val text = TextUtils.ellipsize(label, labelPaint, available, TextUtils.TruncateAt.END).toString()
        if (text.isNotEmpty()) {
            val textColor = labelPaint.color
            labelPaint.color = labelColor
            canvas.drawRect(start, top, start + labelPaint.measureText(text) + 2 * labelPadding, top + labelHeight, labelPaint)
            labelPaint.color = textColor
            canvas.drawText(text, start + labelPadding, baseline, labelPaint)
        }
    }

    private fun Paint.withAlpha(value: Int, block: (Paint) -> Unit) {
        val previous = alpha
        alpha = value
        block(this)
        alpha = previous
    }

    override fun setAlpha(alpha: Int) {}

    // the colors come from the theme, the filters applied by the views would paint it over
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        private const val LABEL_SIZE_RATIO = 0.8f
        private const val LABEL_PADDING = 7f
        private const val LABEL_MARGIN = 8f
        private const val DIVIDER_ALPHA = 110
    }
}
