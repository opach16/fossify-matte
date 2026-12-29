package org.fossify.contacts.helpers

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.edit
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.ViewPager
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.helpers.SHOW_CONTACT_THUMBNAILS
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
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
private const val SIDE = 18
private const val CARD_ROW = 46
private const val SMALL_KEY_WEIGHT = 0.45f

fun Context.setupMatteContacts() {
    setupMatteStyle()
    // plain names by default, the avatars can be turned on in the settings
    val prefs = getSharedPrefs()
    if (!prefs.contains(SHOW_CONTACT_THUMBNAILS)) {
        prefs.edit { putBoolean(SHOW_CONTACT_THUMBNAILS, false) }
    }
}

/** The tabs go to the title, the search and the action of the current page to the glass. */
fun ActivityMainBinding.setupMatteGlass() {
    val context = root.context
    mainMenu.addGlassTabs(mainTabsHolder)
    viewPager.updateLayoutParams<ConstraintLayout.LayoutParams> {
        bottomToTop = ConstraintLayout.LayoutParams.UNSET
        bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    }
    val sheet = mainHolder.addGlassSheet(viewPager)
    val header = mainMenu.setupGlassHeader(context.getString(org.fossify.commons.R.string.contacts_tab), sheet)
    val add = GlassButton(context)
    val dialpad = GlassButton(context)
        .set(context.getString(R.string.dialpad), org.fossify.commons.R.drawable.ic_dialpad_vector, GlassKey.NORMAL, showText = false)
    dialpad.setOnClickListener { mainDialpadButton.performClick() }
    sheet.addKeyRow(add to 1f, dialpad to SMALL_KEY_WEIGHT)

    fun currentPage() = viewPager.children.firstOrNull {
        (it.layoutParams as? ViewPager.LayoutParams)?.isDecor == false && it.left == viewPager.scrollX
    }

    add.setOnClickListener { currentPage()?.findViewById<View>(R.id.fragment_fab)?.performClick() }
    add.set(context.getString(R.string.matte_new_contact), org.fossify.commons.R.drawable.ic_plus_vector, GlassKey.PRIMARY)
    root.viewTreeObserver.addOnGlobalLayoutListener {
        mainDialpadButton.isVisible = false
        dialpad.isVisible = context.config.showDialpadButton
        viewPager.children.forEach { it.keepScrollerAbove(sheet.height) }
        val count = (viewPager.findViewById<View>(R.id.contacts_fragment)?.findViewById<RecyclerView>(R.id.fragment_list))?.adapter?.itemCount ?: 0
        header.setSubtitle(if (count == 0) "" else context.resources.getQuantityString(R.plurals.matte_people, count, count))
        val page = currentPage() ?: return@addOnGlobalLayoutListener
        val text = if (page.id == R.id.contacts_fragment) {
            context.getString(R.string.matte_new_contact)
        } else {
            page.findViewById<View>(R.id.fragment_fab)?.contentDescription?.toString().orEmpty()
        }
        if (add.contentDescription != text) {
            add.set(text, org.fossify.commons.R.drawable.ic_plus_vector, GlassKey.PRIMARY)
        }
    }
}

/** The letters at the side end above the glass too, the floating button is not needed anymore. */
private fun View.keepScrollerAbove(space: Int) {
    findViewById<FloatingActionButton>(R.id.fragment_fab)?.isVisible = false
    val scroller = findViewById<View>(R.id.letter_fastscroller) ?: return
    if (scroller.paddingBottom != space) scroller.updatePadding(bottom = space)
}

fun ActivityInsertEditContactBinding.setupMatteGlass() {
    insertEditMenu.addGlassTabs(insertEditTabsHolder)
    val sheet = insertEditContactHolder.addGlassSheet(viewPager)
    insertEditMenu.setupGlassHeader(root.context.getString(org.fossify.commons.R.string.contacts_tab), sheet)
    root.viewTreeObserver.addOnGlobalLayoutListener {
        viewPager.children.forEach { it.keepScrollerAbove(sheet.height) }
    }
}

fun ActivityGroupContactsBinding.setupMatteGlass() {
    val context = root.context
    val sheet = groupContactsHolder.addGlassSheet(groupContactsWrapper)
    val add = GlassButton(context)
        .set(context.getString(R.string.add_contacts), org.fossify.commons.R.drawable.ic_plus_vector, GlassKey.PRIMARY)
    add.setOnClickListener { groupContactsFab.performClick() }
    sheet.addKeyRow(add to 1f)
    groupContactsFab.beGone()
}

