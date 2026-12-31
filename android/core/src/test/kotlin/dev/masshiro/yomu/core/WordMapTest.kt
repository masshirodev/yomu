package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals

class WordMapTest {
	private fun word(surface: String, pos: String = "名詞") = Word(surface, surface, null, pos, pos != "記号")

	/** Letters 40 wide and 40 high, from the left edge. */
	private fun row(text: String, top: Int) = text.mapIndexed { i, letter -> Glyph("$letter", Box(i * 40, top, i * 40 + 40, top + 40)) }

	private val words = listOf(
		word("「", "記号"), word("昨日"), word("の", "助詞"), word("約束"), word("、", "記号"), word("覚え"), word("は", "助詞"), word("ね", "助詞"), word("」", "記号"),
	)
	private val map = WordMap.of(Reading(listOf(row("「昨日の約束、覚", 100), row("えはね」", 160))), words, 26)

	@Test
	fun `a row's areas touch each other and take in the punctuation`() {
		val first = map.rows[0]
		// Up by the reach, down to halfway between the rows.
		assertEquals(Box(0, 74, 320, 150), first.at)
		assertEquals(listOf(1 to (0 to 130), 2 to (130 to 150), 3 to (150 to 260), 5 to (260 to 320)), first.areas.map { it.word to (it.at.left to it.at.right) })
		assertEquals(Box(40, 100, 120, 140), first.areas[0].drawn)
	}

	@Test
	fun `a particle gives up a quarter to a longer word, not to another particle`() {
		val second = map.rows[1]
		assertEquals(Box(0, 150, 160, 226), second.at)
		assertEquals(listOf(5 to (0 to 50), 6 to (50 to 80), 7 to (80 to 160)), second.areas.map { it.word to (it.at.left to it.at.right) })
	}

	@Test
	fun `a word the game wrapped is one word in two places`() {
		assertEquals(listOf(Box(280, 100, 320, 140), Box(0, 160, 40, 200)), map.drawn(5))
	}

	@Test
	fun `goes from word to word across the rows and stops at the ends`() {
		assertEquals(2, map.beside(1, 1))
		assertEquals(5, map.beside(3, 1))
		assertEquals(3, map.beside(5, -1))
		assertEquals(null, map.beside(1, -1))
		assertEquals(null, map.beside(7, 1))
	}

	@Test
	fun `a row with no word in it is the game's`() {
		val map = WordMap.of(Reading(listOf(row("……", 100), row("昨日", 300))), listOf(word("……", "記号"), word("昨日")), 26)
		assertEquals(listOf(Box(0, 274, 80, 366)), map.rows.map { it.at })
	}
}
