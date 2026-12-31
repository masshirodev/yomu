package dev.masshiro.yomu.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Places as ML Kit gave them, for text drawn where the test says. */
class SpacingTest {
	private fun touching(text: String, left: Int, vararg widths: Int): List<Glyph> {
		val lefts = widths.runningFold(left, Int::plus)
		return text.mapIndexed { i, letter -> Glyph("$letter", Box(lefts[i], 100, lefts[i + 1], 170)) }
	}

	/** How far each letter is from its true place, in parts of a letter. */
	private fun off(row: List<Glyph>, left: Int, step: Double, at: (Int) -> Int = { it }) =
		row.mapIndexed { i, glyph -> abs(glyph.at.left - (left + at(i) * step)) / step }.max()

	private val window = touching("窓の外では、まだ静かに雨が降っていた。", 202, 98, 73, 73, 74, 46, 73, 100, 73, 73, 74, 73, 73, 73, 73, 67, 67, 73, 53, 25)

	@Test
	fun `letters that touch are put back in even steps`() {
		assertTrue(off(window, 202, 72.5) > 0.3, "as the reader has them")
		val back = spaced(window)
		assertTrue(off(back, 202, 72.5) < 0.17, "${off(back, 202, 72.5)}")
		assertEquals(202 to 1536, back.first().at.left to back.last().at.right)
		assertTrue(back.zipWithNext().all { (a, b) -> a.at.right == b.at.left })

		// The same drawn text that came back exact another time: letters 56 apart from 302.
		assertTrue(off(spaced(touching("昔の学校の", 304, 75, 53, 57, 53, 32)), 304, 56.0) < 0.13)
	}

	@Test
	fun `letters with room between them are left alone`() {
		val exact = listOf(304 to 352, 362 to 406, 416 to 464, 470 to 522, 530 to 574).mapIndexed { i, (left, right) -> Glyph("昔の学校の"[i].toString(), Box(left, 0, right, 52)) }
		assertEquals(exact, spaced(exact))
	}

	@Test
	fun `a run begins again after a space`() {
		val exact = Glyph("ど", Box(24, 100, 50, 170))
		val row = listOf(exact) + touching("昔の学校の", 304, 75, 53, 57, 53, 32)
		assertEquals(listOf(exact) + spaced(row.drop(1)), spaced(row))
	}

	@Test
	fun `one letter read as two doesn't move the rest away`() {
		// The ninth and tenth are one letter in the game.
		val row = touching("昔の学校の昔の学校の昔の学校の", 0, 56, 40, 40, 40, 40, 40, 40, 40, 24, 16, 40, 40, 40, 40, 24)
		val back = spaced(row)
		assertTrue(off(back.drop(10), 0, 40.0) { it + 9 } < 0.05, "$back")
	}

	@Test
	fun `other writing and short runs are left alone`() {
		val latin = touching("wide open", 0, 30, 10, 20, 20, 10, 20, 20, 20, 20)
		assertEquals(latin, spaced(latin))
		val two = touching("学校", 0, 60, 40)
		assertEquals(two, spaced(two))
	}

	@Test
	fun `a last letter keeps some width`() {
		val back = spaced(touching("昔の学校", 0, 40, 40, 40, 2))
		assertTrue(back.last().at.width >= 2 && back.last().at.left < back.last().at.right)
	}

	@Test
	fun `a reading has them put back`() {
		assertEquals(spaced(window), Reading.of(listOf(window)).rows.single())
	}
}