fun ConstraintLayout.applyMatteStyle(location: Int, isStarred: Boolean, hasAvatar: Boolean) {
    // the groups have no letters for fast scrolling at the side
    applyGlassContact(
        image = findViewById(org.fossify.commons.R.id.item_contact_image),
        name = findViewById(org.fossify.commons.R.id.item_contact_name),
        info = findViewById(org.fossify.commons.R.id.item_contact_number),
        drawableId = if (isStarred) org.fossify.commons.R.drawable.ic_star_outline_vector else org.fossify.commons.R.drawable.ic_person_outline_vector,
        iconColor = if (isStarred) context.getProperPrimaryColor() else context.glassColor(R.color.glass_muted),
        hasAvatar = hasAvatar,
        endPadding = if (location == LOCATION_GROUP_CONTACTS) SIDE else SCROLLER_PADDING,
    )
}

fun ItemGroupBinding.applyMatteStyle(hasAvatar: Boolean) {
    val context = root.context
    root.applyGlassRow(0)
    groupHolder.setPadding(0, 0, 0, 0)
    if (!hasAvatar) {
        groupTmb.applyGlassRowIcon(org.fossify.commons.R.drawable.ic_people_outline_vector, context.glassColor(R.color.glass_muted))
        groupName.setPadding(context.dp(ROW_TEXT_START - 20), 0, 0, 0)
    }
    groupName.typeface = context.glassFont()
    groupName.setTextColor(context.glassColor(R.color.glass_bright))
}

/** The card of a contact is a single list with icons, the calls and messages are in the glass. */
fun ActivityViewContactBinding.applyMatteStyle(contact: Contact) {
    val context = root.context
    contactToolbar.applyGlassTitle(contactName.text)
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
    val margin = (context.dp(CARD_ROW) - context.dp(20)) / 2
    icon.updateLayoutParams<RelativeLayout.LayoutParams> {
        marginStart = context.dp(SIDE)
        topMargin = margin
        addRule(RelativeLayout.ALIGN_TOP, content.id)
    }
    contents.forEach { view ->
        view.updateLayoutParams<RelativeLayout.LayoutParams> {
            removeRule(RelativeLayout.END_OF)
            // the rows inside have a small padding already
            marginStart = context.dp(SIDE + ROW_TEXT_START) - context.resources.getDimensionPixelSize(org.fossify.commons.R.dimen.small_margin)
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
            if (isRoot) minHeight = context.dp(CARD_ROW)
        }

        is ViewGroup -> {
            if (!isRoot) minimumHeight = context.dp(CARD_ROW)
            children.forEach { it.applyCardTexts() }
        }
    }
}

private fun ActivityViewContactBinding.setupMatteActions() {
    val context = root.context
    val hasNumber = contactStartCall.isVisible
    val hasEmail = contactSendEmail.isVisible
    var sheet = root.findViewById<GlassSheet>(R.id.matte_sheet)
    if (sheet == null) {
        contactScrollview.updateLayoutParams<RelativeLayout.LayoutParams> { addRule(RelativeLayout.BELOW, contactAppbar.id) }
        sheet = root.addGlassSheet(contactScrollview)
        sheet.id = R.id.matte_sheet
    }

    (contactToggleFavorite.parent as ViewGroup).removeView(contactToggleFavorite)
    sheet.removeAllViews()
    contactToggleFavorite.apply {
        applyGlassKey(GlassKey.NORMAL)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val padding = context.dp(13)
        setPadding(0, padding, 0, padding)
    }

    fun key(textId: Int, iconId: Int, look: GlassKey, original: View, showText: Boolean = true) =
        GlassButton(context).set(context.getString(textId), iconId, look, showText).apply {
            setOnClickListener { original.performClick() }
        }

    val keys = arrayListOf<Pair<View, Float>>(contactToggleFavorite to SMALL_KEY_WEIGHT)
    if (hasEmail) {
        keys += key(org.fossify.commons.R.string.send_email, org.fossify.commons.R.drawable.ic_mail_vector, GlassKey.NORMAL, contactSendEmail, showText = false) to SMALL_KEY_WEIGHT
    }
    if (hasNumber) {
        keys += key(R.string.matte_write, org.fossify.commons.R.drawable.ic_sms_vector, GlassKey.NORMAL, contactSendSms) to 1f
        keys += key(org.fossify.commons.R.string.call, org.fossify.commons.R.drawable.ic_phone_vector, GlassKey.PRIMARY, contactStartCall) to 1.2f
    }
    sheet.addKeyRow(*keys.toTypedArray(), height = KEY_HEIGHT_BIG)
}
