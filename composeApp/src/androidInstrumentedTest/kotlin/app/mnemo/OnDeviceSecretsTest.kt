package app.mnemo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mnemo.platform.Ai
import app.mnemo.platform.SEALED_PREFIX
import app.mnemo.platform.Secrets
import app.mnemo.platform.appContext
import app.mnemo.platform.readAppFile
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** On the phone the AI key file holds Keystore-encrypted text, never the key itself. */
@RunWith(AndroidJUnit4::class)
class OnDeviceSecretsTest {
    @Before
    fun setUp() {
        appContext = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    }

    @After
    fun clear() {
        Ai.saveKey("")
    }

    @Test
    fun theKeyFileIsEncryptedAndReadsBack() {
        Ai.saveKey("sk-ant-on-device-test")
        val stored = readAppFile(Ai.KEY_FILE).orEmpty()
        assertTrue(stored.startsWith(SEALED_PREFIX), "stored as $stored")
        assertTrue("sk-ant-on-device-test" !in stored)
        assertEquals("sk-ant-on-device-test", Secrets.open(stored))
    }
}
