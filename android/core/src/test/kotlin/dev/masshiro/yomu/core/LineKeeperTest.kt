package dev.masshiro.yomu.core

import dev.masshiro.yomu.core.LineEvent.Appeared
import dev.masshiro.yomu.core.LineEvent.Gone
import dev.masshiro.yomu.core.LineEvent.Grew
import dev.masshiro.yomu.core.LineEvent.Reread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The wobbles are ones a real game gave; the sentences are made up. A / is a new row. */
class LineKeeperTest {
	private val keeper = LineKeeper()

	private fun see(vararg texts: String): List<String> = texts.mapNotNull { text ->
		val seen = if (text.isEmpty()) Reading.NOTHING else reading(*text.split("/").toTypedArray())
		when (val event = keeper.next(seen)) {
			is Appeared -> "new ${event.line.text}"
			is Grew -> "grew ${event.line.text}"
			is Reread -> "reread ${event.line.text}"
			Gone -> "gone"
			null -> null
		}
	}

	@Test
	fun `text being typed out is one line, told when it is whole`() {
		val typed = arrayOf("古", "古い塔", "古い塔の鐘", "古い塔の鐘が鳴った。", "古い塔の鐘が鳴った。", "古い塔の鐘が鳴った。")
		assertEquals(listOf("new 古い塔の鐘が鳴った。"), see("", *typed))
	}

	@Test
	fun `a still line that reads two ways is told once for each at most`() {
		val a = "古い塔の鐘は/錆びて鳴らないまま…"
		val b = "古い塔の鐘は/結びて鳴らないまま"
		assertEquals(
			listOf("new 古い塔の鐘は錆びて鳴らないまま…", "reread 古い塔の鐘は結びて鳴らないまま"),
			see(a, a, b, b, a, a, b, a, b, b, a, a, b, b),
		)
	}

	@Test
	fun `a line whose reading changes on every other picture still finishes`() {
		val a = "古い塔の鐘が鳴った。"
		val b = "古い塔の鏡が鳴った。"
		assertEquals("new $a", see(a, b, a).single())
	}

	@Test
	fun `one odd picture doesn't end a line, nor does an empty one`() {
		val line = "古い塔の鐘が鳴った。"
		assertEquals(listOf("new $line"), see(line, line, "ミ三", line, "", line, line))
	}

	@Test
	fun `a line that goes is cleared, and the same words later are a new line`() {
		val line = "古い塔の鐘が鳴った。"
		assertEquals(listOf("new $line", "gone", "new $line"), see(line, line, "", "", "", line, line))
	}

	@Test
	fun `the next line replaces the last, cleared first only while it is unfinished`() {
		val first = "古い塔の鐘が鳴った。"
		val next = "誰もいないはずなのに。"
		assertEquals(listOf("new $first", "new $next"), see(first, first, next, next))
		assertEquals(listOf("gone", "new $first"), see("古い", "古い塔の", first, first))
	}

	@Test
	fun `a second row adds to the line, and what was read well stays`() {
		assertEquals(
			listOf("new この塔の鐘は、", "grew この塔の鐘は、鳴らないまま…"),
			see("この塔の鐘は、", "この塔の鐘は、", "にの塔の鐘は、/鳴ら", "にの塔の鐘は、/鳴らないまま…", "にの塔の鐘は、/鳴らないまま…"),
		)
		// The reader's own words for it, coming again, are nothing new.
		assertEquals(emptyList(), see("にの塔の鐘は、/鳴らないまま…"))
	}

	@Test
	fun `text that goes on in the same row is read as it stands`() {
		assertEquals(
			listOf("new この塔の鐘", "grew にの塔の鐘が鳴る"),
			see("この塔の鐘", "この塔の鐘", "にの塔の鐘が鳴る", "にの塔の鐘が鳴る"),
		)
	}

	@Test
	fun `two short lines a letter apart both arrive`() {
		assertEquals(listOf("new はい", "grew はいは"), see("はい", "はい", "はいは", "はいは"))
		keeper.forget()
		assertEquals(listOf("new はいは", "reread はい"), see("はいは", "はいは", "はい", "はい"))
	}

	@Test
	fun `after a touch the same words are a new line`() {
		assertEquals(listOf("new はい"), see("はい", "はい"))
		keeper.forget()
		assertEquals(listOf("new はい"), see("はい", "はい"))
	}

	@Test
	fun `a line of only dots is a line, and isn't any other`() {
		assertEquals(listOf("new ……", "new はい"), see("……", "……", "はい", "はい"))
	}

	@Test
	fun `near is a quarter of the letters, whatever the marks between them`() {
		assertTrue(LineKeeper.near("古い塔の鐘…", "古い塔の鐘"))
		assertTrue(LineKeeper.near("はい", "はいは"))
		assertFalse(LineKeeper.near("古い塔の鐘", "古い橋の下"))
		assertFalse(LineKeeper.near("塔", "…"))
	}

	@Test
	fun `growing is the same start and then more`() {
		assertTrue(LineKeeper.grewInto("塔", "塔の鐘"))
		assertFalse(LineKeeper.grewInto("塔の鐘", "塔"))
		assertFalse(LineKeeper.grewInto("…", "塔の鐘"))
		assertTrue(LineKeeper.grewInto("この塔の", "にの塔の鐘が"))
		assertFalse(LineKeeper.grewInto("この塔", "にの塔の鐘"))
		assertFalse(LineKeeper.grewInto("鐘守は笑った", "鐘守は笑っていた"))
		assertFalse(LineKeeper.grewInto("古い塔の鐘", "誰もいない鐘の下"))
		assertFalse(LineKeeper.grewInto("古い塔の鐘", "誰もいな鐘の下"))
	}
}
