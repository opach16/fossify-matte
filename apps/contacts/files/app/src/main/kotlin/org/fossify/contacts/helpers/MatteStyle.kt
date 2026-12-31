package org.fossify.contacts.helpers

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.edit
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.viewpager.widget.ViewPager
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.helpers.SHOW_CONTACT_THUMBNAILS
import org.fossify.commons.helpers.SHOW_PHONE_NUMBERS
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.databinding.ActivityEditContactBinding
import org.fossify.contacts.databinding.ActivityGroupContactsBinding
import org.fossify.contacts.databinding.ActivityInsertEditContactBinding
import org.fossify.contacts.databinding.ActivityMainBinding
import org.fossify.contacts.databinding.ActivityViewContactBinding
import org.fossify.contacts.databinding.ItemGroupBinding
import org.fossify.contacts.extensions.config

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val SCROLLER_PADDING = 36
private const val SIDE = 13

fun Context.setupMatteContacts() {
    setupMatteStyle()
    // plain names by default, the avatars can be turned on in the settings
    val prefs = getSharedPrefs()
    if (!prefs.contains(SHOW_CONTACT_THUMBNAILS)) {
        prefs.edit { putBoolean(SHOW_CONTACT_THUMBNAILS, false) }
    }
    if (!prefs.contains(SHOW_PHONE_NUMBERS)) {
        prefs.edit { putBoolean(SHOW_PHONE_NUMBERS, true) }
    }
}

private fun Context.contactVerbs() = listOf(
    listOf(GlassVerb(R.id.cab_edit, getString(R.string.matte_edit), GlassKey.PRIMARY)),
    listOf(
        GlassVerb(R.id.cab_send_sms_to_contacts, getString(R.string.matte_write)),
        GlassVerb(R.id.cab_rename, getString(R.string.matte_rename), GlassKey.PRIMARY)
    ),
    listOf(
        GlassVerb(R.id.cab_remove, getString(R.string.matte_remove), GlassKey.DELETE),
        GlassVerb(R.id.cab_delete, getString(R.string.matte_delete), GlassKey.DELETE)
    ),
)

/** The tabs are in the line of the frame, the search and the action of the current page below it. */
fun ActivityMainBinding.setupMatteGlass(activity: AppCompatActivity) {
    val context = root.context
    viewPager.updateLayoutParams<ConstraintLayout.LayoutParams> {
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    }
    val sheet = mainHolder.addGlassSheet(viewPager)
    val header = mainMenu.setupGlassHeader(context.getString(org.fossify.commons.R.string.contacts_tab), sheet)
    mainMenu.addGlassTabs(mainTabsHolder)

    fun currentPage() = viewPager.children.firstOrNull {
        (it.layoutParams as? ViewPager.LayoutParams)?.isDecor == false && it.left == viewPager.scrollX
    }

    val add = header.addSearchAction(context.getString(R.string.matte_new)) {
        currentPage()?.findViewById<View>(R.id.fragment_fab)?.performClick()
    }
    val dialpad = header.addSearchAction(context.getString(R.string.matte_keypad)) { mainDialpadButton.performClick() }
    dialpad.setTextColor(context.glassColor(R.color.glass_muted))
    sheet.addSelection(activity, header.searchRow, context.contactVerbs())

    root.viewTreeObserver.addOnGlobalLayoutListener {
        mainDialpadButton.isVisible = false
        dialpad.isVisible = context.config.showDialpadButton
        viewPager.children.forEach {
            it.hideFab()
            it.raiseGlassLink(R.id.fragment_placeholder_2)
        }
    }
    // the page is in its place only after the scroll
    root.viewTreeObserver.addOnPreDrawListener {
        val page = currentPage() ?: return@addOnPreDrawListener true
        val word = context.getString(if (page.id == R.id.favorites_fragment) R.string.matte_add else R.string.matte_new).lowercase()
        if (add.text.toString() != word) add.text = word
        val text = if (page.id == R.id.contacts_fragment) {
            context.getString(R.string.matte_new_contact)
        } else {
            page.findViewById<View>(R.id.fragment_fab)?.contentDescription?.toString().orEmpty()
        }
        if (add.contentDescription != text) add.contentDescription = text
        true
    }
}

