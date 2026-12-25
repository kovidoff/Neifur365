package app.neifur

import app.neifur.data.SettingsBackup
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.a365.Series
import app.neifur.data.a365.SitePages
import app.neifur.data.a365.isAdultMirrorHost
import app.neifur.data.decodeSettingsBackup
import app.neifur.data.encodeSettingsBackup
import app.neifur.ui.screens.ListQuickFilter
import app.neifur.ui.screens.applyListQuickFilter
import app.neifur.ui.screens.quickFiltersFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave1V2Test {
    @Test fun publicAvatarParsesValidImageAndSkipsSyncCookies() {
        val html = """
            <html><body>
                <content>
                    <div class="card-image hide-on-small-and-down">
                        <img src="/uploads/avatars/307831.jpg" />
                    </div>
                </content>
            </body></html>
        """.trimIndent()
        assertEquals("https://smotret-anime.app/uploads/avatars/307831.jpg", SitePages.publicAvatar(html, "https://smotret-anime.app"))

        val syncOnly = """
            <html><body>
                <div class="card-image">
                    <img src="https://smotret-anime.net/users/syncCookies?domain=smotret-anime.app" />
                </div>
            </body></html>
        """.trimIndent()
        assertNull(SitePages.publicAvatar(syncOnly, "https://smotret-anime.app"))
        assertNull(SitePages.publicAvatar("<html><body>no avatar</body></html>", "https://smotret-anime.app"))
    }

    @Test fun adultMirrorHostsAreIdentifiedStrictly() {
        assertTrue(isAdultMirrorHost("hentai365.org"))
        assertTrue(isAdultMirrorHost("www.hentai365.org"))
        assertTrue(isAdultMirrorHost("www.h365-art.org"))
        assertTrue(isAdultMirrorHost("hentai365.ru"))
        assertTrue(isAdultMirrorHost("smotret-hentai.ru"))
        assertFalse(isAdultMirrorHost("smotret-anime.app"))
        assertFalse(isAdultMirrorHost("anime365.ru"))
        assertFalse(isAdultMirrorHost("nothentai365.org"))
    }

    @Test fun plannedQuickFiltersSeparateOngoingAndReleased() {
        assertEquals(
            listOf(ListQuickFilter.All, ListQuickFilter.Ongoing, ListQuickFilter.Released),
            quickFiltersFor(ListStatus.Planned),
        )
        val ongoing = ListedTitle(
            entry = ListEntry(seriesId = 1L, title = "Ongoing", watched = 0, total = 12, score = null, status = ListStatus.Planned),
            series = Series(id = 1L, isAiring = 1),
        )
        val released = ListedTitle(
            entry = ListEntry(seriesId = 2L, title = "Released", watched = 0, total = 12, score = null, status = ListStatus.Planned),
            series = Series(id = 2L, isAiring = 0),
        )
        val list = listOf(ongoing, released)
        assertEquals(listOf(ongoing), applyListQuickFilter(list, ListStatus.Planned, ListQuickFilter.Ongoing))
        assertEquals(listOf(released), applyListQuickFilter(list, ListStatus.Planned, ListQuickFilter.Released))
        assertEquals(list, applyListQuickFilter(list, ListStatus.Planned, ListQuickFilter.All))
    }

    @Test fun settingsBackupDefaultsAutoNextAndPreservesFalse() {
        val legacyJson = """{"app":"Neifur365","version":1}"""
        assertTrue(decodeSettingsBackup(legacyJson).autoNext)

        val disabled = encodeSettingsBackup(SettingsBackup(autoNext = false))
        assertFalse(decodeSettingsBackup(disabled).autoNext)
    }
}
