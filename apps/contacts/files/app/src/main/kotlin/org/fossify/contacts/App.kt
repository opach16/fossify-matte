package org.fossify.contacts

import org.fossify.commons.FossifyApp
import org.fossify.contacts.helpers.setupMatteContacts
import org.fossify.contacts.helpers.setupMatteGlass

class App : FossifyApp() {
    override fun onCreate() {
        setupMatteContacts()
        super.onCreate()
        setupMatteGlass()
    }
}
