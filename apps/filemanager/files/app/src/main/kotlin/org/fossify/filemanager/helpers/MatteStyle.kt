package org.fossify.filemanager.helpers

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.StatFs
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import java.util.Calendar
import java.util.Date
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.formatDate
import org.fossify.commons.extensions.formatSize
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.extensions.getTimeFormat
import org.fossify.commons.extensions.internalStoragePath
import org.fossify.commons.extensions.isPathOnOTG
import org.fossify.commons.extensions.isPathOnSD
import org.fossify.commons.helpers.DATE_FORMAT
import org.fossify.commons.models.RadioItem
import org.fossify.filemanager.R
import org.fossify.filemanager.activities.MainActivity
import org.fossify.filemanager.activities.ResourcesActivity
import org.fossify.filemanager.adapters.ResourceRow
import org.fossify.filemanager.databinding.ActivityMainBinding
import org.fossify.filemanager.databinding.ActivityResourcesBinding
import org.fossify.filemanager.databinding.ItemDecompressionListFileDirBinding
import org.fossify.filemanager.databinding.ItemManageFavoriteBinding
import org.fossify.filemanager.databinding.ItemStorageVolumeBinding
import org.fossify.filemanager.extensions.config
import org.fossify.filemanager.fragments.ItemsFragment
import org.fossify.filemanager.models.ListItem

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val SIDE = 13
private const val LABEL_ROW = 28
private const val RESOURCES = -2
private const val FREE_SPACE_SIZE = 34f

// ---------------------------------------------------------------- main screen

/** The lists are in the line of the frame and the folder in its first row, the search and new files below it. */
fun ActivityMainBinding.setupMatteGlass(activity: MainActivity) {
    val pager = mainViewPager
    val tabs = mainTabsHolder
    tabs.beGone()
    pager.updateLayoutParams<RelativeLayout.LayoutParams> { removeRule(RelativeLayout.ABOVE) }
    val sheet = mainHolder.addGlassSheet(pager)
    val header = mainMenu.setupGlassHeader(activity.getString(org.fossify.commons.R.string.files_tab), sheet)

    // the pages can be hidden in the settings, or missing when another app wants a file
    fun pageOf(labelId: Int) = (0 until tabs.tabCount).firstOrNull {
        val label = tabs.getTabAt(it)?.customView?.findViewById<TextView>(org.fossify.commons.R.id.tab_item_label)
        label?.text?.toString() == activity.getString(labelId)
    } ?: -1

    val filesPage = pageOf(org.fossify.commons.R.string.files_tab)
    val recentsPage = pageOf(R.string.recents)
    val storagePage = pageOf(org.fossify.commons.R.string.storage)
    fun files() = pager.findViewById<ItemsFragment>(R.id.items_fragment)

    val heading = sheet.frame.addHeading()
    heading.title.setOnClickListener { if (pager.currentItem == filesPage) files()?.showPath(activity) }
    heading.info.setOnClickListener { if (storagePage != -1) pager.currentItem = storagePage }

    val pages = listOf(
        filesPage to org.fossify.commons.R.string.files_tab,
        recentsPage to R.string.recents,
        storagePage to org.fossify.commons.R.string.storage,
        RESOURCES to R.string.matte_resources,
    ).filter { it.first != -1 }
    val filters = GlassFilters(activity, pages.map { activity.getString(it.second) }) {
        val page = pages[it].first
        if (page == RESOURCES) activity.startActivity(Intent(activity, ResourcesActivity::class.java)) else pager.currentItem = page
    }
    filters.tab(pages.lastIndex).id = R.id.resources
    mainMenu.addGlassFilters(filters)
    val isSaving = activity.intent.action == Intent.ACTION_CREATE_DOCUMENT
    val add = header.addSearchAction(activity.getString(if (isSaving) org.fossify.commons.R.string.save else R.string.matte_new)) {
        files()?.findViewById<View>(R.id.items_fab)?.performClick()
    }
    val back = header.addSearchAction(activity.getString(R.string.matte_back)) { activity.onBackPressedDispatcher.onBackPressed() }
    back.setTextColor(activity.glassColor(R.color.glass_muted))
    sheet.addSelection(activity, header.searchRow, activity.fileVerbs())

    val freeSpace = FreeSpace(activity)
    var selected = -1
    root.viewTreeObserver.addOnGlobalLayoutListener {
        val page = pager.currentItem
        val fragment = files()
        fragment?.findViewById<View>(R.id.items_fab)?.isVisible = false
        fragment?.getBreadcrumbs()?.isVisible = false
        val path = fragment?.currentPath.orEmpty()
        val isFiles = page == filesPage
        val folder = if ((fragment?.getBreadcrumbs()?.getItemCount() ?: 0) <= 1) "" else path.substringAfterLast('/').ifEmpty { "/" }
        // the other lists are only what the tab says
        heading.isVisible = isFiles
        heading.set(if (folder.isEmpty()) activity.getString(R.string.matte_storage) else "$folder/", if (isFiles && path.isNotEmpty()) freeSpace.get(path) else "")
        back.isVisible = isFiles && (fragment?.getBreadcrumbs()?.getItemCount() ?: 0) > 1
        val index = pages.indexOfFirst { it.first == page }
        if (index != selected) {
            selected = index
            filters.select(index)
        }
        filters.tab(pages.lastIndex).isVisible = activity.callingActivity == null && !isSaving
        add.isVisible = isFiles
    }

}

