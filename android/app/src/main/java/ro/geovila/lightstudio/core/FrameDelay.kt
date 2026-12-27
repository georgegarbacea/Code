package ro.geovila.lightstudio.core

/**
 * Wall and heads travel on different roads (another controller, another Wi-Fi hop) and one of them is seen a little later.
 * The quicker one waits here, so that both arrive together.
 */
class FrameDelay<T : Any> {
    private val q = ArrayDeque<Pair<Long, T>>()

    /** Puts [v] (null = nothing is sent now) in and returns what is due: the newest one at least [ms] old.  Times in nanoseconds. */
    fun pass(now: Long, v: T?, ms: Int): T? {
        if (v == null) { q.clear(); return null }
        if (ms <= 0) { q.clear(); return v }
        q.addLast(now to v)
        val due = now - ms.coerceAtMost(MOST_MS) * 1_000_000L
        while (q.size > 1 && q[1].first <= due) q.removeFirst()
        return q.first().second
    }
    companion object { const val MOST_MS = 300 }
}
