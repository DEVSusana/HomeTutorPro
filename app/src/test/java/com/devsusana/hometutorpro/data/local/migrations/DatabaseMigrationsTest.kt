package com.devsusana.hometutorpro.data.local.migrations

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [DatabaseMigrations], verifying idempotent schema repair in [DatabaseMigrations.MIGRATION_11_12].
 */
class DatabaseMigrationsTest {

    private fun mockTableInfoCursor(columnNames: List<String>): Cursor {
        val cursor = mockk<Cursor>(relaxed = true)
        var index = -1
        every { cursor.moveToNext() } answers {
            index++
            index < columnNames.size
        }
        every { cursor.getColumnIndex("name") } returns 1
        every { cursor.getString(1) } answers { columnNames[index] }
        return cursor
    }

    @Test
    fun `MIGRATION_11_12 repairs unique composite index on schedule_exceptions`() {
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        val executedSql = mutableListOf<String>()
        every { db.execSQL(any()) } answers {
            executedSql.add(firstArg())
        }
        every { db.query("PRAGMA table_info(schedule_exceptions)") } returns mockTableInfoCursor(
            listOf("id", "professorId", "studentId", "originalScheduleId", "exceptionDate", "type")
        )

        DatabaseMigrations.MIGRATION_11_12.migrate(db)

        assertTrue(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS `class_logs`") })
        assertTrue(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS `transaction_logs`") })
        assertFalse(executedSql.any { it.contains("RENAME TO schedule_exceptions_old") })
        assertTrue(
            executedSql.any {
                it.contains("DROP INDEX IF EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate`")
            }
        )
        assertTrue(
            executedSql.any {
                it.startsWith("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate`")
            }
        )
    }

    @Test
    fun `MIGRATION_11_12 rebuilds legacy schedule_exceptions table when type column is missing`() {
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        val executedSql = mutableListOf<String>()
        every { db.execSQL(any()) } answers {
            executedSql.add(firstArg())
        }
        every { db.query("PRAGMA table_info(schedule_exceptions)") } returns mockTableInfoCursor(
            listOf("id", "professorId", "studentId", "originalScheduleId", "exceptionDate", "isCancelled")
        )

        DatabaseMigrations.MIGRATION_11_12.migrate(db)

        assertTrue(executedSql.any { it.contains("RENAME TO schedule_exceptions_old") })
        val dropIdx = executedSql.indexOfLast {
            it.contains("DROP INDEX IF EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate`")
        }
        val createNonUniqueIdx = executedSql.indexOfLast {
            it.startsWith("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate`")
        }
        assertTrue("Expected DROP INDEX before non-unique CREATE INDEX", dropIdx in 0 until createNonUniqueIdx)
        verify(atLeast = 1) { db.query("PRAGMA table_info(schedule_exceptions)") }
    }
}
