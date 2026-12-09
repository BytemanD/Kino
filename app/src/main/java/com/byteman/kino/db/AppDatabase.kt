package com.byteman.kino.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.TvSeason

@Database(entities = [MediaItem::class, TvSeason::class], version = 3, exportSchema = false)
@TypeConverters(DateConverter::class, MediaTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao

    abstract fun mediaSeasonDao(): TvSeasonDao

    companion object {
        /** v3：media_items 新增 favorite 收藏列（增量迁移，不清库） */
        private val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE media_items ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
                }
            }

        @Volatile
        private var instance: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cinewall_database",
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
