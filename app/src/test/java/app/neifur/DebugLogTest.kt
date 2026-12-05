package app.neifur

import app.neifur.core.DebugEvent
import app.neifur.core.DebugLevel
import app.neifur.core.DebugLog
import app.neifur.core.DebugSummary
import app.neifur.core.HttpError
import app.neifur.core.SavedCrash
import app.neifur.core.buildDebugReport
import app.neifur.core.describeDebugError
import app.neifur.core.sanitizeDebugText
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DebugLogTest {
    @Before
    fun setUp() {
        DebugLog.resetForTest()
    }

    @After
    fun tearDown() {
        DebugLog.resetForTest()
    }

    @Test
    fun sanitizeRedactsUrlsTokensCookiesPasswordsAndEmails() {
        val raw = """
            GET https://cdn.example.com/video/1080.mp4?token=secret123&expires=999
            Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.secret
            Cookie: PHPSESSID=abc123xyz; csrf=zzz999
            {"access_token":"tok_abc","password":"myPass123","email":"user@example.com"}
        """.trimIndent()

        val cleaned = sanitizeDebugText(raw, maxLen = 1000)

        assertTrue(cleaned.contains("https://cdn.example.com/video/1080.mp4?<redacted>"))
        assertTrue(cleaned.contains("Bearer <redacted>"))
        assertFalse(cleaned.contains("secret123"))
        assertFalse(cleaned.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(cleaned.contains("abc123xyz"))
        assertFalse(cleaned.contains("zzz999"))
        assertFalse(cleaned.contains("tok_abc"))
        assertFalse(cleaned.contains("myPass123"))
        assertFalse(cleaned.contains("user@example.com"))
    }

    @Test
    fun ringBufferCapsAtMaxEventsAndClearEmptiesIt() {
        repeat(DebugLog.MAX_EVENTS + 35) { idx ->
            DebugLog.i("Net", "event #$idx")
        }

        val current = DebugLog.events.value
        assertEquals(DebugLog.MAX_EVENTS, current.size)
        assertEquals("event #35", current.first().message)
        assertEquals("event #${DebugLog.MAX_EVENTS + 34}", current.last().message)

        DebugLog.clear()
        assertTrue(DebugLog.events.value.isEmpty())
    }

    @Test
    fun buildDebugReportIncludesTechnicalSummaryCrashAndSanitizedEvents() {
        val summary = DebugSummary(
            versionName = "1.6.2",
            versionCode = 11,
            buildType = "release",
            device = "Xiaomi 14",
            androidVersion = "15",
            apiLevel = 35,
            mirror = "anime365.ru",
            channel = "Main",
            iconTitle = "Фиолетовое свечение (violet)",
            online = true,
            cacheSize = "12 МБ",
            downloadsSize = "0 Б",
        )
        val crash = SavedCrash(
            timeMs = 1_700_000_000_000L,
            summary = "[main] IllegalStateException: broken token=leak123",
            trace = "java.lang.IllegalStateException: broken\n\tat app.neifur.Test.run(Test.kt:10)",
        )
        val events = listOf(
            DebugEvent(1L, 1_700_000_001_000L, DebugLevel.Warn, "A365", "GET /api/me?token=xyz -> HTTP 502 (120 ms)"),
        )

        val report = buildDebugReport(summary, crash, events)

        assertTrue(report.contains("=== Neifur 365 Debug Report ==="))
        assertTrue(report.contains("Version: 1.6.2 (11) [release]"))
        assertTrue(report.contains("[Last Crash]"))
        assertTrue(report.contains("[Events (1)]"))
        assertTrue(report.contains("HTTP 502 (120 ms)"))
        assertFalse(report.contains("leak123"))
        assertFalse(report.contains("token=xyz"))
    }

    @Test
    fun describeDebugErrorHandlesNetworkAndObfuscatedExceptions() {
        assertEquals("HTTP 502", describeDebugError(HttpError(502, "bad gateway")))
        assertEquals("Timeout", describeDebugError(SocketTimeoutException("read timed out")))
        assertEquals("DNS / no internet", describeDebugError(UnknownHostException("host")))
        assertEquals("SSL error", describeDebugError(SSLException("handshake failed")))
        val g1 = object : RuntimeException("token=secret123") {}
        assertTrue(describeDebugError(g1).startsWith("Error: token=<redacted>"))
    }
}
