package com.bookwormhelper.capture

/** Decides when a stream of board readings represents a new, settled board. */
class BoardMonitor {
    private var previous: List<String?>? = null
    private var reported: List<String?>? = null

    /**
     * Returns true when [labels] should be shown: it was read twice running, and it is not just
     * the current board with some tiles missing because the player has picked them for a word.
     */
    fun accept(labels: List<String?>): Boolean {
        val settled = labels == previous
        previous = labels
        val shown = reported
        if (!settled || labels == shown) return false
        if (labels.all { it == null }) return false
        if (shown != null && labels.indices.all { labels[it] == null || labels[it] == shown[it] }) return false
        reported = labels
        return true
    }

    /** Records a board shown for another reason (manual rescan or correction). */
    fun force(labels: List<String?>) {
        previous = labels
        reported = labels
    }

    fun reset() {
        previous = null
        reported = null
    }
}
