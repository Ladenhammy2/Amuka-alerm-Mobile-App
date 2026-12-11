package com.amuka.alarm.core.data.repository

import com.amuka.alarm.core.data.local.QrRegistrationDao
import com.amuka.alarm.core.data.local.QrRegistrationEntity
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Registered sink-QR spots. The raw code is never stored — only
 * SHA-256(salt:code), so a stolen DB can't reveal where the user must go.
 */
class QrSpotRepository(private val dao: QrRegistrationDao) {

    private val random = SecureRandom()

    suspend fun register(label: String, code: String): Long {
        val salt = newSalt()
        return dao.insert(
            QrRegistrationEntity(
                label = label,
                codeHash = hash(code, salt),
                salt = salt,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun all(): List<QrRegistrationEntity> = dao.all()

    suspend fun byLabel(label: String): QrRegistrationEntity? = dao.byLabel(label)

    /** Returns the registration whose stored hash matches this scanned code. */
    suspend fun match(code: String): QrRegistrationEntity? =
        dao.all().firstOrNull { reg -> hash(code, reg.salt) == reg.codeHash }

    suspend fun delete(regId: Long) = dao.delete(regId)

    private fun newSalt(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hash(code: String, salt: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$salt:$code".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
