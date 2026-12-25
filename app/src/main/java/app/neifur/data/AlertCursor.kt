package app.neifur.data

/** Recheck late translations even after a higher episode has been posted. */
internal data class AlertCursor(val high: Int, val missing: Set<Int> = emptySet()) {
    fun needs(number: Int, watched: Int) = number > watched && (number > high || number in missing)

    fun advance(posted: List<Int>, watched: Int): AlertCursor {
        val next = maxOf(high, posted.maxOrNull() ?: high)
        val floor = maxOf(watched, next - 50)
        val gaps = missing.filterTo(mutableSetOf()) { it > floor }
        for (n in maxOf(high, floor) until next) gaps.add(n + 1)
        gaps.removeAll(posted.toSet())
        return AlertCursor(next, gaps)
    }
}

internal fun decodeAlertCursors(raw: String): Map<Long, AlertCursor> = raw.lineSequence().mapNotNull { line ->
    val parts = line.split('\t')
    val id = parts.first().toLongOrNull() ?: return@mapNotNull null
    val high = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
    val gaps = parts.getOrNull(2).orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet()
    id to AlertCursor(high, gaps)
}.toMap()

internal fun encodeAlertCursors(cursors: Map<Long, AlertCursor>) = cursors.entries.joinToString("\n") { (id, c) ->
    "$id\t${c.high}\t${c.missing.joinToString(",")}"
}
