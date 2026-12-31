package dev.masshiro.yomu.core

/**
 * Where a line's words stand on the screen, and which one a finger means. The
 * middle of the fingertip decides; what is in no area is the game's.
 */
class WordMap private constructor(
	val words: List<Word>,
	val rows: List<Row>,
	/** How far apart the line's letters stand, which is how wide one is. */
	val letter: Int,
) {
	/** One row of the game's text that has a word in it. Its areas touch each other and fill [at]; its letters stand in [drawn]. */
	data class Row(val at: Box, val areas: List<Area>, val drawn: Box)

	/** Where a touch means word number [word], and where that word is drawn. */
	data class Area(val word: Int, val at: Box, val drawn: Box)

	val text get() = words.joinToString("") { it.surface }

	/** The words a card can open, in reading order. */
	private val open = words.indices.filter { words[it].lookupable }

	/** The word before (-1) or after (1); null at the ends. */
	fun beside(word: Int, step: Int): Int? = open.getOrNull(open.indexOf(word) + step)

	/** What a finger here means, and the row it is in; null when it means nothing of the line. */
	fun at(x: Int, y: Int): Pair<Row, Area>? = rows.firstNotNullOfOrNull { row ->
		row.areas.find { it.at.holds(x, y) }?.let { row to it }
	}

	/** Every piece of a word: one that the game wrapped has two. */
	fun drawn(word: Int): List<Box> = rows.flatMap { it.areas }.filter { it.word == word }.map { it.drawn }

	companion object {
		/** [reach] is how far above and below its letters a word can still be touched. */
		fun of(line: Reading, words: List<Word>, reach: Int): WordMap {
			val starts = words.runningFold(0) { at, word -> at + word.surface.length }
			var at = 0
			val rows = line.rows.map { row ->
				val pieces = ArrayList<Pair<Int, Box>>()
				for (glyph in row) {
					val word = starts.indexOfLast { it <= at }
					at += glyph.text.length
					val last = pieces.lastOrNull()
					if (last?.first == word) pieces[pieces.lastIndex] = word to last.second.around(glyph.at)
					else pieces += word to glyph.at
				}
				pieces
			}
			val spans = rows.map { pieces -> pieces.map { it.second }.reduce(Box::around) }
			return WordMap(
				words,
				rows.mapIndexedNotNull { index, pieces ->
					val span = spans[index]
					val above = spans.filter { it.bottom <= span.middle }.maxOfOrNull { it.bottom }
					val below = spans.filter { it.top >= span.middle }.minOfOrNull { it.top }
					val top = maxOf(span.top - reach, above?.let { (it + span.top) / 2 } ?: Int.MIN_VALUE)
					val bottom = minOf(span.bottom + reach, below?.let { (it + span.bottom) / 2 } ?: Int.MAX_VALUE)
					row(pieces.filter { words[it.first].lookupable }, words, Box(span.left, top, span.right, bottom), span)
				},
				letter(line),
			)
		}

		/** From one letter to the next, because a narrow letter's own box can be tighter than its place in the row. */
		private fun letter(line: Reading): Int {
			val steps = line.rows.flatMap { row -> row.zipWithNext { a, b -> b.at.left - a.at.left } }
				.ifEmpty { line.glyphs.map { it.at.width } }
			return steps.sorted().getOrElse(steps.size / 2) { 1 }.coerceAtLeast(1)
		}

		/** Punctuation has no area of its own: the words on each side meet in its middle. */
		private fun row(pieces: List<Pair<Int, Box>>, words: List<Word>, at: Box, span: Box): Row? {
			if (pieces.isEmpty()) return null
			val edges = pieces.zipWithNext { (before, left), (after, right) ->
				val middle = (left.right + right.left) / 2
				val apart = after - before > 1
				when {
					apart -> middle
					words[before].small && !words[after].small -> middle - left.width / 4
					words[after].small && !words[before].small -> middle + right.width / 4
					else -> middle
				}
			}
			val lefts = listOf(at.left) + edges
			val rights = edges + at.right
			return Row(at, pieces.mapIndexed { i, (word, drawn) -> Area(word, Box(lefts[i], at.top, rights[i], at.bottom), drawn) }, span)
		}

		/** A one-letter particle: beside a longer word, a touch near its edge was more likely for that word. */
		private val Word.small get() = pos == "助詞" && surface.length == 1

		private val Box.middle get() = (top + bottom) / 2
	}
}
