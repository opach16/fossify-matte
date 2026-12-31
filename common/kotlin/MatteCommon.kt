package org.fossify.@APP@.helpers

import android.app.LocaleManager
import android.content.Context
import android.graphics.drawable.InsetDrawable
import android.graphics.Typeface
import android.os.Build
import android.os.LocaleList
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.edit
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import java.io.IOException
import java.util.Locale
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.helpers.CUSTOM_FONT_FILE_NAME
import org.fossify.commons.helpers.CUSTOM_FONT_TYPE
import org.fossify.commons.helpers.FONT_TYPE_CUSTOM
import org.fossify.commons.helpers.FONT_TYPE_MONOSPACE
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.helpers.IS_SYSTEM_THEME_ENABLED
import org.fossify.commons.helpers.letterBackgroundColors
import org.fossify.commons.views.MySearchMenu
import org.fossify.@APP@.R

/**
 * The parts of the matte black look that are the same in every app.
 */
private const val MATTE_FONT = "CaskaydiaMonoNerdFontMono-Regular.ttf"
private const val ENGLISH = "en"
private const val SEARCH_HEIGHT = 46
private const val TAB_PADDING = 5
private const val TAB_MARGIN = 10
private const val FRAME_ROW_HEIGHT = 48

const val FRAME_PAYLOAD = "frame"
const val FRAME_PADDING = 12
const val FRAME_MARGIN = 10
const val FRAME_INNER_MARGIN = 6
const val SECTION_GAP = 14

/** the letters used for fast scrolling are next to the contacts */
const val FAST_SCROLLER_MARGIN = 34

private val matteAvatarColors = listOf(
    0xFF333333,
    0xFF46341A,
    0xFF452B2B,
    0xFF443C1E,
    0xFF2F373B,
)

/**
 * The apps are only in English, the other translations are not in the APK. This is for the dates and numbers, these
 * follow the language of the phone. The country stays, because the phone numbers without a prefix belong to it.
 */
fun Context.useEnglish() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val manager = getSystemService(LocaleManager::class.java)
        val english = LocaleList(manager.systemLocales[0].inEnglish())
        // kept by the system, so it is changed only once
        if (manager.applicationLocales != english) manager.applicationLocales = english
    }
    if (Locale.getDefault().language != ENGLISH) Locale.setDefault(Locale.getDefault().inEnglish())
}

private fun Locale.inEnglish(): Locale = Locale.Builder().setLanguage(ENGLISH).setRegion(country).build()

fun Context.setupMatteStyle() {
    useEnglish()
    // used by commons for every letter avatar, including the ones at notifications
    letterBackgroundColors.clear()
    letterBackgroundColors.addAll(matteAvatarColors)

    // the defaults are set only once, later changes made by the user in the settings are kept
    val prefs = getSharedPrefs()
    if (!prefs.contains(IS_SYSTEM_THEME_ENABLED)) {
        prefs.edit { putBoolean(IS_SYSTEM_THEME_ENABLED, false) }
    }

    if (!prefs.contains(CUSTOM_FONT_TYPE)) {
        val isFontSaved = try {
            val fontData = assets.open("fonts/$MATTE_FONT").use { it.readBytes() }
            FontHelper.saveFontData(this, fontData, MATTE_FONT)
        } catch (_: IOException) {
            false
        }

        prefs.edit {
            putInt(CUSTOM_FONT_TYPE, if (isFontSaved) FONT_TYPE_CUSTOM else FONT_TYPE_MONOSPACE)
            putString(CUSTOM_FONT_FILE_NAME, if (isFontSaved) MATTE_FONT else "")
        }
    }
}

/** Items that got moved or removed can leave the first or the last line of the frame at a wrong place. */
fun RecyclerView.Adapter<*>.refreshFrames(recyclerView: RecyclerView) {
    recyclerView.post { notifyItemRangeChanged(0, itemCount, FRAME_PAYLOAD) }
}

fun RecyclerView.Adapter<*>.refreshFramesOnRemoval(recyclerView: RecyclerView) {
    registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = refreshFrames(recyclerView)
    })
}

/** A row of a list that is drawn as a single frame. */
fun ViewGroup.applyMatteRowStyle(label: String, position: Int, count: Int, endMargin: Int = FRAME_MARGIN) {
    val isFirst = position == 0
    val frame = FrameDrawable(
        context = context,
        label = label,
        endText = count.toString(),
        isFirst = isFirst,
        isLast = position == count - 1,
        hasDivider = true,
    )

    val gap = if (isFirst) context.dp(SECTION_GAP) else 0
    val top = if (isFirst) gap + frame.contentOffset else 0
    val padding = context.dp(FRAME_PADDING)
    // the highlight of a selected item stays inside of the frame
    background = background?.let { InsetDrawable(it, 0, if (isFirst) gap + frame.lineOffset else 0, 0, 0) }
    foreground = InsetDrawable(frame, 0, gap, 0, 0)
    setPadding(padding, top, padding, 0)
    minimumHeight = top + context.dp(FRAME_ROW_HEIGHT)
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        marginStart = context.dp(FRAME_MARGIN)
        marginEnd = context.dp(endMargin)
        bottomMargin = 0
    }
}

fun ConstraintLayout.applyMatteContactStyle(image: View, name: View, label: String, position: Int, count: Int) {
    applyMatteRowStyle(label, position, count, FAST_SCROLLER_MARGIN)
    minHeight = minimumHeight
    image.beGone()
    name.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
}

/** Replaces the function of the same name in commons, the tabs are plain labels here. */
@Suppress("UNUSED_PARAMETER")
fun Context.updateBottomTabItemColors(view: View?, isActive: Boolean, drawableId: Int? = null) {
    view?.findViewById<ImageView>(org.fossify.commons.R.id.tab_item_icon)?.beGone()
    (view?.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(0, dp(TAB_MARGIN), 0, dp(TAB_MARGIN))
    view?.findViewById<TextView>(org.fossify.commons.R.id.tab_item_label)?.apply {
        typeface = Typeface.create(FontHelper.getTypeface(context), if (isActive) Typeface.BOLD else Typeface.NORMAL)
        setBackgroundColor(if (isActive) getProperPrimaryColor() else getColor(R.color.matte_line))
        setTextColor(if (isActive) getProperBackgroundColor() else getProperTextColor())
        setPadding(dp(FRAME_PADDING), dp(TAB_PADDING), dp(FRAME_PADDING), dp(TAB_PADDING))
    }
}

fun MySearchMenu.applyMatteSearchStyle() {
    val frame = FrameDrawable(context, context.getString(org.fossify.commons.R.string.search))
    binding.searchBarContainer.apply {
        setPadding(context.dp(FRAME_MARGIN), context.dp(FRAME_INNER_MARGIN), context.dp(FRAME_MARGIN), 0)
        updateLayoutParams<ViewGroup.LayoutParams> {
            height = context.dp(SEARCH_HEIGHT) + frame.lineOffset + context.dp(FRAME_INNER_MARGIN)
        }
    }
    binding.toolbarContainer.apply {
        updateLayoutParams<ViewGroup.LayoutParams> { height = ViewGroup.LayoutParams.MATCH_PARENT }
        background = frame
        defaultFocusHighlightEnabled = false
        setPadding(0, frame.lineOffset, 0, 0)
    }
    // these two are centered regardless of the padding
    arrayOf(binding.topToolbarSearchIcon, binding.topToolbarSearch).forEach {
        it.translationY = frame.lineOffset / 2f
    }
    updateHintText(context.getString(R.string.matte_search_hint))
}

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
