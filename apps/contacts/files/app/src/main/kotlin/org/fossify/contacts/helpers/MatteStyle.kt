package org.fossify.contacts.helpers

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.edit
import androidx.core.view.children
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.helpers.FontHelper
import org.fossify.commons.helpers.SHOW_CONTACT_THUMBNAILS
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.databinding.ActivityViewContactBinding
import org.fossify.contacts.databinding.ItemGroupBinding

/**
 * The matte black look of this fork. Everything lives here, so that the upstream files
 * only need one-line calls and stay easy to rebase.
 */
private const val ROW_PADDING = 7
private const val ACTION_SIZE = 52
private const val ACTION_PADDING = 14
private const val CARD_GAP = 12
private const val CARD_PADDING = 8

fun Context.setupMatteContacts() {
    setupMatteStyle()
    // plain names by default, the avatars can be turned on in the settings
    val prefs = getSharedPrefs()
    if (!prefs.contains(SHOW_CONTACT_THUMBNAILS)) {
        prefs.edit { putBoolean(SHOW_CONTACT_THUMBNAILS, false) }
    }
}

fun ConstraintLayout.applyMatteStyle(location: Int, isSearching: Boolean, position: Int, count: Int) {
    val labelId = when {
        isSearching -> R.string.matte_results
        location == LOCATION_FAVORITES_TAB -> org.fossify.commons.R.string.favorites_tab
        else -> org.fossify.commons.R.string.contacts_tab
    }
    // the groups have no letters for fast scrolling at the side
    val endMargin = if (location == LOCATION_GROUP_CONTACTS) FRAME_MARGIN else FAST_SCROLLER_MARGIN
    applyMatteRowStyle(context.getString(labelId), position, count, endMargin)
    minHeight = minimumHeight

    val number = findViewById<View>(org.fossify.commons.R.id.item_contact_number)
    if (number != null) {
        val padding = context.dp(ROW_PADDING)
        setPadding(paddingLeft, paddingTop + padding, paddingRight, padding)
    }

    if (findViewById<View>(org.fossify.commons.R.id.item_contact_image).isGone) {
        arrayOf(findViewById(org.fossify.commons.R.id.item_contact_name), number).forEach {
            it?.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
        }
    }
}

fun ItemGroupBinding.applyMatteStyle(isSearching: Boolean, position: Int, count: Int) {
    val context = root.context
    val labelId = if (isSearching) R.string.matte_results else org.fossify.commons.R.string.groups_tab
    root.background = context.getDrawable(org.fossify.commons.R.drawable.selector_clickable)
    root.applyMatteRowStyle(context.getString(labelId), position, count)
    groupHolder.setPadding(0, 0, 0, 0)
    groupHolder.minimumHeight = 0
    groupHolder.updateLayoutParams<ViewGroup.LayoutParams> { height = root.minimumHeight - root.paddingTop }
    if (groupTmb.isGone) {
        groupName.setPadding(0, 0, 0, 0)
    }
}

/** The card of a contact: square buttons at the top and a frame for every kind of data. */
fun ActivityViewContactBinding.applyMatteStyle(contact: Contact) {
    val context = root.context
    contactAppbar.setBackgroundColor(context.getProperBackgroundColor())
    contactToolbar.title = contactName.text
    contactToolbar.children.filterIsInstance<TextView>().forEach { it.typeface = FontHelper.getTypeface(context) }
    contactPhotoTopShadow.beGone()
    contactPhotoBottomShadow.alpha = 0f
    contactPhoto.isVisible = contact.photoUri.isNotEmpty() || contact.photo != null
    contactScrollview.updateLayoutParams<RelativeLayout.LayoutParams> { addRule(RelativeLayout.BELOW, contactAppbar.id) }

    contactName.beGone()
    arrayOf(
        contactNameImage, contactNumbersImage, contactEmailsImage, contactAddressesImage, contactImsImage, contactEventsImage,
        contactNotesImage, contactRingtoneImage, contactOrganizationImage, contactWebsitesImage, contactGroupsImage, contactSourceImage
    ).forEach { it.beGone() }

    setupMatteActions()
    contactNumbersHolder.updateLayoutParams<RelativeLayout.LayoutParams> { addRule(RelativeLayout.BELOW, contactActionsHolder.id) }

    contactNumbersHolder.applyMatteCard(R.string.matte_phone, isActive = true)
    contactEmailsHolder.applyMatteCard(org.fossify.commons.R.string.email)
    contactAddressesHolder.applyMatteCard(R.string.addresses)
    contactImsHolder.applyMatteCard(R.string.matte_messengers)
    contactEventsHolder.applyMatteCard(R.string.matte_dates)
    contactNotes.applyMatteCard(org.fossify.commons.R.string.notes)
    contactRingtone.applyMatteCard(R.string.ringtone)
    contactWebsitesHolder.applyMatteCard(R.string.websites)
    contactGroupsHolder.applyMatteCard(R.string.groups)
    contactSourcesHolder.applyMatteCard(R.string.matte_saved_in)

    // the company and the position are two views at the same frame
    val hasBoth = contactOrganizationCompany.isVisible && contactOrganizationJobPosition.isVisible
    contactOrganizationCompany.applyMatteCard(R.string.organization, isLast = !hasBoth)
    contactOrganizationJobPosition.applyMatteCard(R.string.organization, isFirst = !hasBoth)
}

