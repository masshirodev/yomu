package dev.masshiro.yomu.core

import kotlin.test.Test
import kotlin.test.assertEquals

class JournalTest {
	/** What yomu would get: each line's last state, by its id. */
	private val lines = LinkedHashMap<String, ReadLine>()
	private val due = HashSet<String>()
	private val lookups = ArrayList<Pair<String, Lookup>>()
	private var ids = 0
	private var now = 0L
	private val keeper = LineKeeper()
	private val journal = Journal(
		object : Journal.Keeps {
			override fun line(line: ReadLine, due: Boolean) {
				lines[line.id] = line
				if (due) this@JournalTest.due += line.id else this@JournalTest.due -= line.id
			}

			override fun lookup(line: ReadLine, lookup: Lookup) {
				lines[line.id] = line
				lookups += line.id to lookup
			}
		},
		{ "${ids++}" },
		{ 1_000_000 + now },
	)

	/** Each text is seen twice, a second apart, as a real reading loop would. */
	private fun see(vararg texts: String) = texts.forEach { text ->
		repeat(2) {
			journal.back(now)
			val seen = if (text.isEmpty()) Reading.NOTHING else reading(text)
			journal.saw(seen.text)
			keeper.next(seen)?.let { journal.told(it, now) }
			now += 1000
		}
	}

	private fun lose() {
		keeper.forget()
		journal.lost()
	}

	private fun leave(ms: Long) {
		journal.away(now)
		lose()
		now += ms
	}

	private fun texts() = lines.values.map { it.text }

	@Test
	fun `a line is read until the next one settles`() {
		see(A)
		now += 5000
		see(B)
		val first = lines.values.first()
		assertEquals(ReadLine(first.id, A, 1_001_000, 7000), first)
		assertEquals(ReadLine("1", B, 1_008_000, null), lines["1"])
		assertEquals(setOf(first.id), due)
	}

	@Test
	fun `a line that grows arrives once, whole, with the time it began`() {
		see("古い塔の", "古い塔の鐘が鳴った。")
		assertEquals(listOf("古い塔の鐘が鳴った。"), texts())
		assertEquals(1_001_000, lines.values.single().at)
	}

	@Test
	fun `a long line read a little differently is one, and a short one may be two`() {
		see("古い塔の鐘が鳴った。", "古い塔の鏡が鳴った。")
		assertEquals(listOf("古い塔の鐘が鳴った。"), texts())
		lose()
		see("はいは", "はい")
		assertEquals(listOf("古い塔の鐘が鳴った。", "はいは", "はい"), texts())
	}

	@Test
	fun `marks alone never make another line`() {
		see("はい。")
		lose()
		see("はい")
		assertEquals(listOf("はい。"), texts())
	}

	@Test
	fun `time away isn't reading, and the line goes on after it`() {
		see(A)
		leave(60_000)
		assertEquals(setOf("0"), due)
		assertEquals(1000, lines["0"]!!.readMs)
		see(A)
		now += 2000
		see(B)
		assertEquals(listOf(A, B), texts())
		assertEquals(6000, lines["0"]!!.readMs)
	}

	@Test
	fun `a black picture on the way back says nothing`() {
		see(A)
		leave(5000)
		see("")
		see(A)
		assertEquals(listOf(A), texts())
	}

	@Test
	fun `away twice counts once, and with nothing read it is nothing`() {
		leave(10)
		assertEquals(0, lines.size)
		see(A)
		leave(50)
		leave(50)
		assertEquals(1000, lines["0"]!!.readMs)
	}

	@Test
	fun `a touch that changed nothing doesn't make the line a new one`() {
		see(A)
		lose()
		see(A)
		assertEquals(listOf(A), texts())
		// But what was typed out in between shows that it is.
		lose()
		see("……")
		see(A)
		assertEquals(listOf(A, "……", A), texts())
	}

	@Test
	fun `the same words after a half-typed other line are new`() {
		see(A)
		lose()
		journal.saw("誰もいな")
		see(A)
		assertEquals(listOf(A, A), texts())
	}

	@Test
	fun `a line that went and came by itself is new`() {
		see(A, "", A)
		assertEquals(listOf(A, A), texts())
	}

	@Test
	fun `a page that a touch adds to is one line, and a short start isn't`() {
		see(A)
		lose()
		see(A + B)
		assertEquals(listOf(A + B), texts())
		lose()
		see("はい")
		lose()
		see("はい、行きます")
		assertEquals(listOf(A + B, "はい", "はい、行きます"), texts())
	}

	@Test
	fun `a lookup goes with its line, in the reading the word was in`() {
		journal.looked(WORD)
		assertEquals(0, lookups.size)
		see("古い塔の鐘が鳴った。", "古い塔の鏡が鳴った。")
		journal.looked(WORD)
		assertEquals("古い塔の鏡が鳴った。", lines["0"]!!.text)
		assertEquals("0" to Lookup("1", "鳴る", "鳴っ", "動詞", 1_004_000), lookups.single())
	}

	@Test
	fun `a word looked up in an earlier line goes with that line, which is sent again`() {
		see(A)
		val earlier = journal.current
		see(B)
		val sent = lines["0"]!!
		journal.looked(WORD, earlier)
		assertEquals("0", lookups.single().first)
		assertEquals(sent, lines["0"])
		assertEquals(true, "0" in due)
	}

	private companion object {
		const val A = "古い塔の鐘が鳴った。"
		const val B = "誰もいないはずなのに。"
		val WORD = Word("鳴っ", "鳴る", "なっ", "動詞", true)
	}
}
