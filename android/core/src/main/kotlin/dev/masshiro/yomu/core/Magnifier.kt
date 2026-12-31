package dev.masshiro.yomu.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The row under a finger, enlarged, from when a hold begins until it ends. It
 * follows the finger sideways and keeps its height, above the text, so it
 * doesn't jump from row to row. [unit] is one dp in pixels, [text] how much
 * larger than usual the phone's own text is set.
 */
class Magnifier(map: WordMap, private val screen: Box, private val unit: Float, text: Float, fromX: Int) {
	/**
	 * What it shows, lying at [at]: the game enlarged [zoom] times, with the place
	 * [x], [y] of the screen in its middle. [word] is what letting go would open,
	 * null for nothing, and [frame] goes around it.
	 */
	data class Shown(val word: Int?, val at: Box, val x: Float, val y: Float, val zoom: Float, val frame: Box)

	/** Letters are never made smaller than the game has them. */
	private val letter = max((48 * text).coerceIn(48f, 64f) * unit, map.letter.toFloat())
	private val zoom = letter / map.letter
	private val height = (letter * 3 / 2).roundToInt() + px(12)

	/** On a narrow screen it stays short enough to still follow the finger. */
	private val width = min((letter * 23 / 4).roundToInt() + px(72), screen.width - px(69))

	private val above = map.rows.first().drawn.top - px(26) - height
	private val fits = above >= screen.top + px(4)
	private val top = if (fits) above else min(map.rows.last().drawn.bottom + px(26), screen.bottom - px(4) - height)

	/** Under the text a hand is in the way: there it opens on the side with more room. */
	private val aside = when {
		fits -> 0
		fromX - screen.left < screen.right - fromX -> px(36) + width / 2
		else -> -px(36) - width / 2
	}

	private var shown: Shown? = null

	/** The finger is here now. Away from the text it stays as it was, with no word. */
	fun move(map: WordMap, x: Int, y: Int): Shown? {
		val (row, area) = map.at(x, y) ?: return shown?.copy(word = null).also { shown = it }
		val left = (x + aside - width / 2).coerceIn(screen.left + px(12), screen.right - px(12) - width)
		// It stops at the row's ends, with a little of what is beside them.
		val inside = (width / 2 - letter * 4 / 5) / zoom
		val first = row.drawn.left + inside
		val last = row.drawn.right - inside
		val middle = if (first > last) (first + last) / 2 else x.toFloat().coerceIn(first, last)
		val at = Box(left, top, left + width, top + height)
		fun across(place: Int) = left + width / 2 + ((place - middle) * zoom).roundToInt()
		// Its line stands beside the letters, not on them.
		val out = px(3)
		val margin = (height - letter.roundToInt() - px(12)) / 2
		return Shown(
			area.word, at, middle, (row.drawn.top + row.drawn.bottom) / 2f, zoom,
			Box(across(area.drawn.left) - out, at.top + margin, across(area.drawn.right) + out, at.bottom - margin),
		).also { shown = it }
	}

	private fun px(dp: Int) = (dp * unit).roundToInt()
}
