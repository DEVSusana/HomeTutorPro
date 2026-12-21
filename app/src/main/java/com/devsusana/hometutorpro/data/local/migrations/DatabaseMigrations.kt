package com.devsusana.hometutorpro.data.local.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Declares all database migrations for Room to keep the AppDatabase class clean and maintainable.
 */
object DatabaseMigrations {

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // Add isCompleted and completedDate columns to schedules table
            database.execSQL("ALTER TABLE schedules ADD COLUMN isCompleted INTEGER NOT NULL DEFAULT 0")
            database.execSQL("ALTER TABLE schedules ADD COLUMN completedDate INTEGER")
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // Add notes column to students table
            database.execSQL("ALTER TABLE students ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // 1. Handle missing columns in students (if any, safely)
            val cursor = database.query("PRAGMA table_info(students)")
            val columns = mutableListOf<String>()
            while (cursor.moveToNext()) {
                val nameIndex = cursor.getColumnIndex("name")
                if (nameIndex != -1) {
                    columns.add(cursor.getString(nameIndex))
                }
            }
            cursor.close()

            if (!columns.contains("studentEmail")) {
                database.execSQL("ALTER TABLE students ADD COLUMN studentEmail TEXT")
            }
            if (!columns.contains("color")) {
                database.execSQL("ALTER TABLE students ADD COLUMN color INTEGER")
            }
            if (!columns.contains("isActive")) {
                database.execSQL("ALTER TABLE students ADD COLUMN isActive INTEGER NOT NULL DEFAULT 1")
            }
            if (!columns.contains("lastClassDate")) {
                database.execSQL("ALTER TABLE students ADD COLUMN lastClassDate INTEGER")
            }

            // 2. Migrate schedules (TEXT -> INTEGER for dayOfWeek)
            database.execSQL("ALTER TABLE schedules RENAME TO schedules_old")
            database.execSQL("""
                CREATE TABLE schedules (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    cloudId TEXT,
                    studentId INTEGER NOT NULL,
                    dayOfWeek INTEGER NOT NULL,
                    startTime TEXT NOT NULL,
                    endTime TEXT NOT NULL,
                    isCompleted INTEGER NOT NULL DEFAULT 0,
                    completedDate INTEGER,
                    syncStatus TEXT NOT NULL,
                    lastModifiedTimestamp INTEGER NOT NULL,
                    pendingDelete INTEGER NOT NULL,
                    FOREIGN KEY(studentId) REFERENCES students(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent())
            
            database.execSQL("""
                INSERT INTO schedules (id, cloudId, studentId, dayOfWeek, startTime, endTime, isCompleted, completedDate, syncStatus, lastModifiedTimestamp, pendingDelete)
                SELECT id, cloudId, studentId, 
                CASE dayOfWeek 
                    WHEN 'MONDAY' THEN 1 
                    WHEN 'TUESDAY' THEN 2 
                    WHEN 'WEDNESDAY' THEN 3 
                    WHEN 'THURSDAY' THEN 4 
                    WHEN 'FRIDAY' THEN 5 
                    WHEN 'SATURDAY' THEN 6 
                    WHEN 'SUNDAY' THEN 7 
                    ELSE 1 
                END, 
                startTime, endTime, isCompleted, completedDate, syncStatus, lastModifiedTimestamp, pendingDelete 
                FROM schedules_old
            """.trimIndent())
            database.execSQL("DROP TABLE schedules_old")
            database.execSQL("CREATE INDEX index_schedules_studentId ON schedules(studentId)")
            database.execSQL("CREATE INDEX index_schedules_cloudId ON schedules(cloudId)")
            database.execSQL("CREATE INDEX index_schedules_syncStatus ON schedules(syncStatus)")

            // 3. Migrate schedule_exceptions (TEXT -> INTEGER for newDayOfWeek)
            database.execSQL("ALTER TABLE schedule_exceptions RENAME TO schedule_exceptions_old")
            database.execSQL("""
                CREATE TABLE schedule_exceptions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    cloudId TEXT,
                    studentId INTEGER NOT NULL,
                    originalScheduleId TEXT NOT NULL,
                    exceptionDate INTEGER NOT NULL,
                    reason TEXT NOT NULL,
                    isCancelled INTEGER NOT NULL,
                    newStartTime TEXT,
                    newEndTime TEXT,
                    newDayOfWeek INTEGER,
                    syncStatus TEXT NOT NULL,
                    lastModifiedTimestamp INTEGER NOT NULL,
                    pendingDelete INTEGER NOT NULL,
                    FOREIGN KEY(studentId) REFERENCES students(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent())
            
            database.execSQL("""
                INSERT INTO schedule_exceptions (id, cloudId, studentId, originalScheduleId, exceptionDate, reason, isCancelled, newStartTime, newEndTime, newDayOfWeek, syncStatus, lastModifiedTimestamp, pendingDelete)
                SELECT id, cloudId, studentId, originalScheduleId, exceptionDate, reason, isCancelled, newStartTime, newEndTime,
                CASE newDayOfWeek 
                    WHEN 'MONDAY' THEN 1 
                    WHEN 'TUESDAY' THEN 2 
                    WHEN 'WEDNESDAY' THEN 3 
                    WHEN 'THURSDAY' THEN 4 
                    WHEN 'FRIDAY' THEN 5 
                    WHEN 'SATURDAY' THEN 6 
                    WHEN 'SUNDAY' THEN 7 
                    ELSE NULL 
                END, 
                syncStatus, lastModifiedTimestamp, pendingDelete 
                FROM schedule_exceptions_old
            """.trimIndent())
            database.execSQL("DROP TABLE schedule_exceptions_old")
            database.execSQL("CREATE INDEX index_schedule_exceptions_studentId ON schedule_exceptions(studentId)")
            database.execSQL("CREATE INDEX index_schedule_exceptions_exceptionDate ON schedule_exceptions(exceptionDate)")
            database.execSQL("CREATE INDEX index_schedule_exceptions_cloudId ON schedule_exceptions(cloudId)")
            database.execSQL("CREATE INDEX index_schedule_exceptions_syncStatus ON schedule_exceptions(syncStatus)")
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE students ADD COLUMN professorId TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE schedules ADD COLUMN professorId TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE schedule_exceptions ADD COLUMN professorId TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE resources ADD COLUMN professorId TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE shared_resources ADD COLUMN professorId TEXT NOT NULL DEFAULT ''")
            
            database.execSQL("CREATE INDEX index_students_professorId ON students(professorId)")
            database.execSQL("CREATE INDEX index_schedules_professorId ON schedules(professorId)")
            database.execSQL("CREATE INDEX index_schedule_exceptions_professorId ON schedule_exceptions(professorId)")
            database.execSQL("CREATE INDEX index_resources_professorId ON resources(professorId)")
            database.execSQL("CREATE INDEX index_shared_resources_professorId ON shared_resources(professorId)")
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // 1. Rename old table
            database.execSQL("ALTER TABLE schedule_exceptions RENAME TO schedule_exceptions_old")

            // 2. Create new table (type field instead of isCancelled, and unique index)
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS `schedule_exceptions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, 
                    `professorId` TEXT NOT NULL, 
                    `cloudId` TEXT, 
                    `studentId` INTEGER NOT NULL, 
                    `originalScheduleId` TEXT NOT NULL, 
                    `exceptionDate` INTEGER NOT NULL, 
                    `reason` TEXT NOT NULL, 
                    `type` TEXT NOT NULL, 
                    `newStartTime` TEXT, 
                    `newEndTime` TEXT, 
                    `newDayOfWeek` INTEGER, 
                    `syncStatus` TEXT NOT NULL, 
                    `lastModifiedTimestamp` INTEGER NOT NULL, 
                    `pendingDelete` INTEGER NOT NULL, 
                    FOREIGN KEY(`studentId`) REFERENCES `students`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE 
                )
            """.trimIndent())

            // 3. Insert data
            database.execSQL("""
                INSERT INTO schedule_exceptions (
                    id, professorId, cloudId, studentId, originalScheduleId, exceptionDate, 
                    reason, type, newStartTime, newEndTime, newDayOfWeek, 
                    syncStatus, lastModifiedTimestamp, pendingDelete
                )
                SELECT 
                    MAX(id), professorId, MAX(cloudId), studentId, originalScheduleId, exceptionDate, 
                    MAX(reason), 
                    CASE 
                        WHEN isCancelled = 1 THEN 'CANCELLED' 
                        WHEN originalScheduleId = 'EXTRA' THEN 'EXTRA' 
                        ELSE 'RESCHEDULED' 
                    END, 
                    MAX(newStartTime), MAX(newEndTime), MAX(newDayOfWeek), 
                    MAX(syncStatus), MAX(lastModifiedTimestamp), MAX(pendingDelete)
                FROM schedule_exceptions_old
                GROUP BY professorId, originalScheduleId, exceptionDate
            """.trimIndent())

            // 4. Drop old table
            database.execSQL("DROP TABLE schedule_exceptions_old")

            // 5. Re-create indices
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_studentId` ON `schedule_exceptions` (`studentId`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_exceptionDate` ON `schedule_exceptions` (`exceptionDate`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_cloudId` ON `schedule_exceptions` (`cloudId`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_syncStatus` ON `schedule_exceptions` (`syncStatus`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId` ON `schedule_exceptions` (`professorId`)")
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate` ON `schedule_exceptions` (`professorId`, `originalScheduleId`, `exceptionDate`)")
        }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("DROP INDEX IF EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate`")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate` ON `schedule_exceptions` (`professorId`, `originalScheduleId`, `exceptionDate`)")
        }
    }

    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("DROP INDEX IF EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate`")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate` ON `schedule_exceptions` (`professorId`, `originalScheduleId`, `exceptionDate`)")
        }
    }

    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // 1. Create class_logs table for SUE completed classes history
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS `class_logs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `professorId` TEXT NOT NULL,
                    `studentId` INTEGER NOT NULL,
                    `scheduleId` TEXT NOT NULL,
                    `date` INTEGER NOT NULL,
                    `startTime` TEXT NOT NULL,
                    `endTime` TEXT NOT NULL,
                    `isExtra` INTEGER NOT NULL,
                    FOREIGN KEY(`studentId`) REFERENCES `students`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_class_logs_studentId` ON `class_logs` (`studentId`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_class_logs_professorId` ON `class_logs` (`professorId`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_class_logs_date` ON `class_logs` (`date`)")

            // 2. Create transaction_logs table for SUE payment/financial history
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS `transaction_logs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `professorId` TEXT NOT NULL,
                    `studentId` INTEGER NOT NULL,
                    `type` TEXT NOT NULL,
                    `amount` REAL NOT NULL,
                    `paymentType` TEXT,
                    `timestamp` INTEGER NOT NULL,
                    FOREIGN KEY(`studentId`) REFERENCES `students`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent())
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_logs_studentId` ON `transaction_logs` (`studentId`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_logs_professorId` ON `transaction_logs` (`professorId`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_logs_timestamp` ON `transaction_logs` (`timestamp`)")

            // 3. Idempotently heal schedule_exceptions if a prior SupportFactoryHelper bug stamped user_version = 11
            repairScheduleExceptionsSchema(database)
        }
    }

    private fun repairScheduleExceptionsSchema(database: SupportSQLiteDatabase) {
        val columns = mutableSetOf<String>()
        database.query("PRAGMA table_info(schedule_exceptions)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx != -1) columns.add(cursor.getString(nameIdx))
            }
        }
        if (columns.isEmpty()) return

        if ("professorId" !in columns) {
            database.execSQL("ALTER TABLE schedule_exceptions ADD COLUMN professorId TEXT NOT NULL DEFAULT ''")
        }
        if ("type" !in columns) {
            MIGRATION_8_9.migrate(database)
        }
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_studentId` ON `schedule_exceptions` (`studentId`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_exceptionDate` ON `schedule_exceptions` (`exceptionDate`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_cloudId` ON `schedule_exceptions` (`cloudId`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_syncStatus` ON `schedule_exceptions` (`syncStatus`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId` ON `schedule_exceptions` (`professorId`)")
        database.execSQL("DROP INDEX IF EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate`")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_exceptions_professorId_originalScheduleId_exceptionDate` ON `schedule_exceptions` (`professorId`, `originalScheduleId`, `exceptionDate`)")
    }
}
