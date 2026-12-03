package com.buffer.timemanager.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库迁移总表。
 *
 * 规则（关系到老用户能否无缝升级）：
 * 1. 只增不改：新字段必须带默认值或有可空类型，禁止重命名/删除已有列。
 * 2. 每次把 [BufferDatabase] 的 version +1，并在这里补一条 Migration。
 * 3. ★ 永远不要加 fallbackToDestructiveMigration()——它会在结构变化时直接删库，
 *    用户数据全部丢失。宁可启动时报错，也不要静默清零。
 * 4. 每条 Migration 都要在 MigrationTest 里覆盖“旧版建库 → 迁移 → 校验数据还在”。
 *
 * 模板（以后加 v3 时照抄）：
 * ```
 * val MIGRATION_2_3 = object : Migration(2, 3) {
 *     override fun migrate(db: SupportSQLiteDatabase) {
 *         // 加列必须带 DEFAULT，否则老数据行会违反 NOT NULL
 *         db.execSQL("ALTER TABLE fuzzy_events ADD COLUMN colorTag INTEGER NOT NULL DEFAULT 0")
 *         // 建索引/新表也写在这里
 *     }
 * }
 * ```
 */

/**
 * v1 → v2：新增番茄钟会话表（v2.1.0）。
 *
 * 纯建表 + 建索引，不碰任何既有表 —— 老数据一行都不会动。
 * 列定义必须和 [com.buffer.timemanager.data.entity.PomodoroSession] 完全对齐：
 * `completed` / `note` / `phase` / `created_at` 都是 NOT NULL，所以必须带 DEFAULT，
 * 否则 SQLite 插入老行时会直接报错（这里表是空的，但约定要守住）。
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `pomodoro_sessions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `schedule_id` INTEGER,
            `start_time` INTEGER NOT NULL,
            `planned_duration` INTEGER NOT NULL,
            `actual_duration` INTEGER,
            `completed` INTEGER NOT NULL DEFAULT 0,
            `interrupted_at` INTEGER,
            `note` TEXT NOT NULL DEFAULT '',
            `phase` TEXT NOT NULL DEFAULT 'FOCUS',
            `created_at` INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pomodoro_sessions_schedule_id` " +
                "ON `pomodoro_sessions` (`schedule_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pomodoro_sessions_start_time` " +
                "ON `pomodoro_sessions` (`start_time`)"
        )
    }
}

/**
 * v2 → v3：模糊日程新增「手动紧迫度」（v3.8.0）。
 *
 * 只加一列，且是 REAL（可空、无 DEFAULT）——老数据全是 NULL，等于全部「跟随时间」，
 * 行为与升级前一致，不重建表、不搬数据。
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE fuzzy_events ADD COLUMN manualProgress REAL")
    }
}

/**
 * v3 → v4：活动记录新增「备注」（v4.0.8）。
 *
 * 只加一列、带默认空串——老记录全是空备注，行为与升级前一致。
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE activity_logs ADD COLUMN note TEXT NOT NULL DEFAULT ''")
    }
}

/**
 * v4 → v5：习惯与打卡（5.0.0）。
 *
 * 两张新表，不碰任何老表。`habits.archived` / `habit_checkins.count` 都是 NOT NULL 带默认，
 * 新表没有历史数据，直接建即可。
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habits` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`emoji` TEXT NOT NULL, " +
                "`color` INTEGER NOT NULL, " +
                "`dailyGoal` INTEGER NOT NULL, " +
                "`unit` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`archived` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit_checkins` (" +
                "`habitId` INTEGER NOT NULL, " +
                "`epochDay` INTEGER NOT NULL, " +
                "`count` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`habitId`, `epochDay`))"
        )
    }
}

/** 唯一的迁移清单。★ 只应存在这一份，[BufferDatabase] 通过它注册。 */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_1_2,
    MIGRATION_2_3,
    MIGRATION_3_4,
    MIGRATION_4_5,
)
