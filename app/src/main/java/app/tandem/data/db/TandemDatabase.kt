package app.tandem.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        ProfileEntity::class,
        CheckInEntity::class,
        SessionEntity::class,
        RoundEntity::class,
        StopEventEntity::class,
        ProgramEntity::class,
        ProfileSettingsEntity::class,
        LevelOptionsEntity::class,
        SavedGameEntity::class,
        CustomMoveEntity::class,
        NextDayEntity::class,
        DeviceEntity::class,
        CheckUpEntity::class,
        ActivityEntity::class,
    ],
    version = 12,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // profile_settings
        AutoMigration(from = 2, to = 3), // level_options
        AutoMigration(from = 3, to = 4), // saved_game
        AutoMigration(from = 4, to = 5), // custom_move
        AutoMigration(from = 5, to = 6), // next_day_check
        AutoMigration(from = 6, to = 7), // beat, recall and suggestion columns
        AutoMigration(from = 7, to = 8), // device, and program.locked
        AutoMigration(from = 8, to = 9), // heart-rate columns
        AutoMigration(from = 9, to = 10), // check_up
        AutoMigration(from = 10, to = 11), // next_day_check.dayAfter
        AutoMigration(from = 11, to = 12), // activity
    ],
)
abstract class TandemDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao
    abstract fun log(): LogDao
    abstract fun settings(): SettingsDao
    abstract fun levelOptions(): LevelOptionsDao
    abstract fun savedGames(): SavedGameDao
    abstract fun customMoves(): CustomMoveDao
    abstract fun nextDay(): NextDayDao
    abstract fun device(): DeviceDao
    abstract fun checkUps(): CheckUpDao
    abstract fun activities(): ActivityDao
    abstract fun programs(): ProgramDao
    abstract fun erase(): EraseDao
    abstract fun backup(): BackupDao

    companion object {
        const val NAME = "tandem.db"

        init {
            System.loadLibrary("sqlcipher")
        }

        /**
         * The secret is already 32 random bytes, so it is given to SQLCipher as a raw key
         * (x'...'), which skips the slow passphrase stretching on every connection.
         */
        fun rawKey(secret: ByteArray): ByteArray =
            ("x'" + secret.joinToString("") { "%02x".format(it) } + "'").toByteArray()

        /** Opens the encrypted database file. [passphrase] comes from [DatabaseKey]. */
        fun open(context: Context, passphrase: ByteArray): TandemDatabase =
            Room.databaseBuilder(context.applicationContext, TandemDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(rawKey(passphrase)))
                .build()

        /** An encrypted database that lives only in memory, for tests. */
        fun inMemory(context: Context, passphrase: ByteArray): TandemDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, TandemDatabase::class.java)
                .openHelperFactory(SupportOpenHelperFactory(rawKey(passphrase)))
                .build()
    }
}
