package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BoxEditorTest {
	private val screen = Box(0, 0, 1000, 800)
	private val start = Box(200, 500, 800, 600)
	private fun editor(box: Box = start) = BoxEditor(box, screen, 1f)

	@Test
	fun `handles stand outside the box and are taken from there`() {
		val editor = editor()
		for (part in Part.entries - Part.WHOLE) {
			val (x, y) = editor.handle(part)
			assertNull(Box(x, y, x + 1, y + 1).within(start), "$part")
			assertEquals(part, editor.at(x, y), "$part")
		}
	}

	@Test
	fun `a side is taken anywhere along it, from well outside`() {
		assertEquals(Part.TOP, editor().at(300, 465))
		assertEquals(Part.BOTTOM, editor().at(700, 640))
		assertEquals(Part.LEFT, editor().at(160, 560))
		assertEquals(Part.RIGHT, editor().at(840, 540))
	}

	@Test
	fun `inside takes the whole box, far away takes nothing`() {
		assertEquals(Part.WHOLE, editor().at(500, 550))
		assertEquals(Part.WHOLE, editor().at(210, 550))
		assertNull(editor().at(500, 100))
		assertNull(editor().at(60, 550))
	}

	@Test
	fun `against the screen's edge, a side is taken from inside`() {
		val editor = editor(Box(0, 700, 1000, 800))
		assertEquals(10 to 750, editor.handle(Part.LEFT))
		assertEquals(Part.LEFT, editor.at(12, 750))
		assertEquals(Part.RIGHT, editor.at(988, 750))
		assertEquals(Part.BOTTOM, editor.at(500, 788))
		assertEquals(Part.BOTTOM_RIGHT, editor.at(990, 790))
		assertEquals(Part.WHOLE, editor.at(500, 740))
		assertEquals(Part.TOP, editor(Box(0, 0, 1000, 100)).at(500, 12))
	}

	@Test
	fun `an edge moves as far as the finger does`() {
		val editor = editor()
		editor.take()
		editor.drag(Part.LEFT, -30, 99)
		assertEquals(Box(170, 500, 800, 600), editor.box)
		editor.drag(Part.LEFT, -20, 99)
		assertEquals(Box(180, 500, 800, 600), editor.box)
		editor.take()
		editor.drag(Part.BOTTOM_RIGHT, 50, -20)
		assertEquals(Box(180, 500, 850, 580), editor.box)
		editor.take()
		editor.drag(Part.TOP, 7, -40)
		assertEquals(Box(180, 460, 850, 580), editor.box)
		editor.undo()
		assertEquals(Box(180, 500, 850, 580), editor.box)
	}

	@Test
	fun `it stays on the screen and never turns inside out`() {
		val editor = editor()
		editor.drag(Part.WHOLE, 900, 900)
		assertEquals(Box(400, 700, 1000, 800), editor.box)
		editor.undo()
		editor.drag(Part.RIGHT, -900, 0)
		assertEquals(Box(200, 500, 224, 600), editor.box)
		editor.drag(Part.TOP_LEFT, -900, -900)
		assertEquals(Box(0, 0, 800, 600), editor.box)
	}

	@Test
	fun `whatever it is given, it starts as a box on the screen`() {
		assertEquals(screen, editor(Box(2000, 0, 2100, 50)).box)
		assertEquals(Box(976, 776, 1000, 800), editor(Box(990, 790, 1400, 900)).box)
	}

	@Test
	fun `a box follows the game's picture to another shape of screen`() {
		assertEquals(Box(150, 100, 250, 200), Box(100, 400, 300, 600).moved(Box(0, 200, 1000, 1000), Box(100, 0, 600, 400)))
	}
}
