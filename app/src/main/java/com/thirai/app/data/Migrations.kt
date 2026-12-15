package com.thirai.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Schema changes. The SQL is kept as plain strings so a JVM test can compare it with the exported schema. */
object Migrations {
    /** Version 2 adds accounts. Patients, doses, logs, attention and audit are untouched. */
    val V1_TO_V2 = listOf(
        "CREATE TABLE IF NOT EXISTS `account` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `role` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `pinHash` TEXT NOT NULL, `pinSalt` TEXT NOT NULL, `patientId` INTEGER, `createdAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_account_patientId` ON `account` (`patientId`)"
    )

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) = V1_TO_V2.forEach(db::execSQL)
    }

    /** Version 3 adds the patient's language (old patients keep Tamil) and an optional pharmacist voice note per dose. */
    val V2_TO_V3 = listOf(
        "ALTER TABLE `patient` ADD COLUMN `language` TEXT NOT NULL DEFAULT 'ta'",
        "ALTER TABLE `dose` ADD COLUMN `voiceNote` TEXT NOT NULL DEFAULT ''"
    )

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) = V2_TO_V3.forEach(db::execSQL)
    }

    val ALL = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
