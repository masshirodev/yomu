package dev.masshiro.yomu.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The empty space around a game: the plain bands beside or under its picture,
 * less any button drawn on them. Told from the picture alone, because neither a
 * game nor an emulator can be asked.
 */
class Room private constructor(
	private val width: Int,
	private val height: Int,
	private val cell: Int,
	private val free: BooleanArray,
) {
	private val columns = width / cell
	private val rows = height / cell

	/**
	 * The empty place for a panel: [width] wide or as near as there is, never
	 * under [narrowest], and [height] high. Under the text when there is room
	 * there, else wherever is widest and then nearest to it, and never on [taken].
	 * Null when nothing fits.
	 */
	fun place(width: Int, narrowest: Int, height: Int, text: Box, margin: Int, taken: Box? = null): Box? {
		val best = rectangles(taken)
			.map { Box(it.left + margin, it.top + margin, it.right - margin, it.bottom - margin) }
			.filter { it.width >= narrowest && it.height >= height }
			.minWithOrNull(
				compareBy(
					{ if (it.top >= text.bottom && it.within(Box(text.left, it.top, text.right, it.bottom)) != null) 0 else 1 },
					{ -min(it.width, width) },
					{ gap(it, text) },
				),
			) ?: return null
		val wide = min(best.width, width)
		val left = text.left.coerceIn(best.left, best.right - wide)
		val top = (if (best.top >= text.bottom) best.top else text.top).coerceIn(best.top, best.bottom - height)
		return Box(left, top, left + wide, top + height)
	}

	/**
	 * Where the game's own picture is: the largest piece that isn't empty, so the
	 * buttons drawn beside it don't count. Null when all is empty.
	 */
	val game: Box?
		get() {
			val seen = free.copyOf()
			var most = 0
			var largest: Box? = null
			for (start in seen.indices) {
				if (seen[start]) continue
				seen[start] = true
				val piece = ArrayDeque(listOf(start))
				var at = 0
				var around = square(start)
				while (at < piece.size) {
					val here = piece[at++]
					around = around.around(square(here))
					beside(here, columns, seen.size) { if (!seen[it]) { seen[it] = true; piece += it } }
				}
				if (piece.size > most) {
					most = piece.size
					largest = around
				}
			}
			return largest
		}

	private fun square(at: Int): Box {
		val left = at % columns * cell
		val top = at / columns * cell
		// The last square of a row or column takes in what is left over there.
		return Box(
			left,
			top,
			if (left / cell == columns - 1) width else left + cell,
			if (top / cell == rows - 1) height else top + cell,
		)
	}

	/** Every empty rectangle that can't be made larger, in the picture's pixels. */
	private fun rectangles(taken: Box?): Set<Box> {
		val found = HashSet<Box>()
		val tall = IntArray(columns)
		for (row in 0 until rows) {
			for (column in 0 until columns) tall[column] = 
				if (free[row * columns + column] && (taken == null || square(row * columns + column).within(taken) == null)) tall[column] + 1 else 0
			for (column in 0 until columns) {
				val high = tall[column]
				if (high == 0) continue
				var left = column
				while (left > 0 && tall[left - 1] >= high) left--
				var right = column + 1
				while (right < columns && tall[right] >= high) right++
				found += Box(left * cell, (row + 1 - high) * cell, right * cell, (row + 1) * cell)
			}
		}
		return found
	}

	private fun gap(a: Box, b: Box) =
		max(0, max(a.left - b.right, b.left - a.right)) + max(0, max(a.top - b.bottom, b.top - a.bottom))

	companion object {
		/** Looks at a picture in squares of [cell] pixels; [pixel] gives the colour at a place in it. */
		fun of(width: Int, height: Int, cell: Int, pixel: (x: Int, y: Int) -> Int): Room {
			val columns = width / cell
			val rows = height / cell
			val plain = arrayOfNulls<Int>(columns * rows)
			for (row in 0 until rows) for (column in 0 until columns) {
				plain[row * columns + column] = onlyColour(column * cell, row * cell, cell, pixel)
			}
			// It has to reach the edge of the screen: a plain wall in the game doesn't.
			val edge = plain.indices.filter {
				val row = it / columns
				val column = it % columns
				row == 0 || column == 0 || row == rows - 1 || column == columns - 1
			}
			// The darkest of what there is much of: a flat button at the edge can be larger than the band left bare.
			val background = edge.mapNotNull { plain[it] }.filter(::dark).groupingBy { it }.eachCount()
				.filter { it.value * 50 >= edge.size }.minByOrNull { apart(it.key, 0) }?.key
			val free = BooleanArray(plain.size)
			if (background != null) {
				val next = ArrayDeque(edge)
				while (next.isNotEmpty()) {
					val at = next.removeFirst()
					val colour = plain[at]
					if (free[at] || colour == null || apart(colour, background) > ALIKE) continue
					free[at] = true
					beside(at, columns, plain.size) { next += it }
				}
			}
			return Room(width, height, cell, free)
		}

		private inline fun beside(at: Int, columns: Int, size: Int, each: (Int) -> Unit) {
			val column = at % columns
			if (column > 0) each(at - 1)
			if (column < columns - 1) each(at + 1)
			if (at >= columns) each(at - columns)
			if (at < size - columns) each(at + columns)
		}

		private fun onlyColour(left: Int, top: Int, cell: Int, pixel: (Int, Int) -> Int): Int? {
			val first = pixel(left, top)
			for (at in 0 until (cell / STEP) * (cell / STEP)) {
				val x = left + at % (cell / STEP) * STEP
				val y = top + at / (cell / STEP) * STEP
				if (apart(first, pixel(x, y)) > ALIKE) return null
			}
			return first and 0xFFFFFF
		}

		/** Bars are black. A bright or coloured edge is the game's own picture. */
		private fun dark(colour: Int) = apart(colour, 0) <= DARK

		private fun apart(a: Int, b: Int) = max(
			abs((a shr 16 and 255) - (b shr 16 and 255)),
			max(abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255))),
		)

		/** Close enough to see a gamepad's faint outline, and small enough to be quick. */
		private const val STEP = 2
		private const val ALIKE = 6
		private const val DARK = 24
	}
}