/** The word in the search does its work. */
private fun View.hideFab() {
    findViewById<FloatingActionButton>(R.id.fragment_fab)?.isVisible = false
}

fun ActivityInsertEditContactBinding.setupMatteGlass(activity: AppCompatActivity) {
    val sheet = insertEditContactHolder.addGlassSheet(viewPager)
    insertEditMenu.setupGlassHeader(root.context.getString(org.fossify.commons.R.string.contacts_tab), sheet)
    insertEditMenu.addGlassTabs(insertEditTabsHolder)
    sheet.frame.addAction(activity.getString(R.string.matte_back)) { activity.finish() }
    root.viewTreeObserver.addOnGlobalLayoutListener {
        viewPager.children.forEach { it.hideFab() }
    }
}

fun ActivityGroupContactsBinding.setupMatteGlass(activity: AppCompatActivity) {
    val sheet = groupContactsHolder.addGlassSheet(groupContactsWrapper)
    sheet.frame.addAction(activity.getString(R.string.matte_add)) { groupContactsFab.performClick() }
        .contentDescription = activity.getString(R.string.add_contacts)
    sheet.frame.takeToolbar(groupContactsToolbar)
    sheet.addSelection(activity, null, activity.contactVerbs())
    groupContactsFab.beGone()
    root.raiseGlassLink(R.id.group_contacts_placeholder_2)
}

fun ConstraintLayout.applyMatteStyle(location: Int, isStarred: Boolean, hasAvatar: Boolean) {
    // the groups have no letters for fast scrolling at the side
    applyGlassContact(
        image = findViewById(org.fossify.commons.R.id.item_contact_image),
        name = findViewById(org.fossify.commons.R.id.item_contact_name),
        info = findViewById(org.fossify.commons.R.id.item_contact_number),
        isStarred = isStarred,
        hasAvatar = hasAvatar,
        endPadding = if (location == LOCATION_GROUP_CONTACTS) SIDE else SCROLLER_PADDING,
    )
}

fun ItemGroupBinding.applyMatteStyle(hasAvatar: Boolean) {
    val context = root.context
    root.applyGlassRow(GLASS_ROW)
    groupHolder.minimumHeight = context.dp(GLASS_ROW) - root.paddingTop - root.paddingBottom
    groupHolder.setPadding(0, 0, 0, 0)
    groupTmb.isVisible = hasAvatar
    if (!hasAvatar) groupName.setPadding(0, 0, 0, 0)
    groupName.typeface = context.glassFont()
    groupName.setTextColor(context.glassColor(R.color.glass_bright))
}

/** The card of a contact is a single list with icons, the calls and messages are below the frame. */
fun ActivityViewContactBinding.applyMatteStyle(contact: Contact) {
    val context = root.context
    contactToolbar.title = contactName.text
    contactPhotoTopShadow.beGone()
    contactPhotoBottomShadow.alpha = 0f
    contactPhoto.isVisible = contact.photoUri.isNotEmpty() || contact.photo != null
    contactName.beGone()
    contactNameImage.beGone()
    contactActionsHolder.beGone()
    contactNumbersHolder.updateLayoutParams<RelativeLayout.LayoutParams> { addRule(RelativeLayout.BELOW, contactPhoto.id) }

    setupMatteActions()

    placeCard(contactNumbersImage, contactNumbersHolder)
    placeCard(contactEmailsImage, contactEmailsHolder)
    placeCard(contactAddressesImage, contactAddressesHolder)
    placeCard(contactImsImage, contactImsHolder)
    placeCard(contactEventsImage, contactEventsHolder)
    placeCard(contactNotesImage, contactNotes)
    placeCard(contactRingtoneImage, contactRingtone)
    placeCard(contactOrganizationImage, contactOrganizationCompany, contactOrganizationJobPosition)
    placeCard(contactWebsitesImage, contactWebsitesHolder)
    placeCard(contactGroupsImage, contactGroupsHolder)
    placeCard(contactSourceImage, contactSourcesHolder)
}

