package org.fossify.math

import org.fossify.commons.FossifyApp
import org.fossify.math.helpers.setupMatteStyle

class App : FossifyApp() {
    override fun onCreate() {
        setupMatteStyle()
        super.onCreate()
    }
}
