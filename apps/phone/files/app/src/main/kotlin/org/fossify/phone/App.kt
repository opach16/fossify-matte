package org.fossify.phone

import org.fossify.commons.FossifyApp
import org.fossify.phone.helpers.setupMatteStyle

class App : FossifyApp() {
    override fun onCreate() {
        setupMatteStyle()
        super.onCreate()
    }
}
