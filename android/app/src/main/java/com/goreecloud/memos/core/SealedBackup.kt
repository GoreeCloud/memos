package com.goreecloud.memos.core

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The encrypted backup of the web app: mark and version (8 bytes), salt (16), nonce (12), then AES-256-GCM with its tag (16).
 * The key comes from the passphrase through PBKDF2 with SHA-256 and 600,000 rounds. The first 36 bytes are protected too.
 */
object SealedBackup {
    private val mark = "GCMEMO01".toByteArray()
    private val setMark = "GCMSET01".toByteArray()
    private const val HEADER = 36
    const val OVERHEAD = HEADER + 16
    const val SHORTEST = 16
    private const val ROUNDS = 600_000

    fun isSealed(bytes: ByteArray) = bytes.startsWith(mark) || bytes.startsWith(setMark)
    fun isGood(secret: String) = secret.codePointCount(0, secret.length) >= SHORTEST && secret.toByteArray().size <= 1024

    fun seal(plain: ByteArray, secret: String): ByteArray {
        if (!isGood(secret)) throw BackupProblem("The passphrase needs at least $SHORTEST characters.")
        val header = ByteArray(HEADER).also { SecureRandom().nextBytes(it) }
        mark.copyInto(header)
        return header + cipher(Cipher.ENCRYPT_MODE, header, secret).doFinal(plain)
    }

    fun open(sealed: ByteArray, secret: String): ByteArray {
        if (sealed.startsWith(setMark)) throw BackupProblem("This is one part of a backup in several files. Memos for Android reads backups in one file.")
        if (!sealed.startsWith(mark) || sealed.size <= OVERHEAD || sealed.size > MAX_BACKUP_BYTES + OVERHEAD) throw BackupProblem("This file is not a backup of Memos.")
        if (!isGood(secret)) throw BackupProblem("The passphrase is wrong, or the file is damaged. Nothing was changed.")
        return try {
            cipher(Cipher.DECRYPT_MODE, sealed.copyOf(HEADER), secret).doFinal(sealed, HEADER, sealed.size - HEADER)
        } catch (_: GeneralSecurityException) {
            throw BackupProblem("The passphrase is wrong, or the file is damaged. Nothing was changed.")
        }
    }

    private fun cipher(mode: Int, header: ByteArray, secret: String): Cipher {
        val spec = PBEKeySpec(secret.toCharArray(), header.copyOfRange(8, 24), ROUNDS, 256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header, 24, 12))
            updateAAD(header)
        }
    }

    private fun ByteArray.startsWith(start: ByteArray) = size >= start.size && start.indices.all { this[it] == start[it] }
}
