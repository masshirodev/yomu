package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals

class PlacesTest {
	private val screen = Box(0, 0, 1000, 600)

	@Test
	fun `a strip goes above the text, else under it, else to the top`() {
		assertEquals(Box(100, 330, 500, 390), stripBy(Box(100, 400, 900, 500), screen, 400, 60, 10))
		assertEquals(Box(100, 110, 500, 170), stripBy(Box(100, 20, 900, 100), screen, 400, 60, 10))
		assertEquals(Box(100, 0, 500, 60), stripBy(Box(100, 20, 900, 580), screen, 400, 60, 10))
	}

	@Test
	fun `a strip stays on the screen`() {
		assertEquals(Box(600, 330, 1000, 390), stripBy(Box(800, 400, 900, 500), screen, 400, 60, 10))
		assertEquals(Box(0, 330, 1000, 390), stripBy(Box(100, 400, 900, 500), screen, 1400, 60, 10))
	}

	@Test
	fun `a strip stands above the name, unless a face is there`() {
		val text = Box(100, 400, 900, 500)
		assertEquals(280, stripBy(text, screen, 400, 60, 10, name = 50, face = 250).top)
		assertEquals(330, stripBy(text, screen, 400, 60, 10, name = 50, face = 300).top)
	}

	@Test
	fun `the tab goes to the edge it was let go nearest to`() {
		assertEquals(TabPlace(Side.LEFT, 75), TabPlace.nearest(400, 100, screen, null, 50))
		assertEquals(TabPlace(Side.RIGHT, 550), TabPlace.nearest(600, 599, screen, null, 50))
		assertEquals(TabPlace(Side.LEFT, 0), TabPlace.nearest(0, 0, screen, null, 50))
		assertEquals(Box(0, 75, 50, 125), TabPlace(Side.LEFT, 75).box(screen, 50))
		assertEquals(Box(950, 75, 1000, 125), TabPlace(Side.RIGHT, 75).box(screen, 50))
	}

	@Test
	fun `the tab keeps off the text`() {
		val text = Box(0, 200, 900, 400)
		assertEquals(TabPlace(Side.LEFT, 150), TabPlace.nearest(10, 250, screen, text, 50))
		assertEquals(TabPlace(Side.LEFT, 400), TabPlace.nearest(10, 390, screen, text, 50))
		assertEquals(TabPlace(Side.RIGHT, 275), TabPlace.nearest(990, 300, screen, text, 50))
		// Text from top to bottom leaves nowhere else to go.
		assertEquals(TabPlace(Side.LEFT, 275), TabPlace.nearest(10, 300, screen, Box(0, 0, 900, 600), 50))
	}

	@Test
	fun `a panel's own place is kept from the nearest edges, and a larger one grows to the middle`() {
		val place = OwnPlace.of(Box(560, 20, 960, 80), screen)
		assertEquals(OwnPlace(Side.RIGHT, 40, true, 20), place)
		assertEquals(Box(560, 20, 960, 80), place.box(screen, 400, 60))
		assertEquals(Box(360, 20, 960, 320), place.box(screen, 600, 300))
		val low = OwnPlace.of(Box(10, 500, 410, 560), screen)
		assertEquals(OwnPlace(Side.LEFT, 10, false, 40), low)
		assertEquals(Box(10, 260, 610, 560), low.box(screen, 600, 300))
	}

	@Test
	fun `a panel never leaves the screen`() {
		assertEquals(Box(0, 0, 1000, 600), OwnPlace(Side.RIGHT, 40, true, 20).box(screen, 1200, 700))
		assertEquals(Box(600, 0, 1000, 60), Box(900, -30, 1300, 30).inside(screen))
		assertEquals(Box(110, 80, 160, 130), Box(100, 100, 150, 150).shifted(10, -20))
	}

	@Test
	fun `it can be said where a panel is`() {
		assertEquals(0, ninth(Box(0, 0, 400, 60), screen))
		assertEquals(2, ninth(Box(600, 0, 1000, 60), screen))
		assertEquals(4, ninth(Box(300, 270, 700, 330), screen))
		assertEquals(8, ninth(Box(900, 580, 1000, 640), screen))
	}

	@Test
	fun `the small bar is touched above the panel, off the text and on the screen`() {
		val panel = Box(300, 200, 700, 260)
		assertEquals(Box(476, 164, 524, 212), gripBy(panel, screen, emptyList(), 1f))
		// Text beside it or under it is not in the way.
		assertEquals(Box(476, 164, 524, 212), gripBy(panel, screen, listOf(Box(0, 150, 470, 190), Box(530, 150, 900, 190), Box(300, 300, 700, 340)), 1f))
		assertEquals(Box(476, 190, 524, 214), gripBy(panel, screen, listOf(Box(300, 150, 700, 190)), 1f))
		assertEquals(Box(476, 0, 524, 24), gripBy(Box(300, 8, 700, 68), screen, emptyList(), 1f))
	}

	@Test
	fun `places are near when their middles are`() {
		assertEquals(5f, Box(0, 0, 10, 10).apart(Box(3, 4, 13, 14)))
	}
}
