package org.fossify.filemanager.helpers

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.StatFs
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar
import java.util.Date
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.formatDate
import org.fossify.commons.extensions.formatSize
import org.fossify.commons.extensions.getMimeType
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.extensions.getTimeFormat
import org.fossify.commons.extensions.internalStoragePath
import org.fossify.commons.extensions.isPathOnOTG
import org.fossify.commons.extensions.isPathOnSD
import org.fossify.commons.helpers.DATE_FORMAT
import org.fossify.commons.models.FileDirItem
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
private const val FILE_ROW = 58
private const val PLAIN_ROW = 48
private const val RESOURCES = -2
private const val BACK_WEIGHT = 0.3f
private const val FREE_SPACE_SIZE = 34f
private const val CHECK_RADIUS = 5f

// ---------------------------------------------------------------- main screen

/** The lists go to the top, the search and the keys below the frame with the folder. The keys change when files are selected. */
fun ActivityMainBinding.setupMatteGlass(activity: MainActivity): MatteActions {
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

    val back = GlassButton(activity)
        .set(activity.getString(org.fossify.commons.R.string.back), org.fossify.commons.R.drawable.ic_arrow_left_vector, GlassKey.NORMAL, showText = false)
    back.setOnClickListener { activity.onBackPressedDispatcher.onBackPressed() }
    header.title.setOnClickListener { if (pager.currentItem == filesPage) files()?.showPath(activity) }
    header.subtitle.setOnClickListener { if (storagePage != -1) pager.currentItem = storagePage }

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
    val add = GlassButton(activity)
    if (isSaving) {
        add.set(activity.getString(org.fossify.commons.R.string.save), org.fossify.commons.R.drawable.ic_check_vector, GlassKey.PRIMARY)
    } else {
        add.set(activity.getString(R.string.matte_new), 0, GlassKey.PRIMARY)
    }
    add.setOnClickListener { files()?.findViewById<View>(R.id.items_fab)?.performClick() }
    val keys = sheet.addKeyRow(back to BACK_WEIGHT, add to 1f)

    val actions = MatteActions(sheet, header.searchRow, keys)
    val freeSpace = FreeSpace(activity)
    var selected = -1
    root.viewTreeObserver.addOnGlobalLayoutListener {
        val page = pager.currentItem
        val fragment = files()
        fragment?.findViewById<View>(R.id.items_fab)?.isVisible = false
        fragment?.getBreadcrumbs()?.isVisible = false
        val path = fragment?.currentPath.orEmpty()
        val isFiles = page == filesPage
        val title = when {
            page == recentsPage -> activity.getString(R.string.recents)
            page == storagePage -> activity.getString(org.fossify.commons.R.string.storage)
            (fragment?.getBreadcrumbs()?.getItemCount() ?: 0) <= 1 -> activity.getString(org.fossify.commons.R.string.files_tab)
            else -> path.substringAfterLast('/').ifEmpty { "/" } + "/"
        }
        if (header.title.text.toString() != title) header.title.text = title
        header.setSubtitle(if (isFiles && path.isNotEmpty()) freeSpace.get(path) else "")
        back.isVisible = isFiles && (fragment?.getBreadcrumbs()?.getItemCount() ?: 0) > 1
        val index = pages.indexOfFirst { it.first == page }
        if (index != selected) {
            selected = index
            filters.select(index)
        }
        filters.tab(pages.lastIndex).isVisible = activity.callingActivity == null && !isSaving
        add.isVisible = isFiles
    }

    mainMenu.requireToolbar().menu.apply {
        for (i in 0 until size()) getItem(i).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        findItem(R.id.sort).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
    }
    return actions
}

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
                if (name.isEmpty()) newPath else context.getString(R.string.matte_free, name, StatFs(newPath).availableBytes.formatSize())
            } catch (_: IllegalArgumentException) {
                newPath
            }
        }
        return text
    }
}

/** The actions for the selected files, they replace the search and the usual keys. The rest stays in the menu at the top. */
class MatteActions(sheet: GlassSheet, private vararg val usual: View) {
    private val context = sheet.context
    private val info = TextView(context).apply {
        applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
        gravity = Gravity.CENTER
        setPadding(0, 0, 0, context.dp(6))
    }
    private var callback: ((Int) -> Unit)? = null
    private val rows: List<View>

