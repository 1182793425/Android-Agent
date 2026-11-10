package com.agentlab.bex.layer07_storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.agentlab.bex.layer06_common.model.RecordRepository
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 记忆、任务和通知采用分命名空间的SQLite事务，内容使用Keystore加密。 */
class AgentRecordStorage(context: Context) :
    SQLiteOpenHelper(context, "bex_agent_records.db", null, 1), RecordRepository {
    private val updates =
        kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val changes: kotlinx.coroutines.flow.Flow<String>
        get() = updates

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE records(space TEXT NOT NULL,id TEXT NOT NULL,value TEXT NOT NULL,PRIMARY KEY(space,id))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey("bex_agent_records", null) as? SecretKey)
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                .apply {
                    init(
                        KeyGenParameterSpec.Builder(
                                "bex_agent_records",
                                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                            )
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build()
                    )
                }
                .generateKey()
    }

    private fun encrypt(text: String): String {
        require(text.length <= 200_000)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(text: String): String {
        val bytes = Base64.decode(text, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return c.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8)
    }

    override suspend fun get(namespace: String, id: String): String? =
        withContext(Dispatchers.IO) {
            readableDatabase
                .query(
                    "records",
                    arrayOf("value"),
                    "space=? AND id=?",
                    arrayOf(namespace, id),
                    null,
                    null,
                    null,
                    "1",
                )
                .use { if (it.moveToFirst()) decrypt(it.getString(0)) else null }
        }

    override suspend fun page(namespace: String, limit: Int, offset: Int): Map<String, String> = withContext(Dispatchers.IO) {
        require(limit in 1..1000 && offset >= 0)
        buildMap { readableDatabase.query("records", arrayOf("id", "value"), "space=?", arrayOf(namespace), null, null, "rowid DESC", offset.toString() + "," + limit).use { cursor -> while(cursor.moveToNext()) put(cursor.getString(0), decrypt(cursor.getString(1))) } }
    }
    override suspend fun list(namespace: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            buildMap {
                readableDatabase
                    .query(
                        "records",
                        arrayOf("id", "value"),
                        "space=?",
                        arrayOf(namespace),
                        null,
                        null,
                        "id",
                        "1000",
                    )
                    .use { while (it.moveToNext()) put(it.getString(0), decrypt(it.getString(1))) }
            }
        }

    override suspend fun put(namespace: String, id: String, value: String) =
        withContext(Dispatchers.IO) {
            require(namespace.length in 1..160 && id.length in 1..8192)
            val encoded = encrypt(value)
            val db = writableDatabase
            db.beginTransaction()
            try {
                val exists =
                    db.query(
                            "records",
                            arrayOf("id"),
                            "space=? AND id=?",
                            arrayOf(namespace, id),
                            null,
                            null,
                            null,
                            "1",
                        )
                        .use { it.moveToFirst() }
                if (!exists) {
                    val count =
                        db.rawQuery(
                                "SELECT COUNT(*) FROM records WHERE space=?",
                                arrayOf(namespace),
                            )
                            .use {
                                it.moveToFirst()
                                it.getLong(0)
                            }
                    require(count < 1000) { "RECORD_CAPACITY_REACHED: 请删除不再需要的记录后重试" }
                }
                check(
                    db.insertWithOnConflict(
                        "records",
                        null,
                        ContentValues().apply {
                            put("space", namespace)
                            put("id", id)
                            put("value", encoded)
                        },
                        SQLiteDatabase.CONFLICT_REPLACE,
                    ) != -1L
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updates.tryEmit(namespace)
            Unit
        }

    override suspend fun delete(namespace: String, id: String) =
        withContext(Dispatchers.IO) {
            writableDatabase.delete("records", "space=? AND id=?", arrayOf(namespace, id))
            updates.tryEmit(namespace)
            Unit
        }

    override suspend fun compareAndSet(
        namespace: String,
        id: String,
        expected: String,
        replacement: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val old =
                    db.query(
                            "records",
                            arrayOf("value"),
                            "space=? AND id=?",
                            arrayOf(namespace, id),
                            null,
                            null,
                            null,
                        )
                        .use { if (it.moveToFirst()) decrypt(it.getString(0)) else null }
                if (old != expected) false
                else {
                    check(
                        db.update(
                            "records",
                            ContentValues().apply { put("value", encrypt(replacement)) },
                            "space=? AND id=?",
                            arrayOf(namespace, id),
                        ) == 1
                    )
                    db.setTransactionSuccessful()
                    updates.tryEmit(namespace)
                    true
                }
            } finally {
                db.endTransaction()
            }
        }
}
