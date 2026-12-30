package dev.masshiro.yomu.core

/** What one look at the game came to. */
sealed interface Look {
	/** The box was read. The reading may be empty: no text is there right now. */
	data class Read(val reading: Reading) : Look

	/** The whole picture is one flat colour: a fade, or a game Android gives no picture of. */
	data object Flat : Look

	/** The marked box is outside the game's window. */
	data object BoxOutside : Look

	/** The game told Android not to let anyone take its picture. */
	data object Refused : Look

	/** Android gave no picture, for [why]. */
	data class Failed(val why: String) : Look
}

enum class Trouble { REFUSED, ONLY_BLACK, BOX_OUTSIDE, NO_PICTURE }

/**
 * Tells a game that can't be read from one that merely isn't showing anything
 * now. A fade to black and one failed picture are ordinary; a game that stays
 * one colour and has never shown a word is not. An icon while it opens is no word.
 */
class Sight {
	var trouble: Trouble? = null
		private set
	private var seen = false
	private var since: Long? = null

	fun next(look: Look, now: Long): Trouble? {
		val patience = when (look) {
			is Look.Read -> null
			Look.Flat -> if (seen) null else FLAT_FOR
			Look.Refused, Look.BoxOutside -> 0L
			is Look.Failed -> FAILING_FOR
		}
		if (look is Look.Read && look.reading.text.isNotEmpty()) seen = true
		if (patience == null) {
			since = null
			trouble = null
			return null
		}
		val start = since ?: now.also { since = it }
		if (now - start >= patience) {
			trouble = when (look) {
				Look.Refused -> Trouble.REFUSED
				Look.BoxOutside -> Trouble.BOX_OUTSIDE
				Look.Flat -> Trouble.ONLY_BLACK
				else -> Trouble.NO_PICTURE
			}
		}
		return trouble
	}

	private companion object {
		/** Long enough for a game's own opening fades. */
		const val FLAT_FOR = 10_000L
		const val FAILING_FOR = 3_000L
	}
}