/** The first ones that are possible, the rest is in the menu. */
private fun Context.fileVerbs() = listOf(
    listOf(
        // when another app asks for files, picking them is the only thing to do
        GlassVerb(R.id.cab_confirm_selection, getString(org.fossify.commons.R.string.ok), GlassKey.PRIMARY),
        GlassVerb(R.id.cab_remove, getString(R.string.matte_remove), GlassKey.DELETE),
        GlassVerb(R.id.cab_copy_to, getString(org.fossify.commons.R.string.copy), GlassKey.PRIMARY)
    ),
    listOf(GlassVerb(R.id.cab_move_to, getString(org.fossify.commons.R.string.move))),
    listOf(GlassVerb(R.id.cab_delete, getString(org.fossify.commons.R.string.delete), GlassKey.DELETE)),
)

/** The way to the opened folder, the last row leads to the other storages. */
private fun ItemsFragment.showPath(activity: MainActivity) {
    val crumbs = getBreadcrumbs()
    val last = crumbs.getItemCount() - 1
    if (last < 0) return
    if (last == 0) {
        breadcrumbClicked(0)
        return
    }

    val folders = (last downTo 0).map {
        val name = crumbs.getItem(it).name.trim('/')
        RadioItem(it + 1, name.ifEmpty { crumbs.getItem(it).path })
    }
    val other = RadioItem(0, activity.getString(R.string.matte_other_storage))
    RadioGroupDialog(activity, ArrayList(folders + other), last + 1) {
        val index = it as Int
        when (index) {
            0 -> breadcrumbClicked(0)
            // the first crumb opens the storages in the original, here it is only a folder
            1 -> openPath(crumbs.getItem(0).path)
            else -> breadcrumbClicked(index - 1)
        }
    }
}

/** Read again only when the folder changes, the title asks at every layout. */
private class FreeSpace(private val context: Context) {
    private var path = ""
    private var text = ""

    fun get(newPath: String): String {
        if (newPath != path) {
            path = newPath
            text = try {
                val name = when {
                    context.isPathOnOTG(newPath) -> context.getString(org.fossify.commons.R.string.usb)
                    context.isPathOnSD(newPath) -> context.getString(org.fossify.commons.R.string.sd_card)
                    newPath.startsWith(context.internalStoragePath) -> context.getString(R.string.matte_storage)
                    else -> ""
                }
                if (name.isEmpty()) newPath else context.getString(R.string.matte_free, StatFs(newPath).availableBytes.formatSize())
            } catch (_: IllegalArgumentException) {
                newPath
            }
        }
        return text
    }
}

// ---------------------------------------------------------------- files

