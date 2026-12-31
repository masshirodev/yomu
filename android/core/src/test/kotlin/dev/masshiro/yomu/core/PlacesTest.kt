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
}
