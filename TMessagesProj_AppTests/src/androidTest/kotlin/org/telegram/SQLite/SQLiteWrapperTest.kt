package org.telegram.SQLite

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.telegram.tgnet.NativeByteBuffer
import java.io.File
import java.io.RandomAccessFile

/**
 * Behaviour of the bundled SQLite as seen through the JNI wrapper. The expected values are
 * the ones SQLite 3.39.3 produced, so an engine update that changes them shows up here.
 * Run by the developer.
 */
class SQLiteWrapperTest {

    private lateinit var dir: File
    private val opened = ArrayList<SQLiteDatabase>()

    @Before
    fun setUp() {
        dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "sqlite_wrapper_test")
        dir.deleteRecursively()
        dir.mkdirs()
    }

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun open(name: String): SQLiteDatabase = SQLiteDatabase(File(dir, name).path).also { opened.add(it) }

    /** The pragmas MessagesStorage sets on cache4.db. */
    private fun openLikeMessagesStorage(name: String): SQLiteDatabase = open(name).apply {
        executeFast("PRAGMA secure_delete = ON").stepThis().dispose()
        executeFast("PRAGMA temp_store = MEMORY").stepThis().dispose()
        executeFast("PRAGMA journal_mode = WAL").stepThis().dispose()
        executeFast("PRAGMA journal_size_limit = 10485760").stepThis().dispose()
    }

    private fun SQLiteDatabase.string(sql: String, vararg args: Any?): String? {
        val cursor = queryFinalized(sql, *args)
        try {
            assertTrue(sql, cursor.next())
            return cursor.stringValue(0)
        } finally {
            cursor.dispose()
        }
    }

    private fun SQLiteDatabase.long(sql: String, vararg args: Any?): Long {
        val cursor = queryFinalized(sql, *args)
        try {
            assertTrue(sql, cursor.next())
            return cursor.longValue(0)
        } finally {
            cursor.dispose()
        }
    }

    private fun SQLiteDatabase.exec(sql: String) = executeFast(sql).stepThis().dispose()

    private fun errorOf(block: () -> Unit): String {
        try {
            block()
        } catch (e: SQLiteException) {
            return e.message ?: ""
        }
        fail("no SQLiteException")
        return ""
    }

    @Test
    fun engineVersion() {
        val db = open("v.db")
        assertEquals("3.54.1", db.string("SELECT sqlite_version()"))
        assertEquals(1L, db.long("SELECT sqlite_compileoption_used('THREADSAFE=1')"))
        assertEquals(0L, db.long("SELECT sqlite_compileoption_used('ENABLE_FTS5')"))
    }

    @Test
    fun messagesStoragePragmas() {
        val db = openLikeMessagesStorage("pragmas.db")
        assertEquals("wal", db.string("PRAGMA journal_mode"))
        assertEquals(1L, db.long("PRAGMA secure_delete"))
        assertEquals(2L, db.long("PRAGMA temp_store"))
        assertEquals(10485760L, db.long("PRAGMA journal_size_limit"))
        assertEquals(2L, db.long("PRAGMA synchronous"))
        assertEquals(-2000L, db.long("PRAGMA cache_size"))
        assertEquals(4096L, db.long("PRAGMA page_size"))
        assertEquals(1000L, db.long("PRAGMA wal_autocheckpoint"))
        assertEquals(0L, db.long("PRAGMA foreign_keys"))
        assertEquals(0L, db.long("PRAGMA recursive_triggers"))
        assertEquals(0L, db.long("PRAGMA busy_timeout"))
        db.exec("PRAGMA user_version = 182")
        assertEquals(182, db.executeInt("PRAGMA user_version"))
    }

    @Test
    fun bindAndReadEveryType() {
        val db = openLikeMessagesStorage("types.db")
        db.exec("CREATE TABLE t(id INTEGER PRIMARY KEY, i INTEGER, l INTEGER, d REAL, s TEXT, b BLOB, n)")
        val blob = ByteArray(70000) { (it * 31 + 7).toByte() }
        val data = NativeByteBuffer(blob.size)
        data.writeBytes(blob)
        val state = db.executeFast("INSERT INTO t VALUES(?, ?, ?, ?, ?, ?, ?)")
        state.requery()
        state.bindInteger(1, 1)
        state.bindInteger(2, Int.MIN_VALUE)
        state.bindLong(3, Long.MAX_VALUE)
        state.bindDouble(4, 0.1 + 0.2)
        state.bindString(5, "Привет, 👋 \u0000 hidden")
        state.bindByteBuffer(6, data)
        state.bindNull(7)
        state.step()
        state.dispose()
        data.reuse()

        val cursor = db.queryFinalized("SELECT i, l, d, s, b, n, typeof(d), length(s) FROM t WHERE id = ?", 1)
        assertTrue(cursor.next())
        assertEquals(8, cursor.columnCount)
        assertEquals(SQLiteCursor.FIELD_TYPE_INT, cursor.getTypeOf(0))
        assertEquals(SQLiteCursor.FIELD_TYPE_FLOAT, cursor.getTypeOf(2))
        assertEquals(SQLiteCursor.FIELD_TYPE_STRING, cursor.getTypeOf(3))
        assertEquals(SQLiteCursor.FIELD_TYPE_BYTEARRAY, cursor.getTypeOf(4))
        assertEquals(SQLiteCursor.FIELD_TYPE_NULL, cursor.getTypeOf(5))
        assertEquals(Int.MIN_VALUE, cursor.intValue(0))
        assertEquals(Long.MAX_VALUE, cursor.longValue(1))
        assertEquals(0.1 + 0.2, cursor.doubleValue(2), 0.0)
        // GetStringUTFChars hands SQLite modified UTF-8, which stops at nothing; the
        // text ends at the encoded NUL only for the reader.
        assertEquals("Привет, 👋 ", cursor.stringValue(3).substringBefore('\u0000'))
        assertArrayEquals(blob, cursor.byteArrayValue(4))
        val buffer = cursor.byteBufferValue(4)
        assertNotNull(buffer)
        assertEquals(blob.size, buffer.limit())
        val copy = ByteArray(blob.size)
        buffer.readBytes(copy, true)
        assertArrayEquals(blob, copy)
        buffer.reuse()
        assertTrue(cursor.isNull(5))
        assertEquals(0, cursor.intValue(5))
        assertEquals(0L, cursor.longValue(5))
        assertEquals(0.0, cursor.doubleValue(5), 0.0)
        assertNull(cursor.stringValue(5))
        assertNull(cursor.byteArrayValue(5))
        assertNull(cursor.byteBufferValue(5))
        assertEquals("real", cursor.stringValue(6))
        assertFalse(cursor.next())
        cursor.dispose()
    }

    @Test
    fun realToTextKeepsFifteenDigits() {
        val db = open("float.db")
        assertEquals("0.333333333333333", db.string("SELECT CAST(? AS TEXT)", 1.0 / 3))
        assertEquals("0.3", db.string("SELECT CAST(? AS TEXT)", 0.1 + 0.2))
        assertEquals("1.0e+15", db.string("SELECT CAST(? AS TEXT)", 1e15))
        assertEquals("1.23456789012346e+17", db.string("SELECT ? || ''", 123456789012345678.0))
        assertEquals("4.35", db.string("SELECT printf('%s', ?)", 4.35))
        // stringValue() of a REAL column converts it too
        db.exec("CREATE TABLE r(v REAL)")
        db.executeFast("INSERT INTO r VALUES(?)").apply { bindDouble(1, 2.0 / 3); step(); dispose() }
        assertEquals("0.666666666666667", db.string("SELECT v FROM r"))
    }

    @Test
    fun likeNoCaseAndAffinity() {
        val db = open("text.db")
        db.exec("CREATE TABLE s(v TEXT)")
        for (v in listOf("Привет", "привет", "abc", "ABC", "a%c", "ёлка")) {
            db.executeFast("INSERT INTO s VALUES(?)").apply { bindString(1, v); step(); dispose() }
        }
        // LIKE folds ASCII only, as before
        assertEquals(2L, db.long("SELECT count(*) FROM s WHERE v LIKE ?", "abc"))
        assertEquals(1L, db.long("SELECT count(*) FROM s WHERE v LIKE ?", "привет"))
        assertEquals(2L, db.long("SELECT count(*) FROM s WHERE v LIKE '%' || ? || '%'", "ив"))
        assertEquals(1L, db.long("SELECT count(*) FROM s WHERE v LIKE 'a!%c' ESCAPE '!'"))
        assertEquals("a%c,ABC,abc,Привет,привет,ёлка", db.string("SELECT group_concat(v) FROM (SELECT v FROM s ORDER BY v COLLATE NOCASE, v)"))
        assertEquals("abc", db.string("SELECT lower('ABC')"))
        assertEquals("ПРИВЕТ", db.string("SELECT upper('ПРИВЕТ')"))
        assertEquals(0L, db.long("SELECT '12' = 12"))
        assertEquals(12L, db.long("SELECT CAST('12abc' AS INTEGER)"))
    }

    @Test
    fun errorMessages() {
        val db = open("errors.db")
        db.exec("CREATE TABLE u(a INTEGER PRIMARY KEY, b TEXT UNIQUE NOT NULL)")
        db.exec("INSERT INTO u VALUES(1, 'x')")
        assertEquals("UNIQUE constraint failed: u.b", errorOf { db.exec("INSERT INTO u VALUES(2, 'x')") })
        assertEquals("UNIQUE constraint failed: u.a", errorOf { db.exec("INSERT INTO u VALUES(1, 'y')") })
        assertEquals("NOT NULL constraint failed: u.b", errorOf { db.exec("INSERT INTO u VALUES(3, NULL)") })
        assertEquals("datatype mismatch", errorOf { db.exec("INSERT INTO u VALUES('a', 'z')") })
        assertEquals("no such table: nosuch", errorOf { db.executeFast("SELECT * FROM nosuch") })
        assertEquals("no such column: c", errorOf { db.executeFast("SELECT c FROM u") })
        assertEquals("near \"SELEC\": syntax error", errorOf { db.executeFast("SELEC 1") })
        assertEquals("table u already exists", errorOf { db.executeFast("CREATE TABLE u(x)") })
        assertEquals("duplicate column name: b", errorOf { db.exec("ALTER TABLE u ADD COLUMN b INTEGER") })
        assertEquals("table u has 2 columns but 1 values were supplied", errorOf { db.executeFast("INSERT INTO u VALUES(1)") })
        // INSERT OR REPLACE / OR IGNORE keep working
        db.exec("INSERT OR REPLACE INTO u VALUES(1, 'x2')")
        db.exec("INSERT OR IGNORE INTO u VALUES(1, 'x3')")
        assertEquals("x2", db.string("SELECT b FROM u WHERE a = 1"))
    }

    @Test
    fun doubleQuotedLiteralsStillAccepted() {
        // DatabaseMigrationHelper attaches the old database with a double-quoted path.
        val db = open("main.db")
        val target = File(dir, "attached.db")
        db.exec("ATTACH DATABASE \"${target.path}\" AS old;")
        db.exec("CREATE TABLE old.t(x)")
        db.exec("INSERT INTO old.t VALUES(\"literal\")")
        assertEquals("literal", db.string("SELECT x FROM old.t"))
        db.exec("DETACH DATABASE old;")
        assertTrue(target.exists())
    }

    @Test
    fun transactionsAndVacuum() {
        val db = openLikeMessagesStorage("tx.db")
        db.exec("CREATE TABLE m(uid INTEGER, mid INTEGER, data BLOB, PRIMARY KEY(uid, mid))")
        db.beginTransaction()
        val state = db.executeFast("INSERT INTO m VALUES(?, ?, randomblob(?))")
        for (i in 0 until 5000) {
            state.requery()
            state.bindLong(1, (i % 17).toLong())
            state.bindInteger(2, i)
            state.bindInteger(3, 100 + i % 900)
            state.step()
        }
        state.dispose()
        db.commitTransaction()
        db.exec("DELETE FROM m WHERE mid % 3 = 0")
        assertEquals(3333L, db.long("SELECT count(*) FROM m"))
        db.exec("PRAGMA journal_size_limit = 0")
        db.exec("VACUUM")
        db.exec("PRAGMA journal_size_limit = -1")
        assertEquals("ok", db.string("PRAGMA integrity_check"))
        assertEquals("wal", db.string("PRAGMA journal_mode"))
    }

    @Test
    fun fileTempStorageUsesTheTempDirectory() {
        // temp_store = FILE forces SQLite's own temp files (O_TMPFILE on newer engines)
        // under the directory the wrapper sets: big sorts and VACUUM must still work.
        val db = open("temp.db")
        db.exec("PRAGMA temp_store = FILE")
        db.exec("PRAGMA cache_size = 10")
        db.exec("CREATE TABLE big(k INTEGER, v BLOB)")
        db.beginTransaction()
        db.exec("WITH RECURSIVE c(x) AS (SELECT 1 UNION ALL SELECT x + 1 FROM c WHERE x < 20000) INSERT INTO big SELECT (x * 7919) % 20000, randomblob(200) FROM c")
        db.commitTransaction()
        assertEquals(20000L, db.long("SELECT count(*) FROM (SELECT k, v FROM big ORDER BY v)"))
        assertEquals(20000L, db.long("SELECT count(DISTINCT v) FROM big"))
        db.exec("VACUUM")
        assertEquals("ok", db.string("PRAGMA integrity_check"))
    }

    @Test
    fun corruptionIsReportedAsMalformed() {
        val path = File(dir, "corrupt.db")
        val db = SQLiteDatabase(path.path)
        db.exec("CREATE TABLE m(uid INTEGER, mid INTEGER, data BLOB, PRIMARY KEY(uid, mid))")
        db.beginTransaction()
        db.exec("WITH RECURSIVE c(x) AS (SELECT 1 UNION ALL SELECT x + 1 FROM c WHERE x < 3000) INSERT INTO m SELECT x % 7, x, randomblob(300) FROM c")
        db.commitTransaction()
        db.close()
        RandomAccessFile(path, "rw").use { file ->
            for (page in 2 until 40) {
                file.seek(page * 4096L + 8)
                file.write(ByteArray(64) { 0xA5.toByte() })
            }
        }
        val broken = open("corrupt.db")
        val message = errorOf {
            val cursor = broken.queryFinalized("SELECT sum(length(data)) FROM m")
            try {
                while (cursor.next()) {
                }
            } finally {
                cursor.dispose()
            }
        }
        // MessagesStorage and FileLog look for this text to reset a broken database.
        assertTrue(message, message.contains("malformed"))
    }

    @Test
    fun busyStepAndReopen() {
        val path = File(dir, "shared.db").path
        val a = openLikeMessagesStorage("shared.db")
        a.exec("CREATE TABLE t(x)")
        a.exec("INSERT INTO t VALUES(1)")
        val b = SQLiteDatabase(path).also { opened.add(it) }
        a.beginTransaction()
        a.exec("INSERT INTO t VALUES(2)")
        // a reader still sees the committed state while the writer holds its transaction
        assertEquals(1L, b.long("SELECT count(*) FROM t"))
        val write = b.executeFast("INSERT INTO t VALUES(3)")
        assertEquals(-1, write.step())
        write.dispose()
        a.commitTransaction()
        assertEquals(2L, b.long("SELECT count(*) FROM t"))
    }
}
