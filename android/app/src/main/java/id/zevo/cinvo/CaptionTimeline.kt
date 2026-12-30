package id.zevo.cinvo

/** A generated caption is bound to a particular playback session, never just an episode number. */
internal data class GeneratedCaption(val startMs: Long, val endMs: Long, val text: String)

/** Small, bounded timeline; stale inference results are rejected when a new session begins. */
internal class CaptionTimeline(private val limit: Int = 500) {
    init { require(limit > 0) }
    private var generation = 0L
    private val cues = mutableListOf<GeneratedCaption>()

    @Synchronized fun reset(): Long {
        generation++
        cues.clear()
        return generation
    }

    @Synchronized fun add(session: Long, cue: GeneratedCaption): Boolean {
        if (session != generation || cue.startMs < 0 || cue.endMs <= cue.startMs || cue.text.isBlank() || cue.text.length > 1000) return false
        val existing = cues.indexOfFirst { it.startMs == cue.startMs && it.endMs == cue.endMs }
        if (existing >= 0) cues.removeAt(existing)
        cues.add(cue.copy(text = cue.text.trim()))
        cues.sortWith(compareBy<GeneratedCaption> { it.startMs }.thenBy { it.endMs })
        while (cues.size > limit) cues.removeAt(0)
        return true
    }

    @Synchronized fun first(): GeneratedCaption? = cues.firstOrNull()

    /** Start inclusive, end exclusive. Most recently starting overlapping cue takes precedence. */
    @Synchronized fun at(positionMs: Long): GeneratedCaption? =
        cues.asReversed().firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }
}
