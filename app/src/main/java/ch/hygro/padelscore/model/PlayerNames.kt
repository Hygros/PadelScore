package ch.hygro.padelscore.model

data class PlayerNames(
    val us1: String = "",
    val us2: String = "",
    val opponent1: String = "",
    val opponent2: String = ""
) {
    fun nameFor(slot: PlayerSlot): String = when (slot) {
        PlayerSlot.US_1 -> us1
        PlayerSlot.US_2 -> us2
        PlayerSlot.OPPONENT_1 -> opponent1
        PlayerSlot.OPPONENT_2 -> opponent2
    }

    /**
     * Unique short labels for the serve ball. Prefers initials, extends colliding names
     * to two characters, and uses the initial plus position number for identical names.
     */
    fun serveIndicatorLabels(): Map<PlayerSlot, String> {
        val slots = PlayerSlot.values()
        val used = mutableSetOf<String>()
        val result = mutableMapOf<PlayerSlot, String>()

        // Unnamed players keep their familiar positional markers and reserve them.
        for (slot in slots) {
            if (nameFor(slot).isBlank()) {
                val label = DEFAULT_INDICATORS.getValue(slot)
                result[slot] = label
                used += label
            }
        }

        val custom = slots.filter { nameFor(it).isNotBlank() }
        val initialFor = custom.associateWith { initialLabel(nameFor(it)) }
        val initialCounts = initialFor.values.groupingBy { it }.eachCount()
        val pending = mutableListOf<PlayerSlot>()
        for (slot in custom) {
            val initial = initialFor.getValue(slot)
            if (initialCounts.getValue(initial) == 1 && initial !in used) {
                result[slot] = initial
                used += initial
            } else {
                pending += slot
            }
        }

        val secondaryFor = pending.associateWith { secondLabel(nameFor(it)) }
        val secondaryCounts = secondaryFor.values.groupingBy { it }.eachCount()
        val stillPending = mutableListOf<PlayerSlot>()
        for (slot in pending) {
            val secondary = secondaryFor.getValue(slot)
            if (secondaryCounts.getValue(secondary) == 1 &&
                secondary != initialFor.getValue(slot) &&
                secondary !in used
            ) {
                result[slot] = secondary
                used += secondary
            } else {
                stillPending += slot
            }
        }

        for (slot in stillPending) {
            val initial = initialFor.getValue(slot)
            val position = slot.ordinal + 1
            var candidate = "$initial$position"
            var suffix = 1
            while (candidate in used) {
                suffix++
                candidate = "$initial$position$suffix"
            }
            result[slot] = candidate
            used += candidate
        }
        return result
    }

    private fun initialLabel(value: String): String {
        val name = value.trim()
        val codePoint = name.codePointAt(0)
        return String(Character.toChars(codePoint)).uppercase()
    }

    private fun secondLabel(value: String): String {
        val name = value.trim()
        val words = name.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size >= 2) {
            return initialLabel(words[0]) + initialLabel(words[1])
        }
        val count = name.codePointCount(0, name.length)
        if (count <= 1) return initialLabel(name)
        val end = name.offsetByCodePoints(0, 2)
        return name.substring(0, end).uppercase()
    }

    companion object {
        const val MAX_NAME_LENGTH = 14

        private val DEFAULT_INDICATORS = mapOf(
            PlayerSlot.US_1 to "I",
            PlayerSlot.US_2 to "P",
            PlayerSlot.OPPONENT_1 to "1",
            PlayerSlot.OPPONENT_2 to "2"
        )

        fun sanitize(value: String): String {
            return value
                .replace(Regex("[\\p{Cntrl}]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(MAX_NAME_LENGTH)
        }

        fun sanitized(
            us1: String,
            us2: String,
            opponent1: String,
            opponent2: String
        ): PlayerNames = PlayerNames(
            us1 = sanitize(us1),
            us2 = sanitize(us2),
            opponent1 = sanitize(opponent1),
            opponent2 = sanitize(opponent2)
        )
    }
}
