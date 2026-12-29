package app.bitbybit

import androidx.compose.ui.window.ComposeUIViewController
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.bitbybit.data.ProgressStore
import app.bitbybit.ui.App
import kotlinx.cinterop.ExperimentalForeignApi
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
private val progress by lazy {
    val directory = NSFileManager.defaultManager.URLForDirectory(
        NSApplicationSupportDirectory, NSUserDomainMask, null, true, null,
    )
    val path = requireNotNull(directory?.path).toPath() / "progress.preferences_pb"
    ProgressStore(PreferenceDataStoreFactory.createWithPath { path })
}

fun MainViewController() = ComposeUIViewController { App(progress) }
