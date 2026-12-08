package app.mnemo

import app.mnemo.platform.Ai
import app.mnemo.platform.Prefs
import app.mnemo.platform.appDataDir
import app.mnemo.platform.readAppFile
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The AI key lives in its own owner-only file, never in prefs.json (which Android backs up). */
class AiKeyStorageTest {
    private val legacy = "ai.anthropicKey"

    @AfterTest
    fun clear() {
        Ai.saveKey("")
        Ai.forgetCachedKey()
    }

    @Test
    fun aKeyInOldPrefsMovesToItsOwnFile() {
        Ai.saveKey("")
        Prefs.set(legacy, "sk-ant-test-legacy")
        Ai.forgetCachedKey()

        assertEquals("sk-ant-test-legacy", Ai.apiKey)
        assertEquals("", Prefs.get(legacy))
        assertEquals("sk-ant-test-legacy", readAppFile(Ai.KEY_FILE))
    }

    @Test
    fun savedKeyIsOwnerOnlyAndClearingRemovesIt() {
        Ai.saveKey("  AIza-test-key ")
        Ai.forgetCachedKey()
        assertEquals("AIza-test-key", Ai.apiKey)

        val file = File(appDataDir(), Ai.KEY_FILE)
        val perms = Files.getPosixFilePermissions(file.toPath())
        assertEquals(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE), perms)

        Ai.saveKey("")
        Ai.forgetCachedKey()
        assertNull(Ai.apiKey)
        assertEquals(false, file.exists())
    }
}
