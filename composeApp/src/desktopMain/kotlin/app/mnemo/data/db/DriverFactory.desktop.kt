package app.mnemo.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mnemo.db.MnemoDatabase
import java.io.File
import java.util.Properties

actual class DriverFactory {
    actual fun create(path: String?): SqlDriver {
        val url = if (path == null) JdbcSqliteDriver.IN_MEMORY else "jdbc:sqlite:$path"
        path?.let { File(it).parentFile?.mkdirs() }
        val props = Properties().apply { put("foreign_keys", "true") }
        val driver = JdbcSqliteDriver(url, props)
        migrate(driver)
        return driver
    }

    private fun migrate(driver: SqlDriver) {
        val current =
            driver
                .executeQuery(
                    null,
                    "PRAGMA user_version;",
                    { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L) },
                    0,
                ).value
        val target = MnemoDatabase.Schema.version
        // A database written by a newer Mnemo: opening it would stamp it with this older version,
        // and the next upgrade would replay migrations onto tables that already have the change.
        check(current <= target) {
            "This collection was saved by a newer version of Mnemo (database v$current, this app reads up to v$target). " +
                "Update Mnemo to open it."
        }
        if (current == target) return
        // All or nothing: a crash half way must not leave a half-migrated file behind.
        object : app.cash.sqldelight.TransacterImpl(driver) {}.transaction {
            if (current == 0L) {
                MnemoDatabase.Schema.create(driver)
            } else {
                MnemoDatabase.Schema.migrate(driver, current, target)
            }
            driver.execute(null, "PRAGMA user_version = $target;", 0)
        }
    }
}
