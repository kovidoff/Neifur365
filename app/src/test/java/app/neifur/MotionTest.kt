package app.neifur

import androidx.compose.ui.geometry.Offset
import app.neifur.data.SeekStyle
import app.neifur.data.SettingsBackup
import app.neifur.player.nextSeekBurst
import app.neifur.player.seekAnchor
import app.neifur.ui.refreshSweep
import app.neifur.ui.topScrollDuration
import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    @Test fun oldBackupsAndUnknownStylesDefaultToArc() {
        assertEquals(SeekStyle.Arc, SeekStyle.fromKey(SettingsBackup().seekStyle))
        assertEquals(SeekStyle.Arc, SeekStyle.fromKey(null))
        assertEquals(SeekStyle.Arc, SeekStyle.fromKey("old"))
        SeekStyle.entries.forEach { assertEquals(it, SeekStyle.fromKey(it.key)) }
    }

    @Test fun seekLabelsAreSymmetricAndMoveAwayFromTouch() {
        for (style in SeekStyle.entries) {
            fun anchor(side: Int, touch: Offset = Offset.Unspecified) =
                seekAnchor(style, side, touch, 2400f, 1080f, 2.625f)
            val a = anchor(-1)
            val b = anchor(1)
            assertEquals(2400f, a.x + b.x, .1f)
            assertTrue(b.x <= 1920f)
            if (style == SeekStyle.Pill) {
                assertEquals(1200f, a.x, .1f)
                assertTrue(a.y < 540f)
            } else {
                assertTrue(anchor(-1, a).y < a.y - 180)
                assertTrue(anchor(1, b - Offset(0f, 12f)).y > b.y + 180)
                assertEquals(b, anchor(1, Offset(2220f, 550f)))
            }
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
