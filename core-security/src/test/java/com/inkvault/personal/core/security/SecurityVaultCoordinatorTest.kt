package com.inkvault.personal.core.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.inkvault.personal.core.common.model.AutoLockTimeout
import com.inkvault.personal.core.common.model.PinSetupResult
import com.inkvault.personal.core.common.model.PinVerifyResult
import com.inkvault.personal.core.common.result.AppResult
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityVaultCoordinatorTest {

  private lateinit var context: Context
  private lateinit var fakeClock: AtomicLong

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "inkvault_vault").deleteRecursively()
    fakeClock = AtomicLong(1_700_000_000_000L)
  }

  private fun newCoordinator(
    clock: () -> Long = { fakeClock.get() },
  ): SecurityVaultCoordinator =
    SecurityVaultCoordinator(
      context = context,
      clock = clock,
    )

  @Test
  fun `vault keystore persists wrapped database passphrase across coordinator reloads`() {
    val keysDir = File(context.filesDir, "inkvault_vault/keys").apply { mkdirs() }
    val wrapper = JvmFallbackMasterKeyWrapper(File(keysDir, "fallback_kek.bin"))
    val store1 = VaultKeyStore(keysDir, wrapper)
    val dbKey1 = store1.getOrCreateDatabasePassphraseBytes()
    assertTrue(dbKey1.toString(Charsets.UTF_8).startsWith("ivk1_"))

    val bundleFile = File(keysDir, "vault_keybundle.enc")
    assertTrue(bundleFile.exists())
    val rawBundleText = bundleFile.readBytes().toString(Charsets.UTF_8)
    assertFalse(rawBundleText.contains(dbKey1.toString(Charsets.UTF_8)))

    val store2 = VaultKeyStore(keysDir, wrapper)
    val dbKey2 = store2.getOrCreateDatabasePassphraseBytes()
    assertArrayEquals(dbKey1, dbKey2)
  }

  @Test
  fun `sqlcipher header check detects plaintext sqlite magic and rejects ciphertext`() {
    val dir = File(context.cacheDir, "header_check_${System.nanoTime()}").apply { mkdirs() }
    val plainDb = File(dir, "plain.db")
    plainDb.writeBytes("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(84))
    assertTrue(SqlCipherVaultOpener.isPlaintextSqliteFile(plainDb))

    val encryptedDb = File(dir, "encrypted.db")
    encryptedDb.writeBytes(ByteArray(128) { idx -> (idx * 37 + 19).toByte() })
    assertFalse(SqlCipherVaultOpener.isPlaintextSqliteFile(encryptedDb))
    dir.deleteRecursively()
  }

  @Test
  fun `pin credential manager enforces progressive rate limiting cooldown and resets on unlock`() {
    val coord = newCoordinator()
    assertFalse(coord.securityState.value.isPinConfigured)
    assertFalse(coord.isLocked)

    assertTrue(coord.setPin("12") is PinSetupResult.ValidationError)
    assertTrue(coord.setPin("246810") is PinSetupResult.Success)
    assertTrue(coord.securityState.value.isPinConfigured)

    coord.lock()
    assertTrue(coord.isLocked)

    // 1st wrong attempt -> 2 left before cooldown
    val r1 = coord.verifyPinAndUnlock("000000")
    assertTrue(r1 is PinVerifyResult.InvalidPin)
    assertEquals(2, (r1 as PinVerifyResult.InvalidPin).remainingBeforeCooldown)
    assertTrue(coord.isLocked)

    // 2nd wrong attempt -> 1 left before cooldown
    val r2 = coord.verifyPinAndUnlock("111111")
    assertTrue(r2 is PinVerifyResult.InvalidPin)
    assertEquals(1, (r2 as PinVerifyResult.InvalidPin).remainingBeforeCooldown)

    // 3rd wrong attempt -> 15s cooldown
    val r3 = coord.verifyPinAndUnlock("222222")
    assertTrue(r3 is PinVerifyResult.RateLimited)
    assertEquals(15_000L, (r3 as PinVerifyResult.RateLimited).remainingMillis)

    // Even valid PIN is blocked during cooldown
    fakeClock.addAndGet(10_000L)
    val rDuringCooldown = coord.verifyPinAndUnlock("246810")
    assertTrue(rDuringCooldown is PinVerifyResult.RateLimited)
    assertEquals(5_000L, (rDuringCooldown as PinVerifyResult.RateLimited).remainingMillis)
    assertTrue(coord.isLocked)

    // After 15s expires, 4th wrong attempt -> 60s cooldown
    fakeClock.addAndGet(6_000L)
    val r4 = coord.verifyPinAndUnlock("999999")
    assertTrue(r4 is PinVerifyResult.RateLimited)
    assertEquals(60_000L, (r4 as PinVerifyResult.RateLimited).remainingMillis)

    // After 60s expires, valid PIN succeeds and resets counter
    fakeClock.addAndGet(61_000L)
    val rSuccess = coord.verifyPinAndUnlock("246810")
    assertTrue(rSuccess is PinVerifyResult.Success)
    assertFalse(coord.isLocked)
    assertEquals(0, coord.securityState.value.failedAttempts)
  }

  @Test
  fun `auto lock timer locks vault after background timeout expires`() {
    val coord = newCoordinator()
    assertTrue(coord.setPin("1357") is PinSetupResult.Success)
    assertFalse(coord.isLocked)

    // Immediate timeout locks right on backgrounding
    coord.setAutoLockTimeout(AutoLockTimeout.IMMEDIATE)
    coord.onAppBackgrounded()
    assertTrue(coord.isLocked)
    assertTrue(coord.verifyPinAndUnlock("1357") is PinVerifyResult.Success)

    // 30s timeout stays unlocked under 30s, locks at >= 30s
    coord.setAutoLockTimeout(AutoLockTimeout.SECONDS_30)
    coord.onAppBackgrounded()
    fakeClock.addAndGet(15_000L)
    coord.onAppForegrounded()
    assertFalse(coord.isLocked)

    coord.onAppBackgrounded()
    fakeClock.addAndGet(31_000L)
    coord.onAppForegrounded()
    assertTrue(coord.isLocked)
    assertTrue(coord.verifyPinAndUnlock("1357") is PinVerifyResult.Success)

    // NEVER timeout stays unlocked even after long background period
    coord.setAutoLockTimeout(AutoLockTimeout.NEVER)
    coord.onAppBackgrounded()
    fakeClock.addAndGet(600_000L)
    coord.onAppForegrounded()
    assertFalse(coord.isLocked)
  }

  @Test
  fun `tink streaming aead encrypts media on disk migrates legacy files and wipes temp folder`() =
    runTest {
      val coord = newCoordinator()
      val crypto = coord.fileCrypto

      val attachmentsDir = File(coord.privateVaultRoot(), "attachments").apply { mkdirs() }
      val tempDir = File(coord.privateVaultRoot(), "temp").apply { mkdirs() }

      val secretImagePayload =
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
          "Confidential InkVault Cover & Manuscript Attachment".toByteArray(Charsets.UTF_8)
      val encryptedTarget = File(attachmentsDir, "cover_encrypted.png")
      val writeRes = crypto.writeEncryptedBytes(encryptedTarget, secretImagePayload)
      assertTrue(writeRes is AppResult.Success)
      assertTrue(crypto.isEncryptedFile(encryptedTarget))

      // Verify on-disk bytes start with IKVTENC1 and do not expose plaintext PNG signature/text
      val diskBytes = encryptedTarget.readBytes()
      assertEquals("IKVTENC1", diskBytes.copyOfRange(0, 8).toString(Charsets.US_ASCII))
      assertFalse(diskBytes.toString(Charsets.UTF_8).contains("Confidential InkVault"))

      // Decrypt recovers exact payload
      val decrypted = crypto.readDecryptedBytes(encryptedTarget)
      assertArrayEquals(secretImagePayload, decrypted)

      // Legacy plaintext attachment remains readable and is encrypted in-place during maintenance
      val legacyFile = File(attachmentsDir, "legacy_note.png")
      val legacyBytes = "Legacy Unencrypted Sketch Data".toByteArray(Charsets.UTF_8)
      legacyFile.writeBytes(legacyBytes)
      assertFalse(crypto.isEncryptedFile(legacyFile))
      assertArrayEquals(legacyBytes, crypto.readDecryptedBytes(legacyFile))

      val tempArtifact = File(tempDir, "draft_preview.tmp")
      tempArtifact.writeBytes(ByteArray(2048) { 0x41 })
      coord.refreshDatabaseAndTempStatus("inkvault_vault.db")
      assertTrue(coord.securityState.value.tempFilesBytes >= 2048L)

      val migratedCount = coord.secureWipeTempAndLegacyMedia()
      assertEquals(1, migratedCount)
      assertTrue(crypto.isEncryptedFile(legacyFile))
      assertArrayEquals(legacyBytes, crypto.readDecryptedBytes(legacyFile))
      assertFalse(tempArtifact.exists())
      assertEquals(0L, coord.securityState.value.tempFilesBytes)
    }
}
