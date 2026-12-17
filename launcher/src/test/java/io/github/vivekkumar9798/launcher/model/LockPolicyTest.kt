package io.github.vivekkumar9798.launcher.model

import org.junit.Assert.assertThrows
import org.junit.Test

class LockPolicyTest {
    @Test
    fun `rejects malformed allowed package names`() {
        for (name in listOf("", " ", "calculator", "com..app", "com.app,com.other", "com.app ", "1com.app")) {
            assertThrows(name, IllegalArgumentException::class.java) { LockPolicy(allowedApps = setOf(name)) }
        }
    }

    @Test
    fun `rejects malformed helper package names`() {
        assertThrows(IllegalArgumentException::class.java) { LockPolicy(helperApps = setOf("maps")) }
    }

    @Test
    fun `accepts real package names`() {
        LockPolicy(allowedApps = setOf("com.google.android.calculator", "com.Example.app_2"))
    }
}
