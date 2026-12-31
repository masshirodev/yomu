package dev.masshiro.yomu.core

/** What happened to the line on screen. */
sealed interface LineEvent {
	/** A line that wasn't there before; whatever was shown is over. */
	data class Appeared(val line: Reading) : LineEvent

	/** The line on screen has more text after what it had. */
	data class Grew(val line: Reading) : LineEvent

	/**
	 * Nearly the line on screen, in a reading not seen for it yet: read a little
	 * differently, or a new line one letter off. Nothing here can tell which.
	 */
	data class Reread(val line: Reading) : LineEvent

	/** The line on screen went, and nothing finished has replaced it. */
	data object Gone : LineEvent
}

/**
 * Turns a stream of readings into lines, each told once.
 *
 * A reading counts once it has come back twice, so text still being typed out
 * isn't taken half-way. A line on screen survives readings that wobble: a
 * blinking cursor inside the box changes what is read on some frames, and
 * taking each of those for a new line showed one still line twelve times in
 * eighteen seconds.
 */
class LineKeeper {
	private val recent = ArrayDeque<String>()
	private var shown: Reading? = null
	/** What the reader said for [shown]; [shown] itself may keep better letters from before. */
	private var shownText = ""
	/** Every reading told for the line on screen, so two that alternate are each told once at most. */
	private val told = HashSet<String>()
	private var misses = 0

	/** The player touched the game or left it: the next line is a new one, even if it reads the same. */
	fun forget() {
		recent.clear()
		end()
	}

	fun next(reading: Reading): LineEvent? {
		val text = reading.text
		val finished = settles(text)
		val line = shown ?: return if (finished) appear(reading) else null
		if (text == shownText) {
			misses = 0
			return null
		}
		val grew = grewInto(shownText, text)
		if (grew || near(shownText, text)) {
			misses = 0
			if (!finished || !told.add(text)) return null
			shownText = text
			val kept = if (grew && reading.rows.size > line.rows.size) keepLetters(line, reading) else reading
			shown = kept
			return if (grew) LineEvent.Grew(kept) else LineEvent.Reread(kept)
		}
		// One odd frame proves nothing; two in a row and the line is gone.
		if (++misses < 2) return null
		end()
		return if (finished) appear(reading) else LineEvent.Gone
	}

	private fun appear(reading: Reading): LineEvent {
		shown = reading
		shownText = reading.text
		told.add(shownText)
		return LineEvent.Appeared(reading)
	}

	private fun end() {
		shown = null
		shownText = ""
		told.clear()
		misses = 0
	}

	/**
	 * It came back: just now, or one reading ago with a wobble between, or a line
	 * whose cursor blinks on every other picture would never finish. Text being
	 * typed out only gets longer, so it never comes back.
	 */
	private fun settles(text: String): Boolean {
		val last = recent.lastOrNull()
		val back = text == last || (recent.size == 2 && text == recent.first() && near(text, recent.last()))
		recent.addLast(text)
		if (recent.size > 2) recent.removeFirst()
		return back && text.isNotEmpty()
	}

	companion object {
		/** The same line read a little differently: at most a quarter of its letters, and always at least one. */
		internal fun near(a: String, b: String): Boolean {
			val one = letters(a)
			val other = letters(b)
			return distance(one, other) <= maxOf(1, minOf(one.length, other.length) / 4) &&
				one.isEmpty() == other.isEmpty()
		}

		/**
		 * [after] is [before] and then more. A start read a little differently still
		 * counts when it is long enough to tell and ends the same: 笑った to 笑っていた
		 * differs in the last letter, and is another line.
		 */
		internal fun grewInto(before: String, after: String): Boolean {
			val old = letters(before)
			val new = letters(after)
			if (old.isEmpty() || new.length <= old.length) return false
			if (new.startsWith(old)) return true
			return old.length >= 4 && new[old.length - 1] == old.last() && near(old, new.take(old.length))
		}

		/**
		 * Surely one line read twice. In a line under eight letters [near] lets one
		 * letter differ, and はい and はいは are two lines as easily as one.
		 */
		internal fun same(a: String, b: String): Boolean =
			letters(a) == letters(b) || minOf(letters(a).length, letters(b).length) >= LONG && near(a, b)

		/** [grewInto], and the old line is long enough that a new one wouldn't happen to start with it. */
		internal fun surelyGrewInto(before: String, after: String) = letters(before).length >= LONG && grewInto(before, after)

		/** The line that was there, with more or slightly other text, and surely not another one. */
		fun goesOn(before: String, after: String) = same(before, after) || surelyGrewInto(before, after)

		private const val LONG = 8

		/** Punctuation is what the reader wavers on most, and it never makes another line. */
		private fun letters(text: String) = text.filter(Char::isLetterOrDigit)

		/** How many letters must be put in, taken out or changed to make one the other. */
		private fun distance(a: String, b: String): Int {
			var above = IntArray(b.length + 1) { it }
			for (i in a.indices) {
				val row = IntArray(b.length + 1)
				row[0] = i + 1
				for (j in b.indices)
					row[j + 1] = minOf(above[j + 1] + 1, row[j] + 1, above[j] + if (a[i] == b[j]) 0 else 1)
				above = row
			}
			return above[b.length]
		}

		/**
		 * A second row under the first makes the reader see the first anew, sometimes
		 * worse: a DS game's こ became に. What stands where it stood keeps its letter.
		 */
		private fun keepLetters(before: Reading, after: Reading): Reading {
			val old = before.glyphs
			return Reading(after.rows.map { row ->
				row.map { glyph -> old.find { it.at.samePlaceAs(glyph.at) }?.let { glyph.copy(text = it.text) } ?: glyph }
			})
		}
	}
}