private fun placeCard(icon: ImageView, vararg contents: View) {
    val context = icon.context
    val content = contents.firstOrNull { it.isVisible }
    icon.applyGlassRowIcon(0, context.glassColor(R.color.glass_muted))
    icon.isVisible = content != null
    if (content == null) return
    val margin = (context.dp(GLASS_ROW) - context.dp(20)) / 2
    icon.updateLayoutParams<RelativeLayout.LayoutParams> {
        marginStart = context.dp(SIDE)
        topMargin = margin
        addRule(RelativeLayout.ALIGN_TOP, content.id)
    }
    contents.forEach { view ->
        view.updateLayoutParams<RelativeLayout.LayoutParams> {
            removeRule(RelativeLayout.END_OF)
            // the rows inside have a small padding already
            marginStart = context.dp(SIDE + ICON_TEXT_START) - context.resources.getDimensionPixelSize(org.fossify.commons.R.dimen.small_margin)
            marginEnd = 0
        }
        view.applyCardTexts(isRoot = true)
    }
}

/** The values are bright and their types muted. */
private fun View.applyCardTexts(isRoot: Boolean = false) {
    when (this) {
        is TextView -> {
            val isType = !isRoot && resources.getResourceEntryName(id).endsWith("_type")
            typeface = context.glassFont()
            setTextColor(context.glassColor(if (isType) R.color.glass_muted else R.color.glass_bright))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (isType) ROW_INFO_SIZE else ROW_NAME_SIZE)
            if (isType) gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.END
            if (isRoot) minHeight = context.dp(GLASS_ROW)
        }

        is ViewGroup -> {
            if (!isRoot) minimumHeight = context.dp(GLASS_ROW)
            children.forEach { it.applyCardTexts() }
        }
    }
}

private fun ActivityViewContactBinding.setupMatteActions() {
    val context = root.context
    var sheet = root.findViewById<GlassSheet>(R.id.matte_sheet)
    if (sheet == null) {
        contactScrollview.updateLayoutParams<RelativeLayout.LayoutParams> { addRule(RelativeLayout.BELOW, contactAppbar.id) }
        sheet = root.addGlassSheet(contactScrollview)
        sheet.id = R.id.matte_sheet
        sheet.frame.takeToolbar(contactToolbar, listOf(R.id.edit to context.getString(R.string.matte_edit)))
    }
    contactToggleFavorite.beGone()

    sheet.removeAllViews()
    val words = sheet.addWords()
    fun setStar(key: GlassButton) {
        val isStarred = contactToggleFavorite.tag == 1
        key.set(context.getString(R.string.matte_star), 0, if (isStarred) GlassKey.ON else GlassKey.NORMAL)
    }
    setStar(words.add("", GlassKey.NORMAL) {
        contactToggleFavorite.performClick()
        setStar(it as GlassButton)
    })
    if (contactSendEmail.isVisible) words.add(context.getString(R.string.matte_mail), GlassKey.NORMAL) { contactSendEmail.performClick() }
    if (contactStartCall.isVisible) {
        words.add(context.getString(R.string.matte_write), GlassKey.NORMAL) { contactSendSms.performClick() }
        words.add(context.getString(org.fossify.commons.R.string.call), GlassKey.PRIMARY) { contactStartCall.performClick() }
    }
}

/** The form for a contact, its fields stay as they are. */
fun ActivityEditContactBinding.setupMatteGlass(isNew: Boolean) {
    val context = root.context
    contactToolbar.setTitle(if (isNew) R.string.matte_new_contact else R.string.matte_edit_contact)
    if (contactScrollview.parent != root) return
    contactPhotoTopShadow.beGone()
    contactScrollview.updateLayoutParams<RelativeLayout.LayoutParams> { addRule(RelativeLayout.BELOW, contactAppbar.id) }
    val words = listOf(R.id.save to context.getString(org.fossify.commons.R.string.save))
    root.addGlassSheet(contactScrollview).frame
        .takeToolbar(contactToolbar, words) { (it as ComponentActivity).onBackPressedDispatcher.onBackPressed() }
}