    private val rename = key(R.id.cab_rename, R.string.matte_name, org.fossify.commons.R.drawable.ic_edit_vector)
    private val share = key(R.id.cab_share, org.fossify.commons.R.string.share, org.fossify.commons.R.drawable.ic_share_vector, GlassKey.PRIMARY)

    init {
        sheet.addView(info, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val copy = key(R.id.cab_copy_to, org.fossify.commons.R.string.copy, org.fossify.commons.R.drawable.ic_copy_vector)
        val move = key(R.id.cab_move_to, org.fossify.commons.R.string.move, R.drawable.ic_matte_folder)
        val delete = key(R.id.cab_delete, org.fossify.commons.R.string.delete, org.fossify.commons.R.drawable.ic_delete_vector)
        delete.children.forEach {
            val red = context.glassColor(R.color.glass_red)
            if (it is TextView) it.setTextColor(red) else (it as ImageView).imageTintList = ColorStateList.valueOf(red)
        }
        rows = listOf(info, sheet.addKeyRow(copy to 1f, move to 1f, rename to 1f), sheet.addKeyRow(delete to 1f, share to 2f))
        hide()
    }

    private fun key(id: Int, textId: Int, iconId: Int, look: GlassKey = GlassKey.NORMAL) =
        GlassButton(context).set(context.getString(textId), iconId, look).apply {
            setOnClickListener { callback?.invoke(id) }
        }

    fun show(callback: (Int) -> Unit) {
        this.callback = callback
        usual.forEach { it.isVisible = false }
        rows.forEach { it.isVisible = true }
    }

    fun hide() {
        callback = null
        rows.forEach { it.isVisible = false }
        usual.forEach { it.isVisible = true }
    }

    fun prepare(menu: Menu, items: List<FileDirItem>) {
        arrayOf(R.id.cab_rename, R.id.cab_share, R.id.cab_copy_to, R.id.cab_move_to, R.id.cab_delete).forEach {
            menu.findItem(it).isVisible = false
        }
        val size = items.filter { !it.isDirectory }.sumOf { it.size }
        val count = context.resources.getQuantityString(R.plurals.matte_selected, items.size, items.size)
        info.text = if (size > 0) "$count, ${size.formatSize()}" else count
    }
}

// ---------------------------------------------------------------- files

/** Every row gets a check box while files are being selected. */
fun RecyclerView.Adapter<*>.refreshCheckBoxes(recyclerView: RecyclerView) {
    recyclerView.post { notifyItemRangeChanged(0, itemCount, Unit) }
}

private fun Context.checkBox(isChecked: Boolean) = if (isChecked) {
    val mark = getDrawable(org.fossify.commons.R.drawable.ic_check_vector)!!.mutate()
    mark.setTint(getColor(R.color.glass_on_accent))
    LayerDrawable(arrayOf(checkShape(true), mark)).apply { setLayerInset(1, dp(2), dp(2), dp(2), dp(2)) }
} else {
    checkShape(false)
}

private fun Context.checkShape(isChecked: Boolean) = GradientDrawable().apply {
    cornerRadius = CHECK_RADIUS * resources.displayMetrics.density
    setSize(dp(20), dp(20))
    if (isChecked) setColor(getProperPrimaryColor()) else setStroke(dp(1), glassColor(R.color.glass_muted))
}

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
fun View.applyMatteFileRow(item: ListItem, isSelecting: Boolean, isSelected: Boolean) {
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
        isSelecting = isSelecting,
        isSelected = isSelected,
    )
}

/** Another app gets its own icon, everything in it looks like the files of the phone. */
fun View.applyMatteResourceRow(row: ResourceRow, label: String, isSelecting: Boolean, isSelected: Boolean) {
    val document = row.document
    val isFile = document != null && !document.isDirectory
    val info = if (isFile && document!!.modified > 0) context.formatGlassDate(document.modified) else if (isFile) "" else row.details
    applyMatteRow(document?.isDirectory == true, info, if (isFile) row.details else "", isSelecting && row.isSelectable, isSelected, row.icon)

    val frame = this as FrameLayout
    val text = frame.findViewById(R.id.matte_label) ?: TextView(context).also {
        it.id = R.id.matte_label
        it.setPadding(context.dp(SIDE), context.dp(8), context.dp(SIDE), 0)
        frame.addView(it, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(PLAIN_ROW - 20)))
    }
    text.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
    text.text = label
    text.isVisible = label.isNotEmpty()
    frame.findViewById<View>(R.id.item_holder).updateLayoutParams<FrameLayout.LayoutParams> {
        topMargin = if (label.isEmpty()) 0 else context.dp(PLAIN_ROW - 20)
    }
}

