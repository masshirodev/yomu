package dev.masshiro.yomu.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A row's letters, put back where they stand. The reader has two ways of placing
 * them. When it is sure, each box is tight around its letter. Otherwise the boxes
 * touch each other and all but the first begin too far right, by 0.3 to 0.5 of a
 * letter in every row measured: the front of each word would belong to the word
 * before it. Those runs are walked again in even steps from their first letter.
 */
internal fun spaced(row: List<Glyph>): List<Glyph> {
	val runs = ArrayList<MutableList<Glyph>>()
	for (glyph in row) {
		val before = runs.lastOrNull()?.last()
		if (before != null && abs(glyph.at.left - before.at.right) <= 1) runs.last() += glyph else runs += mutableListOf(glyph)
	}
	return runs.flatMap(::walked)
}

private fun walked(run: List<Glyph>): List<Glyph> {
	// Only full-width letters stand in even steps.
	if (run.size < 3 || run.count { it.text.first() > '\u2E7F' } * 2 <= run.size) return run
	val middle = run.map { it.at.width }.sorted()[run.size / 2]
	// The first is too wide and the last too narrow; so is what stands beside punctuation.
	val step = run.map { it.at.width }.filter { abs(it - middle) * 4 <= middle }.average()
	val shift = (run.first().at.width - step).coerceIn(0.0, step / 2)
	val lefts = ArrayList<Double>()
	for (glyph in run) {
		val said = glyph.at.left.toDouble()
		val next = lefts.lastOrNull()?.plus(step) ?: said
		// Past what was said, there was a narrow letter, or one that was read as two:
		// the steps begin again from here, or everything after it would be off.
		lefts += if (next > said + step / 6) said - shift else maxOf(next, said - step / 2)
	}
	return run.mapIndexed { i, glyph ->
		val left = lefts[i].roundToInt()
		val right = lefts.getOrNull(i + 1)?.roundToInt() ?: maxOf(glyph.at.right, left + (step / 4).roundToInt())
		glyph.copy(at = glyph.at.copy(left = left, right = right))
	}
}
