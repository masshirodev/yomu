package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** One dp is one pixel here, and the numbers are the drawing's own (boards 21 and 26). */
class MagnifierTest {
	private val unfolded = Box(0, 0, 823, 707)

	/** 「ねえ、昨日の約束、ちゃんと覚えてる？」 and a second row, in letters of [size]. */
	private fun map(left: Int, top: Int, size: Int = 15, step: Int = 24): WordMap {
		val words = listOf("「", "ねえ", "、", "昨日", "の", "約束", "、", "ちゃんと", "覚えてる", "？」", "誰も", "いない")
			.map { Word(it, it, null, if (it in "「、？」") "記号" else "名詞", it !in "「、？」") }
		fun row(text: String, top: Int) = text.mapIndexed { i, c -> Glyph("$c", Box(left + i * size, top, left + (i + 1) * size, top + size)) }
		return WordMap.of(Reading(listOf(row("「ねえ、昨日の約束、ちゃんと覚えてる？」", top), row("誰もいない", top + step))), words, 10)
	}

	private val map = map(185, 375)
	private fun over(map: WordMap = this.map, x: Int, y: Int = 382, screen: Box = unfolded, text: Float = 1f) =
		Magnifier(map, screen, 1f, text, x).move(map, x, y)!!

	@Test
	fun `opens above the text with the finger under its middle`() {
		val shown = over(x = 425)
		assertEquals(Box(251, 265, 599, 349), shown.at)
		assertEquals(3.2f, shown.zoom)
		assertEquals(425f to 382.5f, shown.x to shown.y)
		assertEquals(8, shown.word)
		// 覚えてる, four letters of 48, and 60 high.
		assertEquals(Box(326, 277, 524, 337), shown.frame)
	}

	@Test
	fun `the row stops at its first and last letter`() {
		val first = over(x = 205)
		assertEquals(Box(31, 265, 379, 349), first.at)
		assertEquals(185 - 12f, first.x - 174 / 3.2f, 0.1f)
		// ねえ is where the row has it, not under the finger.
		assertEquals(38 + 48 - 3, first.frame.left - first.at.left, "after one letter and the margin")
		assertEquals(485 + 12f, over(x = 484).x + 174 / 3.2f, 0.1f)
	}

	@Test
	fun `a row shorter than it stands in the middle`() {
		val shown = over(x = 190, y = 407)
		assertEquals(185 + 75 / 2f, shown.x)
		assertEquals(10, shown.word)
		assertEquals(406.5f, shown.y)
	}

	@Test
	fun `keeps its height from row to row and stays when the finger leaves the text`() {
		val lens = Magnifier(map, unfolded, 1f, 1f, 300)
		assertNull(lens.move(map, 700, 600), "it never was on the text")
		val before = lens.move(map, 215, 382)!!
		val after = lens.move(map, 215, 406)!!
		assertEquals(before.at, after.at)
		assertEquals(after.copy(word = null), lens.move(map, 700, 430))
		assertEquals(before, lens.move(map, 215, 382))
	}

	@Test
	fun `larger with large text, and never over the screen's edge`() {
		val shown = over(x = 215, text = 2f)
		assertEquals(Box(12, 241, 452, 349), shown.at)
		assertEquals(64 / 15f, shown.zoom)
		assertEquals(76, shown.frame.height)
		assertEquals(823 - 12, over(map(500, 375), x = 790).at.right)
	}

	@Test
	fun `narrower on a narrow screen`() {
		assertEquals(Box(12, 145, 312, 229), over(map(24, 255), x = 60, y = 262, screen = Box(0, 0, 369, 905)).at)
	}

	@Test
	fun `text at the top of the screen has it below, away from the finger`() {
		val high = map(185, 40)
		assertEquals(Box(251, 105, 599, 189), over(high, x = 215, y = 47).at)
		assertEquals(Box(41, 105, 389, 189), over(map(300, 40), x = 425, y = 47).at)
		// No room there either: as low as it goes.
		assertEquals(150 - 4, over(high, x = 215, y = 47, screen = Box(0, 0, 823, 150)).at.bottom)
	}

	@Test
	fun `letters larger than its own stay as large as they are`() {
		val shown = over(map(100, 375, size = 80, step = 120), x = 200, y = 400)
		assertEquals(1f, shown.zoom)
		assertEquals(132, shown.at.height)
	}

	@Test
	fun `one letter alone is as wide as its own box`() {
		val map = WordMap.of(Reading(listOf(listOf(Glyph("東", Box(100, 300, 130, 330))))), listOf(Word("東", "東", null, "名詞", true)), 10)
		assertEquals(30, map.letter)
		assertEquals(1.6f, over(map, x = 110, y = 310).zoom)
	}
}
