package org.fossify.messages.databases

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.interfaces.inMemoryMessagesDatabase
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Room's MigrationTestHelper reads schemas from test assets, which AGP does not merge for
 * Robolectric tests. Instead, a database is created from a schema JSON and opened with Room,
 * which runs the migrations and then validates every table and index against the entities.
 */
@RunWith(AndroidJUnit4::class)
class MessagesDatabaseMigrationTest {
    companion object {
        private const val TEST_DB = "migration-test.db"
        private const val SCHEMA_NAME = "org.fossify.messages.databases.MessagesDatabase"

        // Exported by Room and committed.
        private const val EXPORTED_SCHEMAS = "schemas/$SCHEMA_NAME"
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var currentVersion = 0
    private lateinit var currentIdentityHash: String
    private val openDatabases = mutableListOf<MessagesDatabase>()

    @Before
    fun setUp() {
        val db = inMemoryMessagesDatabase()
        val sqlite = db.openHelper.readableDatabase
        currentVersion = sqlite.version
        currentIdentityHash = sqlite.query("SELECT identity_hash FROM room_master_table").use {
            it.moveToFirst()
            it.getString(0)
        }
        db.close()
    }

    @After
    fun tearDown() {
        openDatabases.forEach { it.close() }
        context.databaseList().forEach { context.deleteDatabase(it) }
    }

    @Test
    fun `schema for the current database version is exported to app schemas`() {
        // KSP writes this file before tests run, so this guards the export setup. Whether the
        // file is committed has to be checked by CI (e.g. git status on app/schemas after building).
        val schema = File("$EXPORTED_SCHEMAS/$currentVersion.json")
        assertTrue("Missing ${schema.absolutePath}; Room schema export is not configured", schema.isFile)

        val database = JSONObject(schema.readText()).getJSONObject("database")
        assertEquals(currentVersion, database.getInt("version"))
        assertEquals(currentIdentityHash, database.getString("identityHash"))
    }

    @Test
    fun `every version up to the current one has a migration`() {
        // A gap would make Room throw when opening an older database on upgrade.
        val steps = MessagesDatabase.ALL_MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals((1 until currentVersion).map { it to it + 1 }, steps)
    }

    @Test
    fun `every schema version migrates to the current schema`() {
        for (version in 1 until currentVersion) {
            val name = "migration-test-$version.db"
            createDatabase(name, version).close()
            val db = openWithRoom(name)
            assertEquals("from version $version", currentVersion, db.openHelper.readableDatabase.version)
        }
    }

    @Test
    fun `opening a version 1 database keeps all user data`() {
        // A no-op until version 2 exists. When adding a migration, copy this test for the version
        // being migrated from and give it an insertUserData that matches that version's columns.
        createDatabase(TEST_DB, 1).use { insertUserData(it) }

        assertUserData(openWithRoom(TEST_DB))
    }

    private fun schemaFile(version: Int): File {
        return File("$EXPORTED_SCHEMAS/$version.json").takeIf { it.isFile }
            ?: error("No schema JSON for version $version")
    }

    /** Creates a database the way Room would have at [version], including its identity hash. */
    private fun createDatabase(name: String, version: Int): SQLiteDatabase {
        val database = JSONObject(schemaFile(version).readText()).getJSONObject("database")
        assertEquals(version, database.getInt("version"))

        val statements = mutableListOf<String>()
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            statements += entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                statements += indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
            }
        }
        val setupQueries = database.getJSONArray("setupQueries")
        for (i in 0 until setupQueries.length()) {
            statements += setupQueries.getString(i)
        }

        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        return SQLiteDatabase.openOrCreateDatabase(file, null).apply {
            statements.forEach { execSQL(it) }
            this.version = version
        }
    }

    private fun openWithRoom(name: String): MessagesDatabase {
        // Same migrations as production, so a missing or broken one fails here.
        val db = Room.databaseBuilder(context, MessagesDatabase::class.java, name)
            .addMigrations(*MessagesDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        openDatabases += db
        db.openHelper.writableDatabase
        return db
    }

    private fun insertUserData(db: SQLiteDatabase) {
        db.execSQL(
            "INSERT INTO conversations (thread_id, snippet, date, read, title, photo_uri, is_group_conversation, " +
                "phone_number, is_scheduled, uses_custom_title, archived, unread_count) " +
                "VALUES (5, 'stored snippet', 100, 0, 'Custom', '', 0, '+15550005', 0, 1, 1, 3)"
        )
        db.execSQL(
            "INSERT INTO messages (id, body, type, status, participants, date, read, thread_id, is_mms, attachment, " +
                "sender_phone_number, sender_name, sender_photo_uri, subscription_id, is_scheduled) " +
                "VALUES (42, 'recycled body', 1, -1, '[]', 90, 1, 5, 0, 'null', '+15550005', 'Ann', '', 0, 0)"
        )
        db.execSQL("INSERT INTO recycle_bin_messages (id, is_mms, deleted_ts) VALUES (42, 0, 1234)")
        db.execSQL("INSERT INTO drafts (thread_id, body, date) VALUES (5, 'unsent', 777)")
    }

    private fun assertUserData(db: MessagesDatabase) {
        val conversation = db.ConversationsDao().getAllArchived().single()
        assertEquals(5L, conversation.threadId)
        assertEquals("Custom", conversation.title)
        assertTrue(conversation.usesCustomTitle)
        assertEquals(3, conversation.unreadCount)
        assertEquals("stored snippet", conversation.snippet)

        val recycled = db.MessagesDao().getAllRecycleBinMessages().single()
        assertEquals(42L, recycled.id)
        assertEquals(listOf(recycled), db.MessagesDao().getOldRecycleBinMessages(timestamp = 1235))
        assertEquals("recycled body", db.ConversationsDao().getAllWithMessagesInRecycleBin().single().snippet)

        assertEquals("unsent", db.DraftsDao().getDraftById(5)?.body)
    }
}
