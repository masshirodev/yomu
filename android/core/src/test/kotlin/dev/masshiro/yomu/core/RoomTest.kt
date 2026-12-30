package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A screen of 1000 by 800 whose game leaves black bands, drawn as boxes of colour. */
class RoomTest {
	private val picture = 0x4466AA
	private val button = 0x181818

	private fun room(vararg drawn: Pair<Box, Int>) = Room.of(1000, 800, 10) { x, y ->
		drawn.lastOrNull { (at, _) -> x in at.left until at.right && y in at.top until at.bottom }?.second ?: 0
	}

	private fun Room.card(text: Box, height: Int = 100) = place(400, 160, height, text, 10)

	private val wide = Box(0, 0, 1000, 500)
	private val text = Box(200, 380, 800, 480)

	@Test
	fun `under a wide game, the panel goes under the text`() {
		assertEquals(Box(200, 510, 600, 610), room(wide to picture).card(text))
	}

	@Test
	fun `a panel never covers a button, however faint`() {
		val pad = Box(300, 520, 420, 700)
		val at = assertNotNull(room(wide to picture, pad to button).card(text))
		assertNull(at.within(pad))
		assertEquals(Box(430, 510, 830, 610), at)
	}

	@Test
	fun `between buttons it takes what width there is, and none below the narrowest`() {
		val left = Box(0, 510, 400, 800) to button
		assertEquals(Box(410, 510, 640, 610), room(wide to picture, left, Box(650, 510, 1000, 800) to button).card(text))
		assertNull(room(wide to picture, left, Box(550, 510, 1000, 800) to button).card(text))
	}

	@Test
	fun `beside a tall game, it goes beside the text`() {
		val tall = Box(250, 0, 750, 800)
		val said = Box(260, 300, 740, 400)
		val at = assertNotNull(room(tall to picture).card(said))
		assertNull(at.within(tall))
		assertEquals(300, at.top)
	}

	@Test
	fun `space lower down but off to the side counts as beside the text`() {
		val game = Box(0, 0, 400, 800) to picture
		val above = Box(400, 200, 1000, 800) to picture
		val corner = Box(500, 650, 1000, 800) to 0
		// The higher band is as wide and nearer to the text than the corner under it.
		assertEquals(Box(410, 90, 810, 190), room(game, above, corner).card(Box(10, 300, 390, 380)))
	}

	@Test
	fun `a game that fills the screen leaves no room, nor does a dark patch inside it`() {
		assertNull(room(Box(0, 0, 1000, 800) to picture).card(text))
		assertNull(room(Box(0, 0, 1000, 800) to picture, Box(100, 550, 900, 750) to 0).card(text))
	}

	@Test
	fun `a plain bright edge is the game's own`() {
		assertNull(room(Box(0, 0, 1000, 800) to 0xF0F0F0).card(text))
	}

	@Test
	fun `the game is the largest piece, not the buttons around it`() {
		val pad = Box(50, 600, 200, 750) to button
		assertEquals(Box(0, 100, 1000, 500), room(pad, Box(0, 100, 1000, 500) to picture).game)
		assertNull(room().game)
		assertEquals(Box(0, 0, 1007, 803), Room.of(1007, 803, 10) { _, _ -> picture }.game)
	}
}
