package hr.senea.quitsmoking

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import hr.senea.quitsmoking.widget.WidgetSync
import javax.inject.Inject

@HiltAndroidApp
class QuitSmokingApp : Application() {

    @Inject lateinit var widgetSync: WidgetSync

    override fun onCreate() {
        super.onCreate()
        widgetSync.start()
    }
}
