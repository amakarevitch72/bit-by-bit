package app.bitbybit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.bitbybit.data.ProgressStore
import app.bitbybit.ui.App
import app.bitbybit.ui.theme.Bb
import java.awt.Dimension
import java.io.File

private fun progressFile(): File {
    val home = System.getProperty("user.home")
    val directory = when {
        System.getProperty("os.name").startsWith("Mac") -> File(home, "Library/Application Support")
        System.getProperty("os.name").startsWith("Windows") ->
            System.getenv("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local")
        else -> File(home, ".local/share")
    }
    return File(directory, "BitByBit/progress.preferences_pb")
}

fun main() {
    val progress = ProgressStore(PreferenceDataStoreFactory.create(produceFile = ::progressFile))
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Bit by Bit",
            state = rememberWindowState(width = 480.dp, height = 850.dp),
        ) {
            window.minimumSize = Dimension(390, 650)
            Box(Modifier.fillMaxSize().background(Bb.Bg), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = 600.dp)) { App(progress) }
            }
        }
    }
}
