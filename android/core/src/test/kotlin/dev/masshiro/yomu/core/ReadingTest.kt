package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A row of text as the reader gives it: each character as tall as the row, and [size] wide. */
internal fun row(text: String, left: Int = 0, top: Int = 0, size: Int = 40) =
	text.mapIndexed { i, c -> Glyph("$c", Box(left + i * size, top, left + (i + 1) * size, top + size)) }

internal fun reading(vararg rows: String) =
	Reading.of(rows.mapIndexed { i, text -> row(text, top = i * 80) })

class ReadingTest {
	@Test
	fun `rows are one line of text`() {
		assertEquals("古い塔の鐘が鳴り、響き渡る。", reading("古い塔の鐘が鳴り、", "響き渡る。").text)
		assertEquals("", Reading.NOTHING.text)
	}

	@Test
	fun `rows come from the top, whatever order they were found in`() {
		assertEquals("上の段下の段", Reading.of(listOf(row("下の段", top = 80), emptyList(), row("上の段"))).text)
	}

	@Test
	fun `one row found in two pieces reads left to right though the second stands higher`() {
		val pieces = listOf(row("鳴り響く", left = 200, top = 0), row("古い鐘が", top = 6), row("塔の上で", top = 80))
		assertEquals("古い鐘が鳴り響く塔の上で", Reading.of(pieces).text)
	}

	// Sizes and places as ML Kit gave them for drawn furigana, at two sizes of letters.
	@Test
	fun `the small readings over kanji are not text`() {
		val small = Reading.of(
			listOf(
				listOf(Glyph("ふ", Box(51, 34, 76, 51)), Glyph("る", Box(76, 34, 87, 51))),
				row("古い塔の鐘が", left = 42, top = 56, size = 38),
				listOf(Glyph("わ", Box(121, 109, 138, 127)), Glyph("た", Box(142, 109, 158, 127))),
				row("響き渡る音が", left = 42, top = 132, size = 38),
			),
		)
		assertEquals("古い塔の鐘が響き渡る音が", small.text)
		val large = Reading.of(
			listOf(
				listOf(Glyph("わ", Box(140, 114, 188, 144)), Glyph("た", Box(189, 113, 213, 143))),
				row("響き渡る音が", left = 42, top = 149, size = 52),
			),
		)
		assertEquals("響き渡る音が", large.text)
	}

	@Test
	fun `a name a little smaller than the words, or small text elsewhere, stays`() {
		assertEquals("鐘守古い塔", Reading.of(listOf(row("鐘守", size = 32), row("古い塔", top = 50))).text)
		val far = listOf(row("鐘守", size = 20), row("古い塔", top = 90))
		assertEquals("鐘守古い塔", Reading.of(far).text)
		val under = listOf(row("古い塔"), row("注", top = 42, size = 20))
		assertEquals("古い塔注", Reading.of(under).text)
		val left = listOf(row("注", left = 0, top = 20, size = 20), row("古い塔", left = 200, top = 42))
		assertEquals("注古い塔", Reading.of(left).text)
		val right = listOf(row("注", left = 400, top = 20, size = 20), row("古い塔", left = 200, top = 42))
		assertEquals("注古い塔", Reading.of(right).text)
	}

	@Test
	fun `every character moves with its place`() {
		val moved = reading("塔").moved { Box(it.left + 5, it.top + 7, it.right + 5, it.bottom + 7) }
		assertEquals(listOf(Glyph("塔", Box(5, 7, 45, 47))), moved.glyphs)
	}

	@Test
	fun `boxes meet, join and match`() {
		val box = Box(0, 0, 100, 40)
		assertEquals(Box(50, 0, 100, 40), box.within(Box(50, 0, 200, 40)))
		assertNull(box.within(Box(100, 0, 200, 40)))
		assertNull(box.within(Box(0, 40, 100, 80)))
		assertEquals(Box(0, 0, 200, 40), box.around(Box(150, 10, 200, 20)))
		assertTrue(box.samePlaceAs(Box(10, 2, 105, 42)))
		assertFalse(box.samePlaceAs(Box(60, 0, 160, 40)))
		assertFalse(box.samePlaceAs(Box(300, 0, 400, 40)))
	}
}
