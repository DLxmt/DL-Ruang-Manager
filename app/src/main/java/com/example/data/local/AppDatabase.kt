package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.data.model.AccountStatus
import com.example.data.model.AuthMethod
import com.example.data.model.GroupMode
import com.example.data.model.NoteCategory
import com.example.data.model.ProxyProtocol
import com.example.data.model.ServiceProvider

class WorkspaceTypeConverters {
    @TypeConverter fun fromProvider(v: ServiceProvider): String = v.name
    @TypeConverter fun toProvider(v: String): ServiceProvider = ServiceProvider.valueOf(v)

    @TypeConverter fun fromAuthMethod(v: AuthMethod): String = v.name
    @TypeConverter fun toAuthMethod(v: String): AuthMethod = AuthMethod.valueOf(v)

    @TypeConverter fun fromStatus(v: AccountStatus): String = v.name
    @TypeConverter fun toStatus(v: String): AccountStatus = AccountStatus.valueOf(v)

    @TypeConverter fun fromGroupMode(v: GroupMode): String = v.name
    @TypeConverter fun toGroupMode(v: String): GroupMode = GroupMode.valueOf(v)

    @TypeConverter fun fromProxyProtocol(v: ProxyProtocol): String = v.name
    @TypeConverter fun toProxyProtocol(v: String): ProxyProtocol = ProxyProtocol.valueOf(v)

    @TypeConverter fun fromNoteCategory(v: NoteCategory): String = v.name
    @TypeConverter fun toNoteCategory(v: String): NoteCategory = NoteCategory.valueOf(v)
}

@Database(
    entities = [
        AiAccountEntity::class,
        AgentGroupEntity::class,
        GroupMemberEntity::class,
        GroupMessageEntity::class,
        ProxyNodeEntity::class,
        NotebookEntryEntity::class,
        PromptShortcutEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(WorkspaceTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun aiAccountDao(): AiAccountDao
    abstract fun agentGroupDao(): AgentGroupDao
    abstract fun proxyDao(): ProxyDao
    abstract fun notebookDao(): NotebookDao
    abstract fun promptShortcutDao(): PromptShortcutDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN weeklyUsageUsed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN weeklyUsageLimit INTEGER NOT NULL DEFAULT 100")
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN totalTokensUsed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN totalTokensLimit INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN usageSourceLabel TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE group_messages ADD COLUMN attachmentUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE group_messages ADD COLUMN attachmentName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE group_messages ADD COLUMN attachmentMimeType TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE group_messages ADD COLUMN attachmentType TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE group_messages ADD COLUMN attachmentSizeBytes INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN customIconUri TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN planLabel TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_accounts ADD COLUMN imageModelName TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dl_ruang_manager.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
