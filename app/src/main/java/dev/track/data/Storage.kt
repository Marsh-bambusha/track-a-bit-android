package dev.track.data

import androidx.room.*
import dev.track.domain.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Profile(val age:Int, val height:Double, val weight:Double, val male:Boolean,
    val activity:Double, val adjustment:Int, val water:Int, val imperial:Boolean, val dark:Boolean,
    @PrimaryKey val id:Int=1, val changeKg:Double?=null, val startDay:Long?=null,
    val deadline:Long?=null, val customKcal:Int?=null, val onlyDay:Long?=null,
    val weeklySummary:Boolean?=null,
    @ColumnInfo(defaultValue="0") val followSystem:Boolean=false) {
    fun goal(date:java.time.LocalDate=java.time.LocalDate.now()):Nutrition {
        val day=date.toEpochDay()
        if(customKcal!=null && (onlyDay==null || onlyDay==day)) return targets(customKcal.toDouble(),1.0,0)
        val active=day in (startDay?:Long.MIN_VALUE)..(deadline?:Long.MAX_VALUE)
        return targets(bmr(weight,height,age,male),activity,if(active) adjustment else 0)
    }
}
@Entity
data class Entry(val day:String, val kind:String, val name:String, val amount:Double,
    @Embedded val nutrients:Nutrition=Nutrition(), val meal:String="", val energy:Double=0.0,
    @PrimaryKey(autoGenerate=true) val id:Long=0,
    val barcode: String? = null, val brand: String? = null, val servingGrams: Double? = null)

@Dao
interface DiaryDao {
    @Query("SELECT * FROM Profile WHERE id=1") fun profile():Flow<Profile?>
    @Upsert suspend fun save(profile:Profile)
    @Query("SELECT * FROM Entry ORDER BY day DESC, id DESC") fun history():Flow<List<Entry>>
    @Insert suspend fun add(vararg rows:Entry)
    @Delete suspend fun remove(entry:Entry)
    @Query("SELECT * FROM Recipe ORDER BY id DESC") fun recipes(): Flow<List<Recipe>>
    @Insert suspend fun addRecipe(recipe: Recipe)
    @Query("SELECT * FROM Entry WHERE kind='Recipe' AND barcode=:barcode ORDER BY id DESC LIMIT 1")
    suspend fun barcodeFood(barcode: String): Entry?
    @Upsert suspend fun putFood(entry: Entry)

    @Query("SELECT * FROM Profile WHERE id=1") suspend fun currentProfile(): Profile?
    @Query("SELECT * FROM Entry ORDER BY id") suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM Recipe ORDER BY id") suspend fun allRecipes(): List<Recipe>
    @Query("DELETE FROM Entry") suspend fun clearEntries()
    @Query("DELETE FROM Recipe") suspend fun clearRecipes()
    @Query("DELETE FROM Profile") suspend fun clearProfile()
    @Insert suspend fun insertEntries(rows: List<Entry>)
    @Insert suspend fun insertRecipes(rows: List<Recipe>)

    @Transaction
    suspend fun snapshot(legacyWeekly: Boolean): DiaryBackup {
        val profile = checkNotNull(currentProfile())
        return DiaryBackup(profile = profile.copy(weeklySummary = profile.weeklySummary ?: legacyWeekly),
            entries = allEntries(), recipes = allRecipes())
    }

    @Transaction
    suspend fun replaceDiary(backup: DiaryBackup) {
        clearEntries()
        clearRecipes()
        clearProfile()
        save(backup.profile)
        insertEntries(backup.entries)
        insertRecipes(backup.recipes)
    }
}
@Database(entities=[Profile::class, Entry::class, Recipe::class],version=6,exportSchema=false)
@TypeConverters(RecipeConverters::class)
abstract class DiaryDb: RoomDatabase() {
    abstract fun diary():DiaryDao
    companion object {
        val themeMigration = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Profile ADD COLUMN followSystem INTEGER NOT NULL DEFAULT 0")
            }
        }
        val weeklyMigration = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Profile ADD COLUMN weeklySummary INTEGER")
            }
        }
        val foodMigration = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                listOf("saturatedFat", "cholesterolMg", "sodiumMg", "fiber", "sugars", "servingGrams").forEach {
                    db.execSQL("ALTER TABLE Entry ADD COLUMN $it REAL")
                }
                db.execSQL("ALTER TABLE Entry ADD COLUMN barcode TEXT")
                db.execSQL("ALTER TABLE Entry ADD COLUMN brand TEXT")
            }
        }
        val recipeMigration = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS Recipe (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                        "servings REAL NOT NULL, ingredients TEXT NOT NULL)",
                )
            }
        }
        val planMigration=object:androidx.room.migration.Migration(1,2) {
            override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Profile ADD COLUMN changeKg REAL")
                for(column in listOf("startDay","deadline","customKcal","onlyDay")) {
                    db.execSQL("ALTER TABLE Profile ADD COLUMN $column INTEGER")
                }
            }
        }
    }
}
