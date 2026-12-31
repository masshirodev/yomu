package dev.masshiro.yomu.core

/** A line as yomu is told of it. */
data class ReadLine(
	/** The phone's own, so that yomu knows a line sent twice. */
	val id: String,
	val text: String,
	/** When it had settled on the screen, by the phone's clock. */
	val at: Long,
	/** How long it was read, once that is known. */
	val readMs: Long? = null,
)

/** A word whose card was opened. */
data class Lookup(val id: String, val lemma: String, val surface: String, val pos: String, val at: Long)

/**
 * What one game's reader read, for yomu's history: which readings are one line,
 * and how long each was read.
 *
 * A line's time runs until the next line settles, as it does on the computer,
 * and stands still while yomu is paused, a box is being marked or the game isn't
 * in front. Where a reading may be the old line or a new one, it is a new one: a
 * line too many is a smaller loss than a line that is missing. The same words
 * coming back with nothing else read in between are the old line, because then
 * nothing would be lost but the count.
 *
 * Every [Keeps] call replaces what was kept of that line. `now` is a clock that
 * only runs forward.
 */
class Journal(private val keeps: Keeps, private val newId: () -> String, private val clock: () -> Long) {
	interface Keeps {
		/** [due]: yomu can have it. Until then more may be said of it. */
		fun line(line: ReadLine, due: Boolean)
		fun lookup(line: ReadLine, lookup: Lookup)
	}

	private var line: ReadLine? = null
	/** The line's latest reading, which its words are made of. */
	private var latest = ""
	private var onScreen = false
	/** Something else was read since the line went. */
	private var over = false

	private var read = 0L
	/** Since when time runs; null while nothing is being read. */
	private var since: Long? = null

	/** Every reading, before what [LineKeeper] made of it. */
	fun saw(text: String) {
		if (!onScreen && text.isNotEmpty() && !comesBack(text)) over = true
	}

	fun told(event: LineEvent, now: Long) {
		when (event) {
			is LineEvent.Appeared -> {
				val text = event.line.text
				if (onScreen || over || !comesBack(text)) begin(text, now)
				else {
					onScreen = true
					if (LineKeeper.same(latest, text)) latest = text else grow(text)
				}
			}
			is LineEvent.Grew -> grow(event.line.text)
			is LineEvent.Reread -> {
				val text = event.line.text
				if (LineKeeper.same(latest, text)) latest = text else begin(text, now)
			}
			LineEvent.Gone -> {
				onScreen = false
				over = true
			}
		}
	}

	/** The line may be over: a touch on the game, or yomu stopped looking. */
	fun lost() {
		onScreen = false
	}

	fun looked(word: Word) {
		val line = line ?: return
		// The word is in the latest reading, which can differ from the first.
		val seen = line.copy(text = latest)
		this.line = seen
		keeps.lookup(seen, Lookup(newId(), word.lemma, word.surface, word.pos, clock()))
	}

	/** Nothing is read from now on, until [back]. */
	fun away(now: Long) {
		if (since == null) return
		stopClock(now)
		since = null
		finish()
	}

	fun back(now: Long) {
		if (since == null) since = now
	}

	private fun comesBack(text: String) = line != null && (LineKeeper.same(latest, text) || LineKeeper.surelyGrewInto(latest, text))

	private fun begin(text: String, now: Long) {
		stopClock(now)
		finish()
		read = 0
		onScreen = true
		over = false
		latest = text
		line = ReadLine(newId(), text, clock()).also { keeps.line(it, due = false) }
	}

	private fun grow(text: String) {
		latest = text
		line = line?.copy(text = text)?.also { keeps.line(it, due = false) }
	}

	private fun stopClock(now: Long) {
		since?.let { read += now - it }
		since = now
	}

	private fun finish() {
		line = line?.copy(readMs = read)?.also { keeps.line(it, due = true) }
	}
}
