package app.bitbybit

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.bitbybit.data.ProgressStore
import app.bitbybit.ui.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class GameTest {
    @Test
    fun completeFirstLevelAndVisitSandbox() {
        val dir = createTempDirectory().toFile()
        val job = Job()
        try {
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) {
                File(dir, "progress.preferences_pb")
            }
            val progress = ProgressStore(store)
            runComposeUiTest {
                setContent { App(progress) }
                // Navigation must dispatch its lifecycle changes on the desktop UI thread.
                fun click(text: String) {
                    val matcher = hasText(text) or hasContentDescription(text)
                    waitUntil(text, timeoutMillis = 5000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
                    val action = onNode(matcher).fetchSemanticsNode().config[SemanticsActions.OnClick]
                    runOnIdle { check(action.action!!.invoke()) }
                    waitForIdle()
                }
                click("New game")
                click("Start Normal game")
                click("Start level")
                click("Start · Normal")
                click("Input A")
                click("Input B")
                click("Input A")
                click("Submit circuit")
                onNodeWithText("LEVEL 1 COMPLETE").assertExists()
                click("Next level")
                click("Start level")
                click("Hard mode · build it yourself")
                click("Probe")
                onNodeWithText("Probe: tap a part to read its pins.").assertExists()
                click("Back")
                click("Back")
                click("Sandbox")
                onNodeWithContentDescription("Switch").performMouseInput { click() }
                onNodeWithContentDescription("Cell A1: empty").performMouseInput { click() }
                val switch = onNodeWithContentDescription("Switch, off", substring = true)
                switch.assertExists()
                val led = onNodeWithContentDescription("LED")
                val target = onNodeWithContentDescription("Cell C1: empty")
                fun drag(from: SemanticsNodeInteraction, to: SemanticsNodeInteraction) {
                    val delta = to.fetchSemanticsNode().boundsInRoot.center - from.fetchSemanticsNode().boundsInRoot.center
                    from.performMouseInput { moveTo(center); press() }
                    mainClock.advanceTimeBy(800)
                    from.performMouseInput { moveTo(center + delta); release() }
                }
                drag(led, target)
                val dark = onNodeWithContentDescription("LED, dark", substring = true)
                dark.assertExists()
                switch.performMouseInput { click() }
                click("Start wire")
                dark.performMouseInput { click() }
                val lit = onNodeWithContentDescription("LED, lit", substring = true)
                val destination = onNodeWithContentDescription("Cell D2: empty")
                drag(lit, destination)
                target.assertExists()
                lit.performMouseInput { click() }
                click("Unwire")
                dark.assertExists()
                click("Remove")
                destination.assertExists()
            }
        } finally {
            runBlocking { job.cancelAndJoin() }
            dir.deleteRecursively()
        }
    }
}
