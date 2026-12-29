package org.fossify.math

import org.fossify.commons.FossifyApp
import org.fossify.math.helpers.setupMatteGlass
import org.fossify.math.helpers.setupMatteStyle

class App : FossifyApp() {
    override fun onCreate() {
        setupMatteStyle()
        setupMatteGlass()
        super.onCreate()
    }
}
