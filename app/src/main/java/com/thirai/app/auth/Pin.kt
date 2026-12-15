package com.thirai.app.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PIN hashing with the JDK's own PBKDF2. The PIN itself is never stored or logged. */
object Pin {
    const val MIN = 4
    const val MAX = 6
    private const val ITERATIONS = 60_000
    private const val BITS = 256

    fun isValid(pin: String) = pin.length in MIN..MAX && pin.all { it in '0'..'9' }

    fun newSalt(): String = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })

    fun hash(pin: String, salt: String): String {
        require(isValid(pin)) { "PIN must be $MIN to $MAX digits" }
        val spec = PBEKeySpec(pin.toCharArray(), Base64.getDecoder().decode(salt), ITERATIONS, BITS)
        try {
            return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded)
        } finally { spec.clearPassword() }
    }

    /** Compares in constant time, so the time taken says nothing about how much of the PIN was right. */
    fun matches(pin: String, salt: String, hash: String): Boolean =
        isValid(pin) && MessageDigest.isEqual(hash(pin, salt).toByteArray(), hash.toByteArray())
}

/** Five wrong PINs lock the login for thirty seconds. Pure, so it can be tested without a clock. */
data class PinLock(val fails: Int = 0, val until: Long = 0) {
    fun waitMs(now: Long) = (until - now).coerceAtLeast(0)
    fun locked(now: Long) = waitMs(now) > 0
    fun failed(now: Long) = if (fails + 1 >= MAX_FAILS) PinLock(0, now + LOCK_MS) else copy(fails = fails + 1)
    val triesLeft get() = MAX_FAILS - fails

    companion object {
        const val MAX_FAILS = 5
        const val LOCK_MS = 30_000L
    }
}

/** A signed-in account is signed out after this long with the app in the background. */
object Idle {
    const val TIMEOUT_MS = 15 * 60 * 1000L
    fun expired(backgroundAt: Long, now: Long) = backgroundAt > 0 && now - backgroundAt >= TIMEOUT_MS
}
