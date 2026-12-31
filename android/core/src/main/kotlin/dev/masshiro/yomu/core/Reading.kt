package dev.masshiro.yomu.core

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A place, in pixels. Right and bottom are just outside it. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
	val width get() = right - left
	val height get() = bottom - top

	fun holds(x: Int, y: Int) = x in left until right && y in top until bottom

	/** The part both hold; null when they don't touch. */
	fun within(other: Box): Box? =
		Box(max(left, other.left), max(top, other.top), min(right, other.right), min(bottom, other.bottom))
			.takeIf { it.width > 0 && it.height > 0 }

	fun around(other: Box) =
		Box(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))

	fun shifted(dx: Int, dy: Int) = Box(left + dx, top + dy, right + dx, bottom + dy)

	/** Moved back into [whole] where it reaches out of it, and cut only where it is larger. */
	fun inside(whole: Box): Box {
		val wide = min(width, whole.width)
		val high = min(height, whole.height)
		val x = left.coerceIn(whole.left, whole.right - wide)
		val y = top.coerceIn(whole.top, whole.bottom - high)
		return Box(x, y, x + wide, y + high)
	}

	/** How far their middles are apart. */
	fun apart(other: Box) = hypot((left + right - other.left - other.right) / 2f, (top + bottom - other.top - other.bottom) / 2f)

	/** At least half of the ground the two cover is shared. */
	fun samePlaceAs(other: Box): Boolean {
		val shared = within(other)?.area ?: return false
		return shared * 2 >= area + other.area - shared
	}

	private val area get() = width.toLong() * height
}

/** One character and where it stands. Taps, the underline and the magnifier all rest on the place. */
data class Glyph(val text: String, val at: Box)

/** What was read, as it was laid out: rows from the top, each from the left. */
data class Reading(val rows: List<List<Glyph>>) {
	val glyphs get() = rows.flatten()

	/** All of it on one line: a new row is only where the game wrapped the text. */
	val text get() = glyphs.joinToString("") { it.text }

	/** The same reading with every place moved, from the picture's pixels to the screen's. */
	fun moved(to: (Box) -> Box) = Reading(rows.map { row -> row.map { it.copy(at = to(it.at)) } })

	companion object {
		val NOTHING = Reading(emptyList())

		/** The rows as the reader found them, put in order, without the small readings over kanji. */
		fun of(found: List<List<Glyph>>): Reading {
			val rows = found.filter { it.isNotEmpty() }.map { Row(spaced(it)) }
			return Reading(rows.filterNot { small -> rows.any { small.sitsOver(it) } }.sorted().map { it.glyphs })
		}
	}
}

private class Row(val glyphs: List<Glyph>) : Comparable<Row> {
	private val at = glyphs.map { it.at }.reduce(Box::around)
	// The reader gives a character its row's height, so a slanted row is taller than its letters.
	private val height = glyphs.map { it.at.height }.sorted()[glyphs.size / 2]

	/**
	 * Furigana over [big]. Measured, the reader reports it at 0.45 to 0.58 of its
	 * kanji's height, touching or nearly touching the row under it. A speaker's
	 * name is close to full size, and stands further off.
	 */
	fun sitsOver(big: Row): Boolean {
		val gap = big.at.top - at.bottom
		return height * 3 < big.height * 2 &&
			gap in -big.height / 2..big.height / 2 &&
			at.left >= big.at.left - big.height / 2 && at.right <= big.at.right + big.height / 2
	}

	/** Two pieces of one row stand side by side: the left one is first, however their tops differ. */
	override fun compareTo(other: Row) =
		if (at.bottom <= other.middle || other.at.bottom <= middle) at.top.compareTo(other.at.top)
		else at.left.compareTo(other.at.left)

	private val middle get() = (at.top + at.bottom) / 2
}
