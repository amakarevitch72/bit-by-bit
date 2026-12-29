package app.bitbybit

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.bitbybit.data.Difficulty
import app.bitbybit.data.LevelRepository
import app.bitbybit.data.ProgressStore
import app.bitbybit.data.SaveGame
import app.bitbybit.data.currentLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class StorageTest {
    @Test
    fun bundledLevels() = runBlocking {
        val repo = LevelRepository.load()
        assertEquals((1..24).toList(), repo.data.levels.map { it.n })
        val ids = "and or not nand_nor xor half_adder full_adder adder4 subtractor comparator seg7 alu4 keypad " +
            "calculator sr_latch dff register counter ram pc decoder control datapath first_program"
        assertEquals(ids.split(" "), (1..24).map { repo.level(it).id })
    }

    @Test
    fun reopenAndReset() = runBlocking {
        val dir = createTempDirectory().toFile()
        val file = File(dir, "progress.preferences_pb")
        suspend fun session(block: suspend (ProgressStore) -> Unit) {
            val job = Job()
            try {
                val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) { file }
                block(ProgressStore(store))
            } finally {
                job.cancelAndJoin()
            }
        }
        try {
            session {
                assertEquals(SaveGame(null, emptySet(), emptySet()), it.save.first())
                it.markComplete(1)
            }
            session {
                assertEquals(Difficulty.NORMAL, it.save.first().difficulty)
                it.newGame(Difficulty.HARD)
                it.markComplete(1, hard = true)
                it.markComplete(2)
            }
            session {
                val save = it.save.first()
                assertEquals(SaveGame(Difficulty.HARD, setOf(1, 2), setOf(1)), save)
                assertEquals(3, currentLevel(save.completed, 24))
                it.newGame(Difficulty.NORMAL)
                assertEquals(SaveGame(Difficulty.NORMAL, emptySet(), emptySet()), it.save.first())
            }
            file.writeText("invalid preferences")
            assertFailsWith<IOException> { session { it.save.first() } }
            Unit
        } finally {
            dir.deleteRecursively()
        }
    }
}
