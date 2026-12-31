package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class MeaningsTest {
	private fun kinds(vararg codes: String): List<String> {
		val pos = codes.joinToString(",") { "\"$it\"" }
		val json = """{"entries":[{"kanji":[],"kana":["あ"],"senses":[{"pos":[$pos],"gloss":["a"]}]}]}"""
		return assertIs<Answer.Found>(answerOf(json)).entries.single().senses.single().kinds
	}

	@Test
	fun `reads what yomu sends`() {
		val answer = assertIs<Answer.Found>(
			answerOf(
				"""{"entries":[{"id":"1","kanji":["約束"],"kana":["やくそく"],"common":true,"senses":[
				{"pos":["n","vs","vt"],"misc":[],"info":[],"gloss":["promise","appointment"]},{"pos":["n"],"gloss":["rule"]}]}]}""",
			),
		)
		assertEquals("promise; appointment", answer.short)
		assertEquals(
			listOf(Entry(listOf("約束"), listOf("やくそく"), listOf(Sense("promise; appointment", listOf("noun", "する verb")), Sense("rule", listOf("noun"))))),
			answer.entries,
		)
	}

	@Test
	fun `no entry is an answer, and something else is not`() {
		assertEquals(Answer.NotInDictionary, answerOf("""{"entries":[]}"""))
		assertEquals(Answer.NotInDictionary, answerOf("""{"entries":[{"kanji":[],"kana":[],"senses":[]}]}"""))
		assertEquals(null, answerOf("<html>"))
		assertEquals(null, answerOf("""{"works":[]}"""))
	}

	@Test
	fun `says what kind of word in words, each once`() {
		assertEquals(listOf("verb"), kinds("v5k", "v1", "vi"))
		assertEquals(listOf("な adjective", "い adjective", "before a noun"), kinds("adj-na", "adj-i", "adj-no"))
		assertEquals(listOf("adverb", "helper", "particle"), kinds("adv-to", "aux-v", "prt"))
		assertEquals(emptyList(), kinds("unc"))
	}
}
