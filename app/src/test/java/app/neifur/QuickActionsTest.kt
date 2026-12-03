package app.neifur

import app.neifur.data.a365.ListStatus
import app.neifur.ui.screens.quickWatchedFor
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickActionsTest {
    @Test
    fun completedFillsTotalEpisodesWhenKnown() {
        assertEquals(24, quickWatchedFor(ListStatus.Completed, currentWatched = 5, total = 24, aired = 24))
    }

    @Test
    fun completedFallsBackToAiredOrMovieOne() {
        assertEquals(12, quickWatchedFor(ListStatus.Completed, currentWatched = 3, total = null, aired = 12))
        assertEquals(1, quickWatchedFor(ListStatus.Completed, currentWatched = 0, total = null, aired = null, isMovie = true))
    }

    @Test
    fun nonCompletedEnforcesApiConstraintsForPlannedAndReopenedTitles() {
        // API moves planned with episodes > 0 to watching, so Planned always resets watched to 0.
        assertEquals(0, quickWatchedFor(ListStatus.Planned, currentWatched = 7, total = 24))
        // Returning a completed 12/12 title (or movie) drops watched by 1 so the server doesn't keep it completed.
        assertEquals(11, quickWatchedFor(ListStatus.Watching, currentWatched = 12, total = 12))
        assertEquals(0, quickWatchedFor(ListStatus.OnHold, currentWatched = 1, total = 1, isMovie = true))
        assertEquals(5, quickWatchedFor(ListStatus.Watching, currentWatched = 5, total = 12))
        assertEquals(0, quickWatchedFor(ListStatus.Watching, currentWatched = -2, total = 12))
    }
}
