package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FrameTest {
	private val box = Box(400, 700, 1600, 900)

	@Test
	fun `a window that fills the screen, pictured at its own size, changes nothing`() {
		val frame = Frame(Box(0, 0, 2160, 1856), 2160, 1856)
		assertEquals(box, frame.crop(box))
		assertEquals(Box(410, 720, 450, 760), frame.onScreen(Box(10, 20, 50, 60), box))
	}

	@Test
	fun `a window that starts further in, pictured at half size, finds its way there and back`() {
		val frame = Frame(Box(200, 100, 2200, 1100), 1000, 500)
		val crop = frame.crop(box)!!
		assertEquals(Box(100, 300, 700, 400), crop)
		assertEquals(box, frame.onScreen(Box(0, 0, crop.width, crop.height), crop))
	}

	@Test
	fun `only the part inside the window is read, and a sliver is not`() {
		val frame = Frame(Box(0, 0, 1000, 1000), 1000, 1000)
		assertEquals(Box(400, 700, 1000, 900), frame.crop(box))
		assertNull(frame.crop(Box(980, 0, 1400, 200)))
		assertNull(frame.crop(Box(0, 980, 400, 1400)))
		assertNull(frame.crop(Box(1200, 0, 1400, 200)))
	}
}
