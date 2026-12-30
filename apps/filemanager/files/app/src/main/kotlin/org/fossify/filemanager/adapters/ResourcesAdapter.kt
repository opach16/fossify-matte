package org.fossify.filemanager.adapters

import org.fossify.filemanager.helpers.refreshCheckBoxes
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Menu
import android.view.ViewGroup
import org.fossify.commons.adapters.MyRecyclerViewAdapter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getColoredDrawableWithColor
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.extensions.setupViewBackground
import org.fossify.commons.helpers.getFilePlaceholderDrawables
import org.fossify.commons.views.MyRecyclerView
import org.fossify.filemanager.R
import org.fossify.filemanager.activities.SimpleActivity
import org.fossify.filemanager.databinding.ItemFileDirListBinding
import org.fossify.filemanager.helpers.DocumentItem
import org.fossify.filemanager.helpers.applyMatteResourceRow

/** One row: a resource, an app that has some, or a file in a resource. The first row of a section has its name above it. */
data class ResourceRow(
    val key: String,
    val section: String,
    val title: String,
    val details: String,
    val date: String = "",
    val icon: Drawable? = null,
    val document: DocumentItem? = null,
    val isSelectable: Boolean = false,
    val onClick: () -> Unit,
)

interface ResourcesListener {
    fun prepareResourceMenu(menu: Menu, rows: List<ResourceRow>)
    fun resourceActionPressed(id: Int, rows: List<ResourceRow>)
}

class ResourcesAdapter(
    activity: SimpleActivity,
    private val rows: List<ResourceRow>,
    private val listener: ResourcesListener,
    recyclerView: MyRecyclerView,
) : MyRecyclerViewAdapter(activity, recyclerView, { (it as ResourceRow).onClick() }) {
    private val folderDrawable = resources.getColoredDrawableWithColor(R.drawable.ic_folder_vector, properPrimaryColor).apply { alpha = 180 }
    private val fileDrawable = resources.getDrawable(R.drawable.ic_file_generic, activity.theme)
    private val fileDrawables = getFilePlaceholderDrawables(activity)
    private val fontSize = activity.getTextSize()

    init {
        setupDragListener(true)
    }

    override fun getActionMenuId() = R.menu.cab_resources

    override fun prepareActionMode(menu: Menu) = listener.prepareResourceMenu(menu, getSelectedRows())

    override fun actionItemPressed(id: Int) {
        val selected = getSelectedRows()
        if (selected.isNotEmpty()) {
            listener.resourceActionPressed(id, selected)
        }
    }

    override fun getSelectableItemCount() = rows.count { it.isSelectable }

    override fun getIsItemSelectable(position: Int) = rows[position].isSelectable

    override fun getItemSelectionKey(position: Int) = rows.getOrNull(position)?.key?.hashCode()

    override fun getItemKeyPosition(key: Int) = rows.indexOfFirst { it.key.hashCode() == key }

    override fun onActionModeCreated() = refreshCheckBoxes(recyclerView)

    override fun onActionModeDestroyed() = refreshCheckBoxes(recyclerView)

    override fun getItemCount() = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return createViewHolder(ItemFileDirListBinding.inflate(layoutInflater, parent, false).root)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = rows[position]
        holder.bindView(row, true, row.isSelectable) { itemView, _ ->
            setupView(ItemFileDirListBinding.bind(itemView), row)
            val label = if (row.document == null && rows.indexOfFirst { it.section == row.section } == position) row.section else ""
            itemView.applyMatteResourceRow(row, label, actModeCallback.isSelectable, selectedKeys.contains(row.key.hashCode()))
        }
        bindViewHolder(holder)
    }

    private fun setupView(binding: ItemFileDirListBinding, row: ResourceRow) = binding.apply {
        root.setupViewBackground(activity)
        itemFrame.isSelected = selectedKeys.contains(row.key.hashCode())
        itemName.text = row.title
        itemDetails.text = row.details
        itemDetails.beVisibleIf(row.details.isNotEmpty())
        itemDate.text = row.date
        arrayOf(itemName, itemDetails, itemDate).forEach {
            it.setTextColor(textColor)
            it.setTextSize(TypedValue.COMPLEX_UNIT_PX, if (it == itemDate) fontSize * 0.8f else fontSize)
        }

        itemIcon.setImageDrawable(
            when {
                row.icon != null -> row.icon
                row.document == null || row.document.isDirectory -> folderDrawable
                else -> fileDrawables[row.title.substringAfterLast(".").lowercase()] ?: fileDrawable
            }
        )
    }

    private fun getSelectedRows() = rows.filter { selectedKeys.contains(it.key.hashCode()) }
}