/** A date without the year when it is the current one. The format picked in the settings has priority. */
private fun Context.formatGlassDate(time: Long): String {
    if (getSharedPrefs().contains(DATE_FORMAT)) return time.formatDate(this, config.dateFormat, getTimeFormat())
    val now = Calendar.getInstance()
    val date = Calendar.getInstance().apply { timeInMillis = time }
    val isThisYear = now.get(Calendar.YEAR) == date.get(Calendar.YEAR)
    val isToday = isThisYear && now.get(Calendar.DAY_OF_YEAR) == date.get(Calendar.DAY_OF_YEAR)
    return if (isToday) {
        "${getString(org.fossify.commons.R.string.today).lowercase()}, ${DateFormat.format(getTimeFormat(), Date(time))}"
    } else {
        DateFormat.format(if (isThisYear) "d MMMM" else "d MMMM yyyy", Date(time)).toString()
    }
}

/** The name with the date below it and the size at the end, the names of folders above the search results are only labels. */
fun View.applyMatteFileRow(item: ListItem) {
    if (item.isSectionTitle) {
        findViewById<View>(R.id.item_icon)?.isVisible = false
        findViewById<TextView>(R.id.item_section)?.apply {
            applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
            setPadding(context.dp(SIDE), context.dp(8), context.dp(SIDE), context.dp(4))
        }
        setPadding(0, 0, 0, 0)
        return
    }

    val count = findViewById<TextView>(R.id.item_details).text
    applyMatteRow(
        isFolder = item.isDirectory,
        info = if (item.isDirectory) count else context.formatGlassDate(item.modified),
        end = if (item.isDirectory) "" else item.size.formatSize(),
    )
}

/** Another app gets its own icon, everything in it looks like the files of the phone. */
fun View.applyMatteResourceRow(row: ResourceRow, label: String) {
    val document = row.document
    val isFile = document != null && !document.isDirectory
    val info = if (isFile && document!!.modified > 0) context.formatGlassDate(document.modified) else if (isFile) "" else row.details
    applyMatteRow(document?.isDirectory == true, info, if (isFile) row.details else "", row.icon)

    val frame = this as FrameLayout
    val text = frame.findViewById(R.id.matte_label) ?: TextView(context).also {
        it.id = R.id.matte_label
        it.setPadding(context.dp(SIDE), context.dp(8), context.dp(SIDE), 0)
        frame.addView(it, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(LABEL_ROW)))
    }
    text.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    text.text = label
    text.isVisible = label.isNotEmpty()
    frame.findViewById<View>(R.id.item_holder).updateLayoutParams<FrameLayout.LayoutParams> {
        topMargin = if (label.isEmpty()) 0 else context.dp(LABEL_ROW)
    }
}

