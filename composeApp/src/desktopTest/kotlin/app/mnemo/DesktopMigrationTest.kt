package app.mnemo

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.mnemo.data.db.DriverFactory
import app.mnemo.db.MnemoDatabase
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The desktop driver upgrades every older schema in place and refuses a newer one. */
class DesktopMigrationTest {
    private val snapshots = File(System.getProperty("mnemo.repoDir"), "composeApp/src/commonMain/sqldelight/databases")

    /** A copy of schema snapshot [version] holding one deck, stamped as that version. */
    private fun oldDatabase(version: Int): File {
        val f = File.createTempFile("mnemo-v$version-", ".db")
        File(snapshots, "$version.db").copyTo(f, overwrite = true)
        DriverManager.getConnection("jdbc:sqlite:${f.absolutePath}").use { c ->
            c.createStatement().use { st ->
                st.executeUpdate("INSERT INTO deck(parent_id, name, settings_json, created_at) VALUES (NULL, 'Old deck', '{}', 1)")
                st.executeUpdate("PRAGMA user_version = $version")
            }
        }
        return f
    }

    private fun SqlDriver.long(sql: String): Long? =
        executeQuery(
            null,
            sql,
            { c -> QueryResult.Value(if (c.next().value) c.getLong(0) else null) },
            0,
        ).value

    private fun SqlDriver.text(sql: String): String? =
        executeQuery(
            null,
            sql,
            { c -> QueryResult.Value(if (c.next().value) c.getString(0) else null) },
            0,
        ).value

    @Test
    fun everyOlderSchemaUpgradesToTheCurrentOne() {
        val target = MnemoDatabase.Schema.version
        for (v in 1 until target.toInt()) {
            val f = oldDatabase(v)
            val driver = DriverFactory().create(f.absolutePath)
            try {
                assertEquals(target, driver.long("PRAGMA user_version"), "v$v")
                // The deck made before the upgrade has an identity for sync now.
                assertNotNull(driver.text("SELECT uid FROM deck WHERE name = 'Old deck'"), "v$v deck uid")
                assertEquals(0L, driver.long("SELECT count(*) FROM deleted_deck"), "v$v")
                // Cards carry a modification stamp, kept up to date by a trigger.
                assertEquals(1L, driver.long("SELECT count(*) FROM sqlite_master WHERE type = 'trigger' AND name = 'card_modified'"), "v$v")
                assertEquals(0L, driver.long("SELECT count(*) FROM deleted_review"), "v$v")
            } finally {
                driver.close()
                f.delete()
            }
        }
    }

    @Test
    fun aDatabaseFromANewerAppIsNotOpenedOrRestamped() {
        val target = MnemoDatabase.Schema.version
        val f = oldDatabase(target.toInt())
        DriverManager.getConnection("jdbc:sqlite:${f.absolutePath}").use { c ->
            c.createStatement().use { it.executeUpdate("PRAGMA user_version = ${target + 1}") }
        }
        val e = assertFailsWith<IllegalStateException> { DriverFactory().create(f.absolutePath) }
        assertTrue("newer version of Mnemo" in e.message.orEmpty())
        val stamp =
            DriverManager.getConnection("jdbc:sqlite:${f.absolutePath}").use { c ->
                c.createStatement().executeQuery("PRAGMA user_version").getLong(1)
            }
        assertEquals(target + 1, stamp)
        f.delete()
    }
}
