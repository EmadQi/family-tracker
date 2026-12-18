package io.github.emadqi.familytracker.data

import android.content.Context
import android.util.Log
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File

/*
 * قاعدة البيانات (Room، داخل الجوال بس). نفس شكل ملف التصدير: أفراد، أقسام، عناصر، سجلات.
 * قيم السجلات والخيارات والأهداف محفوظة JSON بنفس شكلها في الملف، فما يضيع شي بين الحفظ والتصدير.
 */

@Entity(tableName = "members")
data class MemberRow(@PrimaryKey val id: String, val name: String, val pos: Int)

@Entity(tableName = "sections")
data class SectionRow(
    @PrimaryKey val id: String, val name: String, val scope: String, val summary: String,
    val isDefault: Boolean, val memberId: String?, val pos: Int,
)

@Entity(tableName = "items")
data class ItemRow(
    @PrimaryKey val id: String, val sectionId: String, val name: String, val type: String,
    val optionsJson: String, val sickIndicator: Boolean, val isDefault: Boolean,
    val goalJson: String?, val memberId: String?, val pos: Int,
)

@Entity(tableName = "entries", primaryKeys = ["memberId", "date", "itemId"], indices = [Index("date")])
data class EntryRow(val memberId: String, val date: String, val itemId: String, val valueJson: String, val pos: Int)

@Entity(tableName = "meta")
data class MetaRow(@PrimaryKey val key: String, @ColumnInfo val value: String?)

@Dao
interface FamilyDao {
    @Query("SELECT * FROM members ORDER BY pos") fun members(): List<MemberRow>
    @Query("SELECT * FROM sections ORDER BY pos") fun sections(): List<SectionRow>
    @Query("SELECT * FROM items ORDER BY pos") fun items(): List<ItemRow>
    @Query("SELECT * FROM entries ORDER BY pos") fun entries(): List<EntryRow>
    @Query("SELECT * FROM meta WHERE `key` = :key") fun meta(key: String): MetaRow?

    @Insert fun insertMembers(r: List<MemberRow>)
    @Insert fun insertSections(r: List<SectionRow>)
    @Insert fun insertItems(r: List<ItemRow>)
    @Insert fun insertEntries(r: List<EntryRow>)
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE) fun putMeta(r: MetaRow)

    // ---------- تعديلات صغيرة (تسجيل اليوم والأفراد) ----------
    @Query("SELECT * FROM entries WHERE memberId = :memberId AND date = :date AND itemId = :itemId")
    fun entry(memberId: String, date: String, itemId: String): EntryRow?
    @Query("SELECT COALESCE(MAX(pos), -1) + 1 FROM entries") fun nextEntryPos(): Int
    @Query("UPDATE entries SET valueJson = :valueJson WHERE memberId = :memberId AND date = :date AND itemId = :itemId")
    fun updateEntry(memberId: String, date: String, itemId: String, valueJson: String): Int
    @Query("DELETE FROM entries WHERE memberId = :memberId AND date = :date AND itemId = :itemId")
    fun deleteEntry(memberId: String, date: String, itemId: String): Int
    @Query("SELECT COUNT(*) FROM entries WHERE memberId = :memberId") fun countEntriesOf(memberId: String): Int
    @Query("DELETE FROM entries WHERE memberId = :memberId") fun deleteEntriesOf(memberId: String)

    @Query("SELECT * FROM members WHERE id = :id") fun member(id: String): MemberRow?
    @Query("SELECT COALESCE(MAX(pos), -1) + 1 FROM members") fun nextMemberPos(): Int
    @Query("UPDATE members SET name = :name WHERE id = :id") fun renameMember(id: String, name: String): Int
    @Query("DELETE FROM members WHERE id = :id") fun deleteMember(id: String): Int
    @Query("UPDATE sections SET memberId = NULL WHERE memberId = :memberId") fun releaseSections(memberId: String)
    @Query("UPDATE items SET memberId = NULL WHERE memberId = :memberId") fun releaseItems(memberId: String)

    @Query("SELECT * FROM items WHERE id = :id") fun item(id: String): ItemRow?
    @Query("UPDATE items SET optionsJson = :optionsJson WHERE id = :id") fun setOptions(id: String, optionsJson: String): Int

    @Query("DELETE FROM members") fun clearMembers()
    @Query("DELETE FROM sections") fun clearSections()
    @Query("DELETE FROM items") fun clearItems()
    @Query("DELETE FROM entries") fun clearEntries()

    /** يكتب كل البيانات مرة وحدة: لو فشل أي جزء، ولا شي يتغيّر (Transaction). */
    @Transaction
    fun replaceAll(m: List<MemberRow>, s: List<SectionRow>, i: List<ItemRow>, e: List<EntryRow>, current: String?) {
        clearEntries(); clearItems(); clearSections(); clearMembers()
        insertMembers(m); insertSections(s); insertItems(i); insertEntries(e)
        putMeta(MetaRow("currentMemberId", current))
        putMeta(MetaRow("initialized", "1"))
    }
}