private fun View.applyMatteRow(
    isFolder: Boolean,
    info: CharSequence,
    end: CharSequence,
    appIcon: Drawable? = null,
) {
    val holder = findViewById<ConstraintLayout>(R.id.item_holder)
    val name = findViewById<TextView>(R.id.item_name)
    val details = findViewById<TextView>(R.id.item_details)
    val size = findViewById<TextView>(R.id.item_date)
    setPadding(0, 0, 0, 0)
    (layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = 0
    holder.applyGlassRow(GLASS_ROW_DOUBLE)
    holder.background = null
    // the adapters select the frame around the holder
    foreground = null
    background = context.glassRowBackground()
    holder.findViewById<View>(R.id.item_icon).isVisible = false

    // only the apps have icons
    val hasIcon = appIcon != null
    holder.glassIcon(R.drawable.ic_matte_file, 0).apply {
        isVisible = hasIcon
        imageTintList = null
        setImageDrawable(appIcon)
    }

    val parent = ConstraintLayout.LayoutParams.PARENT_ID
    val unset = ConstraintLayout.LayoutParams.UNSET
    size.updateLayoutParams<ConstraintLayout.LayoutParams> {
        topToTop = parent
        bottomToBottom = parent
    }
    arrayOf(name, details).forEach {
        it.setPadding(0, 0, 0, 0)
        it.updateLayoutParams<ConstraintLayout.LayoutParams> {
            startToEnd = unset
            startToStart = parent
            endToEnd = unset
            endToStart = R.id.item_date
            marginStart = context.dp(if (hasIcon) ICON_TEXT_START else 0)
            marginEnd = context.dp(10)
            topMargin = if (it == details) context.dp(3) else 0
        }
    }
    name.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    name.includeFontPadding = false
    if (isFolder) name.applyFolderName()
    arrayOf(details to info, size to end).forEach { (view, text) ->
        view.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
        view.setTextColor(context.glassMutedInRow())
        view.includeFontPadding = false
        view.alpha = 1f
        view.text = text
        view.isVisible = text.isNotEmpty() || view == size
    }
}

/** The same as in a terminal. */
private fun TextView.applyFolderName() {
    setTextColor(context.getProperPrimaryColor())
    if (!text.endsWith("/")) text = TextUtils.concat(text, "/")
}

// ---------------------------------------------------------------- other lists

fun ItemDecompressionListFileDirBinding.applyMatteStyle(item: ListItem) {
    root.applyGlassRow(GLASS_ROW)
    itemIcon.beGone()
    itemName.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    if (item.isDirectory) itemName.applyFolderName()
    itemName.setPadding(0, 0, 0, 0)
    itemName.updateLayoutParams<RelativeLayout.LayoutParams> {
        height = root.context.dp(GLASS_ROW - 12)
        marginStart = 0
        removeRule(RelativeLayout.ALIGN_TOP)
        removeRule(RelativeLayout.ALIGN_BOTTOM)
        addRule(RelativeLayout.CENTER_VERTICAL)
    }
}

fun ItemManageFavoriteBinding.applyMatteStyle() {
    root.applyGlassRow(GLASS_ROW, endPadding = 0)
    manageFavoriteTitle.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
}

// ---------------------------------------------------------------- resources of other apps

fun ActivityResourcesBinding.setupMatteGlass(activity: AppCompatActivity) {
    // the original button stays in an empty holder, it knows if the folder can be changed
    val holder = FrameLayout(activity)
    (resourcesFab.parent as ViewGroup).removeView(resourcesFab)
    holder.addView(resourcesFab)
    root.addView(holder, ViewGroup.LayoutParams(0, 0))

    val sheet = root.addGlassSheet(resourcesList.parent as View)
    val add = sheet.frame.addAction(activity.getString(R.string.matte_new)) { resourcesFab.performClick() }
    // goes one folder up at first
    sheet.frame.takeToolbar(resourcesToolbar) { activity.onBackPressedDispatcher.onBackPressed() }
    sheet.addSelection(activity, null, activity.fileVerbs())
    root.viewTreeObserver.addOnGlobalLayoutListener { add.isVisible = resourcesFab.isVisible }
}

// ---------------------------------------------------------------- storage

/** The free space is a big number, the kinds of files below it are plain rows. */
fun ItemStorageVolumeBinding.applyMatteStyle() {
    val context = root.context
    storageName.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    freeSpaceValue.applyGlassText(FREE_SPACE_SIZE, R.color.glass_bright, isBold = true)
    freeSpaceLabel.applyGlassText(ROW_NAME_SIZE, R.color.glass_muted)
    totalSpace.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    freeSpaceHolder.setPadding(context.dp(SIDE), context.dp(10), context.dp(SIDE), 0)

    arrayOf(
        imagesHolder, videosHolder, audioHolder, documentsHolder, archivesHolder, othersHolder
    ).forEach { it.applyKindRow() }

    arrayOf(
        mainStorageUsageProgressbar, imagesProgressbar, videosProgressbar, audioProgressbar,
        documentsProgressbar, archivesProgressbar, othersProgressbar
    ).forEach {
        it.setIndicatorColor(context.getProperPrimaryColor())
        it.trackColor = context.getColor(R.color.glass_key_action)
        it.trackStopIndicatorSize = 0
    }
}

private fun RelativeLayout.applyKindRow() {
    setPadding(context.dp(SIDE), context.dp(10), context.dp(SIDE), context.dp(4))
    children.filterIsInstance<TextView>().forEachIndexed { index, view ->
        view.alpha = 1f
        view.applyGlassText(if (index == 0) ROW_NAME_SIZE else ROW_INFO_SIZE, if (index == 0) R.color.glass_bright else R.color.glass_muted)
    }
}
