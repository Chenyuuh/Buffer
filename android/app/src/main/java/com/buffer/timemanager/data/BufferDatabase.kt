package com.buffer.timemanager.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.buffer.timemanager.data.entity.PomodoroSession

/**
 * ★ 升级兼容的三条铁律（覆盖安装能不能保住数据全看这里）：
 * 1. 数据库文件名固定 `buffer.db`，永远不要改。
 * 2. 绝不允许 `fallbackToDestructiveMigration()`——它会在版本号对不上时直接清库。
 * 3. 版本号 +1 时，调用方必须往 [ALL_MIGRATIONS] 里补一个 Migration，
 *    并让 schemas/ 下的 json 一起提交，否则升级就是一次静默的数据删除。
 */
@Database(
    entities = [
        Tag::class,
        ExactEvent::class,
        FuzzyEvent::class,
        ActivityLog::class,
        Todo::class,
        PomodoroSession::class,
        Habit::class,
        HabitCheckIn::class
    ],
    version = 5,
    exportSchema = true
)
abstract class BufferDatabase : RoomDatabase() {

    abstract fun tagDao(): TagDao
    abstract fun exactEventDao(): ExactEventDao
    abstract fun fuzzyEventDao(): FuzzyEventDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun todoDao(): TodoDao
    abstract fun pomodoroDao(): PomodoroDao
    abstract fun habitDao(): HabitDao
    abstract fun maintenanceDao(): MaintenanceDao

    companion object {
        private const val DB_NAME = "buffer.db"

        @Volatile
        private var instance: BufferDatabase? = null

        fun get(context: Context): BufferDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): BufferDatabase =
            Room.databaseBuilder(context, BufferDatabase::class.java, DB_NAME)
                .addMigrations(*ALL_MIGRATIONS)
                .build()
    }
}

/**
 * 迁移清单。当前版本 1，所以是空的。
 *
 * 下一次改表时照着抄：
 * ```
 * val MIGRATION_1_2 = object : Migration(1, 2) {
 *     override fun migrate(db: SupportSQLiteDatabase) {
 *         db.execSQL("ALTER TABLE exact_events ADD COLUMN location TEXT NOT NULL DEFAULT ''")
 *     }
 * }
 * val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2)
 * ```
 */
// 迁移清单本身在 data/Migrations.kt 里，避免两处声明同名顶层属性。
