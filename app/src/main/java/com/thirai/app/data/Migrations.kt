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

    /**
     * Version 4 gives every account a unique username, built from its name and id for accounts that already exist,
     * adds the pharmacy and area of a pharmacist, and records which pharmacist issued each dose.
     */
    val V3_TO_V4 = listOf(
        "ALTER TABLE `account` ADD COLUMN `username` TEXT NOT NULL DEFAULT ''",
        "UPDATE `account` SET `username` = lower(replace(`name`, ' ', '')) || `id`",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_account_username` ON `account` (`username`)",
        "ALTER TABLE `account` ADD COLUMN `pharmacy` TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE `account` ADD COLUMN `area` TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE `dose` ADD COLUMN `issuedBy` INTEGER NOT NULL DEFAULT 0"
    )

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) = V3_TO_V4.forEach(db::execSQL)
    }

    val ALL = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