@Database(
    entities = [MemberRow::class, SectionRow::class, ItemRow::class, EntryRow::class, MetaRow::class],
    version = 1,
    exportSchema = true,
)
abstract class FamilyDb : RoomDatabase() {
    abstract fun dao(): FamilyDao

    companion object {
        const val MINE = "family.db"

        /**
         * يفتح القاعدة. **ما نستخدم fallbackToDestructiveMigration أبدًا** (يمسح البيانات)، وأي تغيير في الجداول يحتاج Migration.
         * ولو الملف تالف: أندرويد كان يمسحه ويبدأ فاضي. هنا ننسخه على جنب (files/broken) ونرمي خطأ، والتطبيق يوقف الحفظ.
         */
        fun open(context: Context, name: String = MINE): FamilyDb =
            Room.databaseBuilder(context.applicationContext, FamilyDb::class.java, name)
                .openHelperFactory(SafeOpenHelperFactory(File(context.filesDir, "broken")))
                .addCallback(object : Callback() {
                    // كل حفظ يوصل للقرص قبل ما نقول «تم الحفظ»، حتى لو انطفى الجوال بعده
                    override fun onOpen(db: SupportSQLiteDatabase) { db.query("PRAGMA synchronous = FULL").close() }
                })
                .build()
    }
}

/** نفس المصنع العادي، بس لو القاعدة تالفة ما ينمسح ملفها. */
class SafeOpenHelperFactory(private val brokenDir: File) : SupportSQLiteOpenHelper.Factory {
    private val inner = FrameworkSQLiteOpenHelperFactory()

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val cb = configuration.callback
        val safe = object : SupportSQLiteOpenHelper.Callback(cb.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = cb.onConfigure(db)
            override fun onCreate(db: SupportSQLiteDatabase) = cb.onCreate(db)
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = cb.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = cb.onDowngrade(db, oldVersion, newVersion)
            override fun onOpen(db: SupportSQLiteDatabase) = cb.onOpen(db)
            override fun onCorruption(db: SupportSQLiteDatabase) {
                // لا نستدعي cb.onCorruption: هو اللي يمسح الملف
                Log.e("FamilyDb", "قاعدة البيانات تالفة: نحفظ نسخة على جنب وما نمسحها")
                db.path?.let { keepAside(File(it), brokenDir) }
                throw CorruptDatabase()
            }
        }
        val conf = SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
            .name(configuration.name)
            .callback(safe)
            .noBackupDirectory(configuration.useNoBackupDirectory)
            .allowDataLossOnRecovery(false)
            .build()
        return inner.create(conf)
    }

    companion object {
        /** ينسخ ملف القاعدة وملفاتها المرافقة (wal و shm) لمجلد broken بوقت النسخ. ما يمسح الأصل. */
        fun keepAside(db: File, brokenDir: File) {
            try {
                brokenDir.mkdirs()
                val stamp = System.currentTimeMillis()
                for (suffix in listOf("", "-wal", "-shm", "-journal")) {
                    val f = File(db.path + suffix)
                    if (f.exists()) f.copyTo(File(brokenDir, "${db.name}$suffix.$stamp"), overwrite = false)
                }
            } catch (e: Exception) {
                Log.e("FamilyDb", "تعذّر نسخ القاعدة التالفة", e)
            }
        }
    }
}

class CorruptDatabase : RuntimeException("corrupt-database")
