package app.neifur

import app.neifur.ui.blendSlides
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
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

    @Test fun slideLightBlendsBetweenNeighboursAndWrapsAround() {
        val slides = listOf(Color.Red, Color.Green, Color.Blue)
        assertEquals(null, blendSlides(emptyList(), 0f))
        assertEquals(Color.Green, blendSlides(slides, 1f))
        assertEquals(lerp(Color.Green, Color.Blue, .25f), blendSlides(slides, 1.25f))
        // Swiping past the last slide, or back from the first one, meets the other end of the row.
        assertEquals(lerp(Color.Blue, Color.Red, .5f), blendSlides(slides, 2.5f))
        assertEquals(lerp(Color.Blue, Color.Red, .5f), blendSlides(slides, -.5f))
        assertEquals(Color.Red, blendSlides(listOf(Color.Red), .3f))
    }
}
