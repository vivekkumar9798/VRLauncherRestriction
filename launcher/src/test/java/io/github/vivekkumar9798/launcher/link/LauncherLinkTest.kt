package io.github.vivekkumar9798.launcher.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val APP = "com.example.scanner"

class LauncherLinkTest {
    @Test
    fun `reads the four links`() {
        assertEquals(LauncherLink.Home, LauncherLink.parse("/home", null))
        assertEquals(LauncherLink.Open(APP), LauncherLink.parse("/open", APP))
        assertEquals(LauncherLink.Admin, LauncherLink.parse("/admin", null))
        assertEquals(LauncherLink.Allow(APP), LauncherLink.parse("/allow", APP))
    }

    @Test
    fun `ignores unknown paths`() {
        for (path in listOf(null, "", "/", "/unlock", "/release", "/home/admin", "home")) {
            assertNull(path, LauncherLink.parse(path, APP))
        }
    }

    @Test
    fun `ignores app links without a valid package name`() {
        for (app in listOf(null, "", "scanner", "com.a,com.b", "com.a/.Main", "../com.a")) {
            assertNull(app, LauncherLink.parse("/open", app))
            assertNull(app, LauncherLink.parse("/allow", app))
        }
    }

    @Test
    fun `a link opens in an allowed app`() {
        assertEquals(LinkTarget.Open("b.b"), LinkTarget.choose(listOf("a.a", "b.b"), null, setOf("b.b")))
    }

    @Test
    fun `the default app wins only if it is allowed`() {
        val handlers = listOf("a.a", "b.b")
        assertEquals(LinkTarget.Open("b.b"), LinkTarget.choose(handlers, "b.b", setOf("a.a", "b.b")))
        assertEquals(LinkTarget.Open("a.a"), LinkTarget.choose(handlers, "b.b", setOf("a.a")))
    }

    @Test
    fun `a link only blocked apps can open is blocked`() {
        assertEquals(LinkTarget.Blocked, LinkTarget.choose(listOf("a.a"), "a.a", setOf("b.b")))
    }

    @Test
    fun `a link nothing can open has no app`() {
        assertEquals(LinkTarget.NoApp, LinkTarget.choose(emptyList(), null, setOf("b.b")))
    }
}
