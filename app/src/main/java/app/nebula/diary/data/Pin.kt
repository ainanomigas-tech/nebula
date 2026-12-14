package app.nebula.diary.data

import java.security.MessageDigest
import java.security.SecureRandom

/** Код-пароль из 4 цифр. Хранится только SHA-256 с солью в зашифрованном хранилище. */
object Pin {
    const val LENGTH = 4

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun isSet(session: SessionStore) = !session.pinHash.isNullOrBlank()

    fun set(session: SessionStore, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        session.pinHash = "$salt:${sha256(salt + pin)}"
    }

    fun check(session: SessionStore, pin: String): Boolean {
        val stored = session.pinHash ?: return false
        val (salt, hash) = stored.split(':').takeIf { it.size == 2 } ?: return false
        return MessageDigest.isEqual(sha256(salt + pin).toByteArray(), hash.toByteArray())
    }

    fun clear(session: SessionStore) {
        session.pinHash = null
    }
}
