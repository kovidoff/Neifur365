package app.neifur

import app.neifur.core.UpdateSource
import app.neifur.core.compareSemVer
import app.neifur.core.isNewerVersion
import app.neifur.core.parseGitHubReleaseUpdate
import app.neifur.core.parseTelegramChannelUpdates
import app.neifur.data.SettingsBackup
import app.neifur.data.decodeSettingsBackup
import app.neifur.data.encodeSettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave2UpdaterTest {
    @Test fun semVerComparisonHandlesPrefixesSuffixesAndMultiDigitParts() {
        assertTrue(isNewerVersion("2.0.0", "1.9.0"))
        assertTrue(isNewerVersion("2.0.1", "2.0.0"))
        assertTrue(isNewerVersion("1.10.0", "1.9.9"))
        assertFalse(isNewerVersion("2.0.0", "2.0.0-dev"))
        assertEquals(0, compareSemVer("v2.0.0", "2.0.0"))
        assertFalse(isNewerVersion("1.9.0", "2.0.0"))
    }

    @Test fun parsesTelegramPostsSelectingNewestApkAndIgnoringTextOnlyPosts() {
        val html = """
            <html><body>
              <div class="tgme_widget_message" data-post="neifur365/40">
                <div class="tgme_widget_message_document_title">Neifur365-1.8.0.apk</div>
                <div class="tgme_widget_message_text">Обновление 1.8.0</div>
              </div>
              <div class="tgme_widget_message" data-post="neifur365/45">
                <div class="tgme_widget_message_document_title">Neifur365-1.9.0.apk</div>
                <div class="tgme_widget_message_text"><b>Neifur 365 v1.9.0</b><br/><br/>• Первый пункт<br/>• Второй пункт</div>
              </div>
              <div class="tgme_widget_message" data-post="neifur365/47">
                <div class="tgme_widget_message_text">Просто новость без файла APK v9.9.9</div>
              </div>
            </body></html>
        """.trimIndent()
        val info = parseTelegramChannelUpdates(html)
        assertNotNull(info)
        info!!
        assertEquals("1.9.0", info.version)
        assertEquals(45, info.telegramPostId)
        assertEquals(UpdateSource.Telegram, info.source)
        assertTrue(info.notes.contains("Первый пункт"))
        assertTrue(info.notes.contains("Второй пункт"))
        assertTrue(info.notes.contains("\n"))
        assertEquals("tg://resolve?domain=neifur365&post=45", info.telegramDeepLink)
        assertEquals("https://t.me/neifur365/45", info.telegramWebUrl)
    }

    @Test fun telegramApkWithoutTextInheritsPreviousMatchingPostNotes() {
        val html = """
            <html><body>
              <div class="tgme_widget_message" data-post="neifur365/50">
                <div class="tgme_widget_message_text">Релиз Neifur 365 v2.0.0<br/>• Новые фичи</div>
              </div>
              <div class="tgme_widget_message" data-post="neifur365/51">
                <div class="tgme_widget_message_document_title">Neifur365-2.0.0.apk</div>
              </div>
            </body></html>
        """.trimIndent()
        val info = parseTelegramChannelUpdates(html)
        assertNotNull(info)
        assertEquals("2.0.0", info!!.version)
        assertEquals(51, info.telegramPostId)
        assertTrue(info.notes.contains("Новые фичи"))
    }

    @Test fun telegramParserReturnsNullWhenEmptyOrWithoutApk() {
        assertNull(parseTelegramChannelUpdates(""))
        assertNull(parseTelegramChannelUpdates("""<div class="tgme_widget_message" data-post="neifur365/1"><div class="tgme_widget_message_text">Hello</div></div>"""))
    }

    @Test fun gitHubReleaseParserSkipsDraftAndPrerelease() {
        val valid = """
            {
              "tag_name": "v2.1.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/kovidoff/Neifur365/releases/tag/v2.1.0",
              "body": "Changelog line"
            }
        """.trimIndent()
        val info = parseGitHubReleaseUpdate(valid)
        assertNotNull(info)
        assertEquals("2.1.0", info!!.version)
        assertEquals(UpdateSource.GitHub, info.source)
        assertNull(info.telegramPostId)
        assertEquals("Changelog line", info.notes)

        val draft = """{"tag_name":"v2.2.0","draft":true,"prerelease":false}"""
        val pre = """{"tag_name":"v2.2.0","draft":false,"prerelease":true}"""
        assertNull(parseGitHubReleaseUpdate(draft))
        assertNull(parseGitHubReleaseUpdate(pre))
    }

    @Test fun settingsBackupDefaultsAndPersistsAutoCheckUpdates() {
        assertTrue(decodeSettingsBackup("""{"app":"Neifur365","version":1}""").autoCheckUpdates)
        val encoded = encodeSettingsBackup(SettingsBackup(autoCheckUpdates = false))
        assertFalse(decodeSettingsBackup(encoded).autoCheckUpdates)
    }
}
