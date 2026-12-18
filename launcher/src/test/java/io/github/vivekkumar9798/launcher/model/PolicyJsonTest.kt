package io.github.vivekkumar9798.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyJsonTest {
    private val full = LockPolicy(
        allowedApps = setOf("com.b.two", "com.a.one"),
        helperApps = setOf("com.google.android.gms"),
        camera = false,
        sms = false,
        installApps = false,
        location = false,
    )

    @Test
    fun `a policy survives a round trip`() {
        assertEquals(full, LockPolicy.fromJson(full.toJson()))
        assertEquals(LockPolicy(), LockPolicy.fromJson(LockPolicy().toJson()))
    }

    @Test
    fun `every switch survives a round trip on its own`() {
        for (feature in PolicyFeature.entries) {
            val policy = feature.set(LockPolicy(), false)
            assertEquals(feature.key, policy, LockPolicy.fromJson(policy.toJson()))
        }
    }

    @Test
    fun `writes every switch and sorted package names`() {
        val json = org.json.JSONObject(full.toJson())
        assertEquals(1, json.getInt("version"))
        assertEquals("com.a.one", json.getJSONArray("allowedApps").getString(0))
        assertEquals(PolicyFeature.entries.size, json.getJSONObject("features").length())
    }

    @Test
    fun `left out parts stay usable`() {
        assertEquals(LockPolicy(), LockPolicy.fromJson("""{"version": 1}"""))
        assertEquals(
            LockPolicy(allowedApps = setOf("com.a.one"), sms = false),
            LockPolicy.fromJson("""{"version": 1, "allowedApps": ["com.a.one"], "features": {"sms": false}}"""),
        )
    }

    @Test
    fun `refuses a typo instead of ignoring it`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            LockPolicy.fromJson("""{"version": 1, "features": {"camra": false}}""")
        }
        assertTrue(error.message!!, "features.camra" in error.message!!)
        assertThrows(IllegalArgumentException::class.java) {
            LockPolicy.fromJson("""{"version": 1, "allowApps": ["com.a.one"]}""")
        }
    }

    @Test
    fun `refuses bad input`() {
        val bad = listOf(
            "",
            "not json",
            "[]",
            """{}""",
            """{"version": 2}""",
            """{"version": "1"}""",
            """{"version": 1, "allowedApps": "com.a.one"}""",
            """{"version": 1, "allowedApps": [1]}""",
            """{"version": 1, "allowedApps": ["calculator"]}""",
            """{"version": 1, "helperApps": ["com.a.one,com.b.two"]}""",
            """{"version": 1, "features": []}""",
            """{"version": 1, "features": {"camera": "false"}}""",
            """{"version": 1, "features": {"camera": 0}}""",
        )
        for (json in bad) {
            assertThrows(json, IllegalArgumentException::class.java) { LockPolicy.fromJson(json) }
        }
    }
}
