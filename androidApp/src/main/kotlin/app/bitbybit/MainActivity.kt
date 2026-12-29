package app.bitbybit

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.datastore.preferences.preferencesDataStore
import app.bitbybit.data.ProgressStore
import app.bitbybit.ui.App

private val Context.progressDataStore by preferencesDataStore(name = "progress")
private const val OPEN_ALL_LEVELS = false

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark: force light status/navigation bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val progress = ProgressStore(applicationContext.progressDataStore)
        setContent {
            App(progress, openAllLevels = BuildConfig.DEBUG && OPEN_ALL_LEVELS)
        }
    }
}
