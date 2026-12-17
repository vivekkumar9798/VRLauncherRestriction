package io.github.vivekkumar9798.launcher.store

import java.math.BigInteger
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal sealed interface PinResult {
    data object Correct : PinResult
    data object NotSet : PinResult

    /** Wrong PIN. The next try is accepted after [waitMillis]. */
    data class Wrong(val waitMillis: Long) : PinResult

    /** Too early: the PIN was not checked. */
    data class Wait(val remainingMillis: Long) : PinResult
}

/**
 * Stores the admin PIN as a salted hash and slows down guessing.
 *
 * [uptimeMillis] must be time since boot (SystemClock.elapsedRealtime), which the user cannot change.
 */
internal class PinVault(private val store: LockStore, private val uptimeMillis: () -> Long) {
    val isSet: Boolean get() = store.pin != null

    @Synchronized
    fun create(pin: String) {
        require(VALID_PIN.matches(pin)) { "The PIN must be 4 to 12 digits" }
        check(!isSet) { "A PIN is already set" }
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes).toHex()
        val algorithm = strongestAlgorithm()
        store.pin = PinRecord(algorithm, ITERATIONS, salt, hash(pin, algorithm, ITERATIONS, salt))
    }

    /** Takes a noticeable moment by design. Do not call it on the main thread. */
    @Synchronized
    fun verify(pin: String): PinResult {
        var record = store.pin ?: return PinResult.NotSet
        val now = uptimeMillis()
        if (record.lastFailureAt > now) {
            // Uptime went backwards, so the phone restarted. Serve the whole wait again.
            record = record.copy(lastFailureAt = now)
            store.pin = record
        }
        val remaining = record.lastFailureAt + waitAfter(record.failures) - now
        if (record.failures > 0 && remaining > 0) return PinResult.Wait(remaining)

        // Count the attempt first, so killing the app during the check does not give a free guess.
        val counted = record.copy(failures = record.failures + 1, lastFailureAt = now)
        store.pin = counted
        val actual = hash(pin, record.algorithm, record.iterations, record.salt)
        if (!MessageDigest.isEqual(actual.toByteArray(), record.hash.toByteArray())) {
            return PinResult.Wrong(waitAfter(counted.failures))
        }
        store.pin = record.copy(failures = 0, lastFailureAt = 0)
        return PinResult.Correct
    }

    @Synchronized
    fun clear() {
        store.pin = null
    }

    private fun waitAfter(failures: Int): Long {
        if (failures < FREE_ATTEMPTS) return 0
        val doublings = (failures - FREE_ATTEMPTS).coerceAtMost(MAX_DOUBLINGS)
        return (FIRST_WAIT_MILLIS shl doublings).coerceAtMost(MAX_WAIT_MILLIS)
    }

    /** SHA-256 is available from Android 8. Android 7 only has SHA-1 for this key type. */
    private fun strongestAlgorithm(): String = try {
        SecretKeyFactory.getInstance(SHA256).algorithm
    } catch (_: NoSuchAlgorithmException) {
        SHA1
    }

    private fun hash(pin: String, algorithm: String, iterations: Int, salt: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt.toByteArray(), iterations, HASH_BITS)
        return SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded.toHex()
    }

    private fun ByteArray.toHex() = BigInteger(1, this).toString(16).padStart(size * 2, '0')

    private companion object {
        val VALID_PIN = Regex("[0-9]{4,12}")
        const val SHA256 = "PBKDF2WithHmacSHA256"
        const val SHA1 = "PBKDF2WithHmacSHA1"
        const val ITERATIONS = 100_000
        const val SALT_BYTES = 16
        const val HASH_BITS = 160
        const val FREE_ATTEMPTS = 5
        const val FIRST_WAIT_MILLIS = 30_000L
        const val MAX_WAIT_MILLIS = 3_600_000L
        const val MAX_DOUBLINGS = 7
    }
}
