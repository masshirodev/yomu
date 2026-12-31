package dev.masshiro.yomu.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WordsTest {
	private val splitter = Splitter()

	/** yomu's own test writes this file and is held to it: src/lib/words.test.ts. */
	@Test
	fun `splits as yomu's reader does`() {
		val blocks = File("../../tests/fixtures/words.tsv").readText().trim().split("\n\n")
		assertTrue(blocks.size > 30)
		for (block in blocks) {
			val line = block.lines().first()
			val said = splitter.split(line).map { "${it.surface}\t${it.lemma}\t${it.reading ?: ""}\t${it.pos}\t${it.lookupable}\t${toRomaji(it.reading ?: it.surface)}" }
			assertEquals(block.lines().drop(1), said, line)
		}
	}

	@Test
	fun `a word gives its romaji only when that is all letters`() {
		val (promise, stroke, name) = listOf(
			Word("約束", "約束", "やくそく", "名詞", true),
			Word("ー", "ー", null, "名詞", true),
			Word("桜羽", "桜羽", null, "名詞", true),
		)
		assertEquals("yakusoku", promise.romaji)
		assertEquals("", stroke.romaji)
		assertEquals(null, name.romaji)
	}
}
