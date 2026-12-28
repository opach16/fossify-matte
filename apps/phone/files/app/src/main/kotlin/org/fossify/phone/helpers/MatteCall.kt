package org.fossify.phone.helpers

import android.content.Intent
import android.net.Uri
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.isDefaultDialer
import org.fossify.commons.extensions.launchActivityIntent
import org.fossify.commons.helpers.PERMISSION_CALL_PHONE
import org.fossify.phone.activities.DialerActivity

/**
 * Replaces the function of the same name in commons. That one starts the dialer of the "org.fossify.phone"
 * package, which is a different app than this fork.
 */
fun BaseSimpleActivity.launchCallIntent(recipient: String, handle: PhoneAccountHandle? = null) {
    handlePermission(PERMISSION_CALL_PHONE) {
        Intent(if (it) Intent.ACTION_CALL else Intent.ACTION_DIAL).apply {
            data = Uri.fromParts("tel", recipient, null)
            if (handle != null) {
                putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
            }

            if (isDefaultDialer()) {
                setClass(this@launchCallIntent, DialerActivity::class.java)
            }

            launchActivityIntent(this)
        }
    }
}
