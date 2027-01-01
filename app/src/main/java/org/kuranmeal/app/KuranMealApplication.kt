package org.kuranmeal.app

import android.app.Application
import org.kuranmeal.app.utils.QuranSettings

class KuranMealApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        QuranSettings.applyUiTheme(QuranSettings.getUiTheme(this))
        QuranSettings.applyAppLanguage(QuranSettings.getAppLanguage(this))
    }
}