private fun View.applyMatteRow(
    isFolder: Boolean,
    info: CharSequence,
    end: CharSequence,
    isSelecting: Boolean,
    isSelected: Boolean,
    appIcon: Drawable? = null,
) {
    val holder = findViewById<ConstraintLayout>(R.id.item_holder)
    val name = findViewById<TextView>(R.id.item_name)
    val details = findViewById<TextView>(R.id.item_details)
    val size = findViewById<TextView>(R.id.item_date)
    setPadding(0, 0, 0, 0)
    (layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = 0
    if (isSelected) background = ColorDrawable(context.getColor(R.color.glass_key_action))
    holder.applyGlassRow(FILE_ROW)
    holder.findViewById<View>(R.id.item_icon).isVisible = false

    // only the apps have icons, a check box needs the same place
    val hasIcon = isSelecting || appIcon != null
    holder.glassIcon(R.drawable.ic_matte_file, 0).apply {
        isVisible = hasIcon
        imageTintList = null
        setImageDrawable(if (isSelecting) context.checkBox(isSelected) else appIcon)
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
        }
    }
    name.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    if (isFolder) name.applyFolderName()
    arrayOf(details to info, size to end).forEach { (view, text) ->
        view.applyGlassText(ROW_INFO_SIZE, R.color.glass_muted)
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
    root.applyGlassRow(PLAIN_ROW)
    itemIcon.beGone()
    itemName.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
    if (item.isDirectory) itemName.applyFolderName()
    itemName.setPadding(0, 0, 0, 0)
    itemName.updateLayoutParams<RelativeLayout.LayoutParams> {
        height = root.context.dp(PLAIN_ROW - 12)
        marginStart = 0
        removeRule(RelativeLayout.ALIGN_TOP)
        removeRule(RelativeLayout.ALIGN_BOTTOM)
        addRule(RelativeLayout.CENTER_VERTICAL)
    }
}

fun ItemManageFavoriteBinding.applyMatteStyle() {
    root.applyGlassRow(PLAIN_ROW, endPadding = 0)
    manageFavoriteTitle.applyGlassText(ROW_NAME_SIZE, R.color.glass_bright)
}

// ---------------------------------------------------------------- resources of other apps

fun ActivityResourcesBinding.setupMatteGlass() {
    val context = root.context
    // the original button stays in an empty holder, it knows if the folder can be changed
    val holder = FrameLayout(context)
    (resourcesFab.parent as ViewGroup).removeView(resourcesFab)
    holder.addView(resourcesFab)
    root.addView(holder, ViewGroup.LayoutParams(0, 0))

    val sheet = root.addGlassSheet(resourcesList.parent as View)
    val menu = resourcesToolbar.menu
    val refresh = GlassButton(context).set(context.getString(R.string.matte_resource_refresh), 0, GlassKey.NORMAL)
    refresh.setOnClickListener { menu.performIdentifierAction(R.id.resources_refresh, 0) }
    val upload = GlassButton(context).set(context.getString(R.string.matte_resource_upload), 0, GlassKey.NORMAL)
    upload.setOnClickListener { menu.performIdentifierAction(R.id.resources_upload, 0) }
    val add = GlassButton(context).set(context.getString(R.string.matte_new), org.fossify.commons.R.drawable.ic_plus_vector, GlassKey.PRIMARY)
    add.setOnClickListener { resourcesFab.performClick() }
    sheet.addKeyRow(refresh to 1f, upload to 1.5f, add to 1f)
    root.viewTreeObserver.addOnGlobalLayoutListener {
        val canCreate = resourcesFab.isVisible
        upload.isVisible = canCreate
        add.isVisible = canCreate
        arrayOf(R.id.resources_refresh, R.id.resources_upload).forEach { menu.findItem(it).isVisible = false }
    }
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
