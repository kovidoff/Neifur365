package app.neifur

import app.neifur.data.SeekStyle
import app.neifur.data.SettingsBackup
import app.neifur.player.FlowSeekMotion
import app.neifur.player.nextSeekBurst
import app.neifur.player.seekAnchor
import app.neifur.ui.refreshSweep
import app.neifur.ui.topScrollDuration
import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    @Test fun flowMotionGroupsConsecutiveTapsAndResetsOnOppositeOrTimeout() {
        val m = FlowSeekMotion(groupMs = 850L)
        assertEquals(10, m.add(10, 1000L))
        assertEquals(20, m.add(10, 1400L))
        assertTrue(m.visible(1900L))
        assertFalse(m.visible(2600L))
        assertEquals(-10, m.add(-10, 1500L))
        assertEquals(-1, m.direction)
    }

    @Test fun oldBackupsAndUnknownStylesDefaultToArc() {
        assertEquals(SeekStyle.Arc, SeekStyle.fromKey(SettingsBackup().seekStyle))
        assertEquals(SeekStyle.Arc, SeekStyle.fromKey(null))
        assertEquals(SeekStyle.Arc, SeekStyle.fromKey("old"))
        SeekStyle.entries.forEach { assertEquals(it, SeekStyle.fromKey(it.key)) }
    }

    @Test fun seekLabelsAreSymmetricAndFixed() {
        assertEquals(listOf(SeekStyle.Arc, SeekStyle.Flow), SeekStyle.entries)
        assertEquals(SeekStyle.Arc, SeekStyle.fromKey("pill"))
        for (style in SeekStyle.entries) {
            val a = seekAnchor(style, -1, 2400f, 1080f)
            val b = seekAnchor(style, 1, 2400f, 1080f)
            assertEquals(2400f, a.x + b.x, .1f)
            assertEquals(540f, a.y, .1f)
            assertEquals(540f, b.y, .1f)
            assertTrue(b.x <= 2000f)
        }
    }

    @Test fun repeatedTapsAccumulateAndDirectionOrTimeoutResets() {
        var b = nextSeekBurst(null, 1, 10, 0)
        repeat(15) { b = nextSeekBurst(b, 1, 10, b.at + 100) }
        assertEquals(160, b.seconds)
        assertEquals(10, nextSeekBurst(b, -1, 10, b.at + 1).seconds)
        assertEquals(10, nextSeekBurst(b, 1, 10, b.at + 850).seconds)
        assertEquals(10, nextSeekBurst(b, 1, 10, b.at - 1).seconds)
    }

    @Test fun refreshRingClosesExactlyAtThreshold() {
        assertEquals(0f, refreshSweep(.18f), .001f)
        assertEquals(180f, refreshSweep(.59f), .001f)
        assertEquals(360f, refreshSweep(1f), .001f)
        assertEquals(360f, refreshSweep(3f), .001f)
    }

    @Test fun durationIsBoundedForVeryLargeLists() {
        assertTrue(topScrollDuration(.2f) < topScrollDuration(1f))
        assertTrue(topScrollDuration(1f) < topScrollDuration(3f))
        assertEquals(topScrollDuration(4f), topScrollDuration(2400f))
        assertTrue(topScrollDuration(2400f) <= 520)
    }
}
