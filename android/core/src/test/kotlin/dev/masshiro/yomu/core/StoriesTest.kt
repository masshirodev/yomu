package dev.masshiro.yomu.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class StoriesTest {
	private val splitter = Splitter()

	/** yomu's own test writes this file and is held to it: src/lib/words.test.ts. */
	@Test
	fun `keeps names in one piece as yomu's reader does`() {
		val names = namesOf(File("../../tests/fixtures/names.json").readText())!!
		val blocks = File("../../tests/fixtures/names.tsv").readText().trim().split("\n\n")
		assertEquals(5, blocks.size)
		for (block in blocks) {
			val line = block.lines().first()
			val said = splitter.split(line).withNames(names).map { "${it.surface}\t${it.lemma}\t${it.reading ?: ""}\t${it.pos}\t${it.lookupable}\t${toRomaji(it.reading ?: it.surface)}" }
			assertEquals(block.lines().drop(1), said, line)
		}
	}

	@Test
	fun `without names nothing changes`() {
		val words = splitter.split("古い塔の鐘")
		assertEquals(words, words.withNames(emptyList()))
		// The line ends before the name does.
		assertEquals(words, words.withNames(listOf(Name("鐘つき堂", null))))
	}

	@Test
	fun `reads what yomu says of names and stories`() {
		assertEquals(
			listOf(Name("桐嶺", "きりみね"), Name("朔乃", null), Name("ユイ", null)),
			namesOf("""{"names":[{"surface":"桐嶺","reading":"きりみね"},{"surface":"朔乃","reading":null},{"surface":"ユイ","reading":""},{"surface":"","reading":null}]}"""),
		)
		assertEquals(listOf(Story("a", "A story")), storiesOf("""{"works":[{"slug":"a","title":"A story"}]}"""))
		assertEquals(null, storiesOf("{}"))
		assertEquals(null, namesOf("<html>"))
	}

	private fun story(title: String, vararg known: Story) = storyFor(title, known.toList(), splitter.split(title.trim()), "x1")

	@Test
	fun `a new story's name is spelled in letters`() {
		assertEquals(Story("furui-tou-no-kane", "古い塔の鐘"), story(" 古い塔の鐘 "))
		assertEquals(Story("clock-tower-2", "Clock Tower 2"), story("Clock Tower 2"))
		assertEquals(Story("story-x1", "？？"), story("？？"))
		assertEquals(48, story("a".repeat(99)).slug.length)
	}

	@Test
	fun `a title yomu has is that story, and another with the same letters isn't`() {
		val tower = Story("furui-tou-no-kane", "古い塔の鐘")
		assertEquals(tower, story("古い塔の鐘", tower))
		assertEquals(Story("furui-tou-no-kane-x1", "古い塔の鐘！"), story("古い塔の鐘！", tower))
	}
}
