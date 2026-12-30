package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SightTest {
	private val sight = Sight()
	private val read = Look.Read(Reading.NOTHING)
	private val words = Look.Read(Reading.of(listOf(listOf(Glyph("古", Box(0, 0, 50, 50))))))

	@Test
	fun `no text in the box is not trouble`() {
		for (at in 0L..60_000L step 400) assertNull(sight.next(read, at))
	}

	@Test
	fun `a game that is only ever one colour can't be read`() {
		assertNull(sight.next(Look.Flat, 0))
		assertNull(sight.next(Look.Flat, 9_999))
		assertEquals(Trouble.ONLY_BLACK, sight.next(Look.Flat, 10_000))
		assertNull(sight.next(read, 10_400))
	}

	@Test
	fun `a fade is not trouble, however long, once words were seen`() {
		sight.next(words, 0)
		assertNull(sight.next(Look.Flat, 400))
		assertNull(sight.next(Look.Flat, 60_000))
	}

	@Test
	fun `an icon while the game opens doesn't hide that it can't be read`() {
		sight.next(read, 0)
		sight.next(Look.Flat, 400)
		assertEquals(Trouble.ONLY_BLACK, sight.next(Look.Flat, 10_400))
	}

	@Test
	fun `a picture that fails now and then is not trouble, and one that keeps failing is`() {
		val failed = Look.Failed("internal error")
		assertNull(sight.next(failed, 0))
		assertNull(sight.next(read, 400))
		assertNull(sight.next(failed, 4_000))
		assertNull(sight.next(failed, 6_999))
		assertEquals(Trouble.NO_PICTURE, sight.next(failed, 7_000))
		assertEquals(Trouble.NO_PICTURE, sight.trouble)
	}

	@Test
	fun `a refusal and a box outside the window are told at once`() {
		assertEquals(Trouble.REFUSED, sight.next(Look.Refused, 0))
		assertNull(sight.next(read, 400))
		assertEquals(Trouble.BOX_OUTSIDE, sight.next(Look.BoxOutside, 800))
	}
}
