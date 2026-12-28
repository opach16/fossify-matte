package org.fossify.filemanager.helpers

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getParentPath
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.internalStoragePath
import org.fossify.commons.helpers.FontHelper
import org.fossify.filemanager.R
import org.fossify.filemanager.activities.MimeTypesActivity
import org.fossify.filemanager.databinding.ItemDecompressionListFileDirBinding
import org.fossify.filemanager.databinding.ItemManageFavoriteBinding
import org.fossify.filemanager.databinding.ItemStorageVolumeBinding
import org.fossify.filemanager.models.ListItem

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val ICON_MARGIN = 4
private const val CARD_PADDING = 10
private const val FREE_SPACE_SIZE = 36f

/** The name of the opened folder, or of the kind of the list if the files come from many folders. */
fun Context.getMatteListLabel(items: List<ListItem>, isSingleFolder: Boolean): String {
    val folder = items.firstOrNull { it.path.isNotEmpty() }?.path?.getParentPath().orEmpty()
    return when {
        this is MimeTypesActivity -> getString(R.string.matte_files)
        !isSingleFolder -> getString(R.string.recents)
        folder == internalStoragePath -> getString(R.string.internal)
        else -> folder.substringAfterLast('/').ifEmpty { "/" }
    }
}

/** All rows of a list share one frame, including the folders between the search results. */
fun View.applyMatteFileRow(label: String, isSearching: Boolean, position: Int, count: Int) {
    val row = this as ViewGroup
    row.applyMatteRowStyle(if (isSearching) context.getString(R.string.matte_results) else label, position, count)
    row.setPadding(context.dp(ICON_MARGIN), row.paddingTop, context.dp(FRAME_PADDING), 0)
    // the paddings and the font of the row itself are made for a list without frames
    row.findViewById<View>(R.id.item_holder)?.setPadding(0, 0, 0, 0)
    arrayOf(R.id.item_name, R.id.item_details, R.id.item_date, R.id.item_section).forEach {
        row.findViewById<TextView>(it)?.typeface = FontHelper.getTypeface(context)
    }
}

fun ItemDecompressionListFileDirBinding.applyMatteStyle(position: Int, count: Int) {
    val context = root.context
    root.background = context.getDrawable(org.fossify.commons.R.drawable.selector_clickable)
    root.applyMatteRowStyle(context.getString(R.string.matte_archive), position, count)
    root.setPadding(context.dp(ICON_MARGIN), root.paddingTop, context.dp(FRAME_PADDING), 0)
    itemName.typeface = FontHelper.getTypeface(context)
    // the name is aligned to the icon, that would be centered on the frame line in the first row
    itemIcon.updateLayoutParams<RelativeLayout.LayoutParams> { removeRule(RelativeLayout.CENTER_VERTICAL) }
}

fun ItemManageFavoriteBinding.applyMatteStyle(position: Int, count: Int) {
    val context = root.context
    root.applyMatteRowStyle(context.getString(org.fossify.commons.R.string.favorites), position, count)
    root.setPadding(root.paddingLeft, root.paddingTop, 0, 0)
}

/** The free space is a card of its own, the kinds of files below it are rows of another one. */
fun ItemStorageVolumeBinding.applyMatteStyle() {
    val context = root.context
    val primaryColor = context.getProperPrimaryColor()
    val lineColor = context.getColor(R.color.matte_line)
    val margin = context.dp(FRAME_MARGIN)
    val padding = context.dp(CARD_PADDING)
    val gap = context.dp(SECTION_GAP)

    val card = FrameDrawable(context, storageName.text.toString(), isActive = true)
    storageName.beGone()
    freeSpaceValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, FREE_SPACE_SIZE)
    totalSpace.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = padding }
    freeSpaceHolder.background = card
    freeSpaceHolder.setPadding(context.dp(FRAME_PADDING), card.contentOffset, context.dp(FRAME_PADDING), 0)
    freeSpaceHolder.updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(margin, gap, margin, 0) }

    val rows = arrayOf(imagesHolder, videosHolder, audioHolder, documentsHolder, archivesHolder, othersHolder)
    rows.forEachIndexed { index, row ->
        val isFirst = index == 0
        val frame = FrameDrawable(
            context = context,
            label = context.getString(R.string.matte_files),
            isFirst = isFirst,
            isLast = index == rows.lastIndex,
            hasDivider = true,
        )
        row.foreground = frame
        row.setPadding(context.dp(FRAME_PADDING), padding + if (isFirst) frame.contentOffset else 0, context.dp(FRAME_PADDING), 0)
        row.updateLayoutParams<ViewGroup.MarginLayoutParams> { setMargins(margin, if (isFirst) gap else 0, margin, 0) }
    }

    arrayOf(
        mainStorageUsageProgressbar, imagesProgressbar, videosProgressbar, audioProgressbar,
        documentsProgressbar, archivesProgressbar, othersProgressbar
    ).forEach {
        it.setIndicatorColor(primaryColor)
        it.trackColor = lineColor
        it.trackStopIndicatorSize = 0
    }
}
