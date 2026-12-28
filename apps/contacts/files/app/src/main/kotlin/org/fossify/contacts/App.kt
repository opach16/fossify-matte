package org.fossify.contacts

import org.fossify.commons.FossifyApp
import org.fossify.contacts.helpers.setupMatteContacts

class App : FossifyApp() {
    override fun onCreate() {
        setupMatteContacts()
        super.onCreate()
    }
}
