package app.mise.domain

/** A timer offered for a step, e.g. "bake 12–15 minutes" → 12 minutes. */
data class StepTimer(val seconds: Int, val label: String)

object Timers {
    private val DURATION = Regex(
        """(\d+(?:\.\d+)?)(?:\s*(?:-|–|—|to)\s*(\d+(?:\.\d+)?))?\s*(hours?|hrs?|minutes?|mins?|seconds?|secs?)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun find(stepText: String): List<StepTimer> = DURATION.findAll(stepText).mapNotNull { m ->
        val low = m.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
        val unit = m.groupValues[3].lowercase()
        val factor = when {
            unit.startsWith("h") -> 3600
            unit.startsWith("m") -> 60
            else -> 1
        }
        val seconds = (low * factor).toInt()
        if (seconds <= 0) null else StepTimer(seconds, m.value.trim())
    }.distinctBy { it.seconds }.toList()

    /** 754 → "12:34", 3725 → "1:02:05". */
    fun clock(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