private fun ActivityViewContactBinding.setupMatteActions() {
    val context = root.context
    if (contactToggleFavorite.parent != contactActionsHolder) {
        (contactToggleFavorite.parent as ViewGroup).removeView(contactToggleFavorite)
        contactActionsHolder.addView(contactToggleFavorite)
        // calls are used the most
        contactActionsHolder.removeView(contactSendEmail)
        contactActionsHolder.addView(contactSendEmail, contactActionsHolder.indexOfChild(contactToggleFavorite))
    }

    val margin = context.dp(FRAME_MARGIN)
    contactActionsHolder.setPadding(margin - context.dp(FRAME_INNER_MARGIN) / 2, margin, margin - context.dp(FRAME_INNER_MARGIN) / 2, 0)
    contactActionsHolder.updateLayoutParams<RelativeLayout.LayoutParams> {
        width = ViewGroup.LayoutParams.MATCH_PARENT
        removeRule(RelativeLayout.ALIGN_BOTTOM)
        removeRule(RelativeLayout.ALIGN_END)
        addRule(RelativeLayout.BELOW, contactPhoto.id)
    }

    arrayOf(contactStartCall, contactSendSms, contactSendEmail, contactToggleFavorite).forEach {
        it.applyMatteAction(isActive = it == contactStartCall)
    }
}

private fun ImageView.applyMatteAction(isActive: Boolean) {
    val primaryColor = context.getProperPrimaryColor()
    background = GradientDrawable().apply {
        setColor(if (isActive) primaryColor else context.getProperBackgroundColor())
        setStroke(context.dp(1), if (isActive) primaryColor else context.getColor(R.color.matte_line))
    }
    foreground = context.getDrawable(org.fossify.commons.R.drawable.ripple_background)
    imageTintList = null as ColorStateList?
    applyColorFilter(if (isActive) context.getProperBackgroundColor() else context.getProperTextColor())
    val padding = context.dp(ACTION_PADDING)
    setPadding(padding, padding, padding, padding)
    val gap = context.dp(FRAME_INNER_MARGIN) / 2
    layoutParams = LinearLayout.LayoutParams(0, context.dp(ACTION_SIZE), 1f).apply { setMargins(gap, 0, gap, 0) }
}

private fun View.applyMatteCard(labelId: Int, isActive: Boolean = false, isFirst: Boolean = true, isLast: Boolean = true) {
    val frame = FrameDrawable(context, context.getString(labelId), isActive = isActive, isFirst = isFirst, isLast = isLast)
    val padding = context.dp(CARD_PADDING)
    val textPadding = if (this is ViewGroup) 0 else padding
    val sidePadding = if (this is ViewGroup) padding else context.dp(FRAME_PADDING)
    background = frame
    setPadding(sidePadding, (if (isFirst) frame.contentOffset else 0) + textPadding, sidePadding, if (isLast) textPadding else 0)
    updateLayoutParams<ViewGroup.MarginLayoutParams> {
        setMargins(context.dp(FRAME_MARGIN), if (isFirst) context.dp(CARD_GAP) else 0, context.dp(FRAME_MARGIN), 0)
    }
}
