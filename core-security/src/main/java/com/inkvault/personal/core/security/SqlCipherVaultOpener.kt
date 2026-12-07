package com.inkvault.personal.core.security

import android.content.Context
import androidx.sqlite.db.SupportSQLiteOpenHelper
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

object SqlCipherVaultOpener {
  private val SQLITE_PLAINTEXT_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
  private val SAFE_PASSPHRASE_REGEX = Regex("^[A-Za-z0-9_]+$")

  @Volatile private var nativeLoaded: Boolean? = null

  fun ensureNativeLoaded(): Boolean {
    nativeLoaded?.let { return it }
    val loaded =
      runCatching {
          System.loadLibrary("sqlcipher")
          true
        }
        .getOrDefault(false)
    nativeLoaded = loaded
    return loaded
  }

  fun isPlaintextSqliteFile(file: File): Boolean {
    if (!file.exists() || !file.isFile || file.length() < SQLITE_PLAINTEXT_HEADER.size) {
      return false
    }
    return runCatching {
        FileInputStream(file).use { input ->
          val header = ByteArray(SQLITE_PLAINTEXT_HEADER.size)
          val count = input.read(header)
          count == SQLITE_PLAINTEXT_HEADER.size && header.contentEquals(SQLITE_PLAINTEXT_HEADER)
        }
      }
      .getOrDefault(false)
  }

  fun isDatabaseEncryptedOnDisk(context: Context, dbName: String): Boolean {
    val dbFile = context.getDatabasePath(dbName)
    if (!dbFile.exists()) return ensureNativeLoaded()
    return !isPlaintextSqliteFile(dbFile)
  }

  /**
   * Loads SQLCipher native libraries, migrates any existing pre-Phase-10 plaintext SQLite DB
   * via `sqlcipher_export` (and securely wipes the old plaintext file), and returns a configured
   * [SupportOpenHelperFactory] for Room.
   */
  fun prepareOpenHelperFactory(
    context: Context,
    dbName: String,
    passphraseBytes: ByteArray,
  ): SupportSQLiteOpenHelper.Factory? {
    if (!ensureNativeLoaded()) return null

    val dbFile = context.getDatabasePath(dbName)
    if (dbFile.exists() && isPlaintextSqliteFile(dbFile)) {
      migratePlaintextToSqlCipher(context, dbFile, passphraseBytes)
    }

    return SupportOpenHelperFactory(passphraseBytes.copyOf(), null, false)
  }

  private fun migratePlaintextToSqlCipher(
    context: Context,
    plaintextDbFile: File,
    passphraseBytes: ByteArray,
  ) {
    if (plaintextDbFile.length() == 0L) return
    val passphraseString = passphraseBytes.toString(Charsets.UTF_8)
    require(SAFE_PASSPHRASE_REGEX.matches(passphraseString)) {
      "Passphrase must use safe hex/identifier characters for SQLCipher export."
    }
    val parentDir = (plaintextDbFile.parentFile ?: context.cacheDir).apply { mkdirs() }
    val migratedTemp = File(parentDir, ".sqlcipher_mig_${UUID.randomUUID()}.db")
    if (!migratedTemp.exists()) {
      migratedTemp.createNewFile()
    }

    var plainDb: SQLiteDatabase? = null
    var verifyDb: SQLiteDatabase? = null
    try {
      plainDb =
        SQLiteDatabase.openDatabase(
          plaintextDbFile.absolutePath,
          ByteArray(0),
          null,
          SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY,
          null,
          null,
        )
      // Checkpoint any WAL contents before exporting so zero committed rows are missed.
      runCatching {
        plainDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE);", null).use { it.moveToFirst() }
        plainDb.rawQuery("PRAGMA journal_mode=DELETE;", null).use { it.moveToFirst() }
      }
      // Drop derived FTS virtual table before sqlcipher_export so shadow tables do not conflict;
      // InkVaultDatabase.onOpen automatically recreates and rebuilds chapters_fts on first open.
      runCatching { plainDb.execSQL("DROP TABLE IF EXISTS `chapters_fts`;") }
      val userVersion =
        plainDb.rawQuery("PRAGMA user_version;", null).use { cursor ->
          if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
      plainDb.execSQL(
        "ATTACH DATABASE '${migratedTemp.absolutePath.replace("'", "''")}' AS encrypted KEY '$passphraseString';"
      )
      plainDb.rawQuery("SELECT sqlcipher_export('encrypted');", null).use { cursor ->
        check(cursor.moveToFirst()) { "Failed exporting plaintext database into SQLCipher vault." }
      }
      if (userVersion > 0) {
        plainDb.execSQL("PRAGMA encrypted.user_version = $userVersion;")
      }
      plainDb.execSQL("DETACH DATABASE encrypted;")
      plainDb.close()
      plainDb = null

      // Verify the newly encrypted DB opens cleanly with the DEK before replacing original.
      verifyDb =
        SQLiteDatabase.openDatabase(
          migratedTemp.absolutePath,
          passphraseBytes,
          null,
          SQLiteDatabase.OPEN_READONLY,
          null,
          null,
        )
      verifyDb.rawQuery("SELECT count(*) FROM sqlite_master;", null).use { cursor ->
        check(cursor.moveToFirst()) { "Failed verifying migrated SQLCipher database." }
      }
      verifyDb.close()
      verifyDb = null

      check(!isPlaintextSqliteFile(migratedTemp)) {
        "Migrated database unexpectedly retains plaintext SQLite header."
      }

      val wal = File(plaintextDbFile.absolutePath + "-wal")
      val shm = File(plaintextDbFile.absolutePath + "-shm")
      val journal = File(plaintextDbFile.absolutePath + "-journal")
      SecureFileWiper.wipeFile(wal)
      SecureFileWiper.wipeFile(shm)
      SecureFileWiper.wipeFile(journal)
      SecureFileWiper.wipeFile(plaintextDbFile)

      if (!migratedTemp.renameTo(plaintextDbFile)) {
        migratedTemp.copyTo(plaintextDbFile, overwrite = true)
        SecureFileWiper.wipeFile(migratedTemp)
      }
    } catch (t: Throwable) {
      runCatching { plainDb?.close() }
      runCatching { verifyDb?.close() }
      SecureFileWiper.wipeFile(migratedTemp)
      throw t
    }
  }
}
