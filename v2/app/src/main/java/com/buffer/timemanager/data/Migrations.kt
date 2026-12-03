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
 * 模板（以后加 v2 时照抄）：
 * ```
 * val MIGRATION_1_2 = object : Migration(1, 2) {
 *     override fun migrate(db: SupportSQLiteDatabase) {
 *         // 加列必须带 DEFAULT，否则老数据行会违反 NOT NULL
 *         db.execSQL("ALTER TABLE fuzzy_events ADD COLUMN colorTag INTEGER NOT NULL DEFAULT 0")
 *         // 建索引/新表也写在这里
 *     }
 * }
 * ```
 */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    // 目前为 v1，暂无迁移。新增版本时在这里追加。
)
