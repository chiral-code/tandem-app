package app.tandem.core.moves

/**
 * Move drawings show a start and an end pose with a wide empty gap between them.
 * Bringing the two closer lets the people be drawn bigger. The files stay as they are;
 * this only says which columns to keep when a drawing is shown.
 */
object ArtTrim {
    /** The gap kept between the poses, as a share of the drawing's height. */
    const val GAP_SHARE = 26f / 300f

    /**
     * The column ranges to keep, left to right: the two poses, or one range when there is
     * no wide gap to close. [used] says which columns have any paint in them.
     */
    fun keep(used: BooleanArray, gapPx: Int): List<IntRange> {
        val first = used.indexOfFirst { it }
        if (first < 0) return emptyList()
        val last = used.indexOfLast { it }
        var widest: IntRange? = null
        var start = -1
        for (x in first..last) {
            if (!used[x] && start < 0) start = x
            if (used[x] && start >= 0) {
                if (x - start > (widest?.count() ?: 0)) widest = start until x
                start = -1
            }
        }
        val gap = widest?.takeIf { it.count() > gapPx } ?: return listOf(first..last)
        return listOf(first until gap.first, gap.last + 1..last)
    }
}