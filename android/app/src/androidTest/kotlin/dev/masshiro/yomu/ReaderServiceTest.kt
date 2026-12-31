package dev.masshiro.yomu

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Story
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.Collections
import kotlin.concurrent.thread
import kotlin.math.abs
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** The real service over a drawn game. For an emulator: it switches accessibility services. */
class ReaderServiceTest {
	private val phone = InstrumentationRegistry.getInstrumentation()
	private val app = phone.targetContext
	private val game = phone.context.packageName
	private val settings = Settings(app)
	// Without the flag, a test turns every accessibility service off.
	private val shell = phone.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
	private val screen = app.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
	private val kept = File(app.getExternalFilesDir(null), "readings")

	@Before
	fun start() {
		serviceOff()
		kept.deleteRecursively()
		unmarked()
		settings.keepsReadings = true
		settings.mark(
			Overlay.Game(game, Box(0, 0, screen.width(), screen.height())),
			Box(SceneActivity.LEFT - 40, SceneActivity.TOP - 40, SceneActivity.LEFT + 900, SceneActivity.TOP + 260),
		)
	}

	@After
	fun stop() {
		run("am force-stop $game")
		serviceOff()
	}

	private companion object {
		const val TAB = "yomu: Study is on. Opens the menu"
		const val OPEN_TAB = "yomu: a card is open. Puts it away"
		const val GRIP = "Move or hide. Drag it, or press it for buttons"

		/** Higher than the line under a word, in pixels. */
		const val FRAME = 60
	}

	@Test
	fun readsLightTextOnDark() = readsInPlace("")

	@Test
	fun readsDarkTextOnLight() = readsInPlace("--ez bright true")

	private fun readsInPlace(extras: String) {
		scene("古い塔の鐘が鳴り、/響き渡る音が止まった。", "--es small ひび $extras")
		serviceOn()
		waitFor("the line") { lines() == listOf("Appeared 古い塔の鐘が鳴り、響き渡る音が止まった。") }

		val places = rows().last { it.has("places") }.getJSONArray("places")
		val first = place(places.getString(0))
		val last = place(places.getString(places.length() - 2))
		assertTrue("$first starts the text", abs(first.left - SceneActivity.LEFT) < 25 && abs(first.top - SceneActivity.TOP) < 25)
		// た is the tenth letter of the second row.
		val expected = SceneActivity.LEFT + SceneActivity.SIZE * 9
		val below = SceneActivity.TOP + SceneActivity.STEP
		assertTrue("$last is where the last letter is", abs(last.left - expected) < 25 && abs(last.top - below) < 25)
	}

	@Test
	fun tellsEachLineOnce() {
		scene("古い")
		serviceOn()
		for (text in listOf("古い塔の", "古い塔の鐘が鳴", "古い塔の鐘が鳴った。")) scene(text)
		waitFor("the first line") { lines().lastOrNull() == "Appeared 古い塔の鐘が鳴った。" }
		SystemClock.sleep(2_000)
		scene("誰もいないはずなのに。")
		waitFor("the second line") { lines().lastOrNull() == "Appeared 誰もいないはずなのに。" }
		assertEquals(1, lines().count { it == "Appeared 古い塔の鐘が鳴った。" })
	}

	@Test
	fun stopsWhenTheGameIsLeftAndStartsAgain() {
		scene("古い塔の鐘が鳴った。")
		serviceOn()
		waitFor("the line") { lines().size == 1 }
		run("input keyevent KEYCODE_HOME")
		waitFor("it to stop") { log().last() == "stopped" }
		SystemClock.sleep(2_000)
		assertEquals("stopped", log().last())
		scene("古い塔の鐘が鳴った。")
		waitFor("the line again") { lines().size == 2 }
	}

	@Test
	fun leavesOtherAppsAlone() {
		settings.games = emptySet()
		scene("古い塔の鐘が鳴った。")
		serviceOn()
		// The test before this one may have been in the middle of a picture.
		kept.deleteRecursively()
		SystemClock.sleep(3_000)
		assertEquals(emptyList<String>(), log())
		assertTrue(!kept.exists())
	}

	@Test
	fun saysWhenTheGameRefusesPictures() {
		scene("古い塔の鐘が鳴った。", "--ez secure true")
		serviceOn()
		waitFor("the refusal") { "trouble REFUSED" in log() }
	}

	@Test
	fun saysWhenThePictureIsOnlyEverBlack() {
		scene("", "--ez flat true")
		serviceOn()
		waitFor("the trouble", 20_000) { "trouble ONLY_BLACK" in log() }
		scene("古い塔の鐘が鳴った。")
		waitFor("it to be over") { "trouble null" in log() && lines().size == 1 }
	}

	@Test
	fun pressingTheTabOpensTheMenuAndATouchOnTheGameClosesIt() {
		start("古い塔の鐘が鳴った。")
		tap(tab())
		waitFor("the menu") { find("Pause yomu") != null }
		assertEquals("the game heard the tab", emptyList<String>(), game())
		run("input tap 1500 300")
		waitFor("the menu to close") { find("Pause yomu") == null }
		assertEquals("a touch beside the menu is the game's", listOf("touch"), game())
	}

	@Test
	fun holdingTheTabOpensTheMenu() {
		start("古い塔の鐘が鳴った。")
		val at = tab()
		run("input swipe ${at.centerX()} ${at.centerY()} ${at.centerX()} ${at.centerY()} 900")
		waitFor("the menu") { find("Leave: no yomu in this game") != null }
	}

	@Test
	fun pausingStopsTheReading() {
		start("古い塔の鐘が鳴った。")
		waitFor("the line") { lines().size == 1 }
		tap(tab())
		tap("Pause yomu")
		waitFor("the tab to say so") { find("yomu is paused. Opens the menu") != null }
		scene("誰もいないはずなのに。")
		SystemClock.sleep(2_000)
		assertEquals(1, lines().size)
		tap("yomu is paused. Opens the menu")
		tap("Start reading again")
		waitFor("the new line") { lines().lastOrNull() == "Appeared 誰もいないはずなのに。" }
	}

	@Test
	fun leavingTakesYomuOutOfTheGame() {
		start("古い塔の鐘が鳴った。")
		tap(tab())
		tap("Leave: no yomu in this game")
		waitFor("the tab to go") { find(TAB) == null }
		assertEquals(emptySet<String>(), settings.games)
	}

	@Test
	fun closingTakesYomuOutOfEveryGameUntilItsAppIsOpened() {
		start("古い塔の鐘が鳴った。")
		waitFor("the line") { lines().size == 1 }
		val box = settings.box(here())
		tap(tab())
		waitFor("the menu") { find("Leave: no yomu in this game") != null }
		shot("menu")
		tap("Close: no yomu until you open its app")
		waitFor("the tab to go") { find(TAB) == null }
		run("input keyevent KEYCODE_HOME")
		scene("誰もいないはずなのに。")
		SystemClock.sleep(3_000)
		assertEquals("closed, it stays closed", null, find(TAB))
		assertEquals(1, lines().size)

		run("am start -W -n ${app.packageName}/dev.masshiro.yomu.MainActivity")
		scene("誰もいないはずなのに。")
		waitFor("the new line") { lines().lastOrNull() == "Appeared 誰もいないはずなのに。" }
		assertEquals(setOf(game), settings.games)
		assertEquals(box, settings.box(here()))
	}

	@Test
	fun tappingAWordOpensItsCard() = Yomu().use { yomu ->
		connected(yomu)
		start("昔の学校の/覚えてる？")
		tapWord("学校、がっこう")
		waitFor("the meaning") { find("学校、がっこう. school. All meanings") != null }
		shot("card-strip")
		val after = find("Word after")!!
		assertEquals("only the dictionary form, the word and its reading are asked", listOf("lemma=学校&surface=学校&reading=がっこう Bearer let-me-in"), yomu.asked)

		// Across the rows, and the button stays where it was.
		tap("Word after")
		waitFor("の") { find("Word after") == after }
		tap("Word after")
		waitFor("a word yomu doesn't have") { find("Not in the dictionary") != null }
		assertEquals("覚え", yomu.asked.last().substringAfter("surface=").substringBefore('&'))
		assertEquals("the game heard none of it", emptyList<String>(), game())

		run("input tap 1500 300")
		waitFor("the card to close") { find("Word after") == null }
		assertEquals("one tap, for the game", listOf("touch"), game())
		waitFor("the words again") { find("学校、がっこう") != null }

		// It was kept: yomu isn't asked twice.
		val before = yomu.asked.size
		tapWord("学校、がっこう")
		waitFor("the meaning") { find("学校、がっこう. school. All meanings") != null }
		assertEquals(before, yomu.asked.size)
		tapWord("学校、がっこう")
		waitFor("its own word to close it") { find("Word after") == null }
	}

	@Test
	fun theCardGoesInEmptySpaceAndOpensAllMeanings() = Yomu().use { yomu ->
		connected(yomu)
		start("昨日の約束を", "--ei band 500")
		tapWord("約束、やくそく")
		waitFor("the meaning") { find("promise; appointment") != null }
		shot("card-room")
		assertTrue("under the game", find("Word before")!!.top >= screen.height() - 500)
		tap("All meanings")
		waitFor("the list") { find("2  rule  noun") != null }
		shot("card-all")
		tap("Close")
		waitFor("the card again") { find("2  rule  noun") == null && find("All meanings") != null }
		// Android takes a frame or two to stop giving touches to a window that is gone.
		SystemClock.sleep(500)
		tap("Close")
		waitFor("it to close") { find("Word before") == null }
	}

	@Test
	fun theCardFitsWithLargeTextInEveryShape() = Yomu().use { yomu ->
		connected(yomu)
		try {
			run("settings put system font_scale 2.0")
			cardIn("large-room", screen.width(), screen.height(), SceneActivity.TOP, "--ei band 700")
			cardIn("large-strip", screen.width(), screen.height(), SceneActivity.TOP, "--ez bright true")
			cardIn("large-side", screen.width(), screen.height(), SceneActivity.TOP, "--ei side 600")
			cardIn("large-folded-upright", 968, 2376, 1200, "")
			cardIn("large-folded-side", 2376, 968, 700, "--ez bright true")
			run("settings put system font_scale 1.0")
			cardIn("side", screen.width(), screen.height(), SceneActivity.TOP, "--ei side 600")
			cardIn("folded-side", 2376, 968, 700, "--ez bright true")
		} finally {
			run("settings put system font_scale 1.0")
			run("wm size reset")
		}
	}

	private fun shape(width: Int, height: Int, top: Int) {
		serviceOff()
		run("am force-stop $game")
		run("wm size ${width}x$height")
		SystemClock.sleep(2000)
		settings.mark(Overlay.Game(game, Box(0, 0, width, height)), Box(SceneActivity.LEFT - 40, top - 40, minOf(width - 20, SceneActivity.LEFT + 900), minOf(height - 10, top + 100)))
	}

	private fun cardIn(name: String, width: Int, height: Int, top: Int, extras: String) {
		shape(width, height, top)
		start("昔の学校の", "--ei top $top $extras")
		tapWord("学校、がっこう")
		waitFor("the card in $name") { find("Word after") != null }
		SystemClock.sleep(700)
		shot("card-$name")
		val word = words("学校、がっこう")!!
		val line = 15 * app.resources.displayMetrics.density
		assertTrue("$name: the meaning is whole, ${find("school")}", find("school")!!.height() >= line)
		val least = 48 * app.resources.displayMetrics.density - 1
		for (button in listOf("Word before", "Word after")) {
			val at = find(button)!!
			assertTrue("$name: $button is whole, $at", at.width() >= least && at.height() >= least && Rect(0, 0, width, height).contains(at))
			assertTrue("$name: $button is off the word, $at", !Rect.intersects(at, word))
		}
	}

	@Test
	fun theCardClosesWhenTheLineChanges() {
		start("昨日の約束を")
		tapWord("約束、やくそく")
		waitFor("the card") { find("For meanings, connect yomu in its app") != null }
		scene("誰もいないはずなのに。")
		waitFor("the new line's words") { find("誰、だれ") != null }
		assertEquals(null, find("Word after"))
		assertEquals(null, find("約束、やくそく"))
	}

	@Test
	fun holdingMagnifiesAndLettingGoOpensTheWordUnderTheFinger() = Yomu().use { yomu ->
		connected(yomu)
		start("昔の学校の/覚えてる？", "--ez bright true")
		val school = waitForWord("学校、がっこう")
		val old = find("昔、むかし")!!
		finger("DOWN", old)
		waitFor("the magnifier") { magnified() != null }
		val opened = magnified()!!
		shot("lens-start")
		assertTrue("$opened is above the text", opened.bottom < school.top)
		finger("MOVE", school)
		waitFor("the next word") { magnified()?.let { it != opened } == true }
		shot("lens-slide")
		finger("MOVE", find("覚え、おぼえ")!!)
		SystemClock.sleep(300)
		shot("lens-next-row")
		assertEquals("it keeps its height", opened.top, magnified()!!.top)
		assertEquals("no card before the finger is up", null, find("Word after"))
		finger("MOVE", school)
		finger("UP", school)
		waitFor("its card") { find("学校、がっこう. school. All meanings") != null }
		assertEquals(null, magnified())
		assertEquals("the game heard none of it", emptyList<String>(), game())
	}

	@Test
	fun lettingGoAwayFromTheTextLeavesEverythingAsItWas() {
		start("昔の学校の")
		val school = waitForWord("学校、がっこう")
		finger("DOWN", school)
		waitFor("the magnifier") { magnified() != null }
		val away = Rect(1500, 1300, 1502, 1302)
		finger("MOVE", away)
		waitFor("it to let go of the word") { magnified() == null }
		shot("lens-away")
		finger("UP", away)
		SystemClock.sleep(700)
		assertEquals("nothing opened", null, find("Word after"))

		// An open card makes way for it, and is back after.
		tap(school)
		waitFor("the card") { find("Word after") != null }
		finger("DOWN", school)
		waitFor("the card to make way") { magnified() != null && find("Word after") == null }
		finger("MOVE", away)
		finger("UP", away)
		waitFor("the card again") { find("Word after") != null }
		assertEquals("the game heard none of it", emptyList<String>(), game())
	}

	@Test
	fun aLineThatChangesUnderAHoldEndsIt() {
		start("昨日の約束を")
		val word = waitForWord("約束、やくそく")
		finger("DOWN", word)
		waitFor("the magnifier") { magnified() != null }
		scene("誰もいないはずなのに。")
		waitFor("it to close") { magnified() == null && find("誰、だれ") != null }
		finger("UP", word)
		SystemClock.sleep(700)
		assertEquals("nothing opened", null, find("Word after"))
		tapWord("誰、だれ")
		waitFor("words to open as before") { find("Word after") != null }
	}

	@Test
	fun theMagnifierFitsInEveryShape() {
		try {
			lensIn("high-text", screen.width(), screen.height(), 60)
			lensIn("folded-side", 2376, 968, 700)
			run("settings put system font_scale 2.0")
			lensIn("large", screen.width(), screen.height(), SceneActivity.TOP)
			lensIn("large-folded-upright", 968, 2376, 1200)
		} finally {
			run("settings put system font_scale 1.0")
			run("wm size reset")
		}
	}

	private fun lensIn(name: String, width: Int, height: Int, top: Int) {
		shape(width, height, top)
		start("昔の学校の", "--ei top $top")
		val word = waitForWord("学校、がっこう")
		finger("DOWN", word)
		waitFor("the magnifier in $name") { magnified() != null }
		shot("lens-$name")
		val frame = magnified()!!
		assertTrue("$name: $frame is on the screen", Rect(0, 0, width, height).contains(frame))
		assertTrue("$name: $frame is off the text", !Rect.intersects(frame, word))
		finger("MOVE", Rect(0, height - 4, 4, height))
		waitFor("it to let go") { magnified() == null }
		shot("lens-away-$name")
		finger("UP", Rect(0, height - 4, 4, height))
	}

	private fun finger(does: String, at: Rect) {
		run("input motionevent $does ${at.centerX()} ${at.centerY()}")
	}

	/** The blue frame around the magnified word. The line under a word is blue too, but never this high. */
	private fun magnified(): Rect? {
		val seen = shell.takeScreenshot().run { copy(android.graphics.Bitmap.Config.ARGB_8888, false) }
		val pixels = IntArray(seen.width * seen.height).also { seen.getPixels(it, 0, seen.width, 0, 0, seen.width, seen.height) }
		val blue = Rect()
		for (y in 0 until seen.height) {
			val columns = (0 until seen.width).filter { pixels[y * seen.width + it] == Ink.SKY }
			if (columns.isNotEmpty()) {
				val row = Rect(columns.first(), y, columns.last() + 1, y + 1)
				// Rows of one frame follow each other.
				if (blue.isEmpty || y == blue.bottom) blue.union(row) else if (blue.height() < FRAME) blue.set(row) else break
			}
		}
		return blue.takeIf { it.height() >= FRAME }
	}

	@Test
	fun wordsStillOpenWithoutYomuAndCanBeAskedAgain() {
		val yomu = Yomu()
		connected(yomu)
		yomu.close()
		start("昨日の約束を")
		tapWord("約束、やくそく")
		waitFor("the word to say so") { find("Your yomu isn’t answering") != null }
		shot("card-no-answer")
		Yomu(yomu.port).use {
			tap("Try again")
			waitFor("the meaning") { find("約束、やくそく. promise; appointment. All meanings") != null }
		}
	}

	@Test
	fun pausedAWordIsTheGames() {
		start("昨日の約束を")
		val at = waitForWord("約束、やくそく")
		tap(TAB)
		tap("Pause yomu")
		waitFor("the words to go") { find("約束、やくそく") == null }
		// Android takes a frame or two to stop giving touches to a window that is gone.
		SystemClock.sleep(500)
		assertEquals("they stay gone", null, find("約束、やくそく"))
		tap(at)
		waitFor("the game to hear it") { game() == listOf("touch") }
	}

	@Test
	fun theAppConnectsToYomu() = Yomu().use { yomu ->
		run("am start -W -n ${app.packageName}/dev.masshiro.yomu.MainActivity")
		waitFor("the form") { appFind("Connect") != null }
		fun type(where: String, what: String) {
			appTap(where)
			run("input text $what")
		}
		type("yomu_address", "127.0.0.1:${yomu.port}")
		type("yomu_token", "wrong")
		connect()
		waitFor("it to say no") { appFind("http://127.0.0.1:${yomu.port} is there, but doesn’t take this token.") != null }
		assertEquals(null, settings.token)
		type("yomu_token", "let-me-in")
		connect()
		waitFor("it to connect") { appFind("Connected to http://127.0.0.1:${yomu.port}") != null }
		shot("connected")
		assertEquals("let-me-in", settings.token)
		assertTrue("the token is not kept as it is", app.getSharedPreferences("yomu", 0).all.values.none { "$it".contains("let-me-in") })
	}

	private fun connect() {
		run("input keyevent KEYCODE_ESCAPE")
		SystemClock.sleep(500)
		waitFor("the button") { appFind("Connect") != null }
		tap(appFind("Connect")!!)
	}

	private fun appFind(words: String): Rect? = shell.rootInActiveWindow?.let(::all)
		?.firstOrNull { it.isVisibleToUser && it.text?.toString() == words }
		?.let { node -> Rect().also(node::getBoundsInScreen) }

	private fun connected(yomu: Yomu) {
		settings.address = "http://127.0.0.1:${yomu.port}"
		settings.token = "let-me-in"
	}

	private fun waitForWord(spoken: String): Rect {
		waitFor(spoken) { find(spoken) != null }
		return find(spoken)!!
	}

	/** The word in the game's own text: the card says the same words, higher or lower. */
	private fun tapWord(spoken: String) {
		waitFor(spoken) { words(spoken) != null }
		tap(words(spoken)!!)
	}

	private fun words(spoken: String): Rect? = shell.windows
		.filter { it.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
		.mapNotNull { it.root }.flatMap(::all)
		.firstOrNull { it.className == "android.widget.Button" && it.contentDescription?.toString() == spoken }
		?.let { node -> Rect().also(node::getBoundsInScreen) }

	@Test
	fun whatIsReadAndLookedUpReachesYomu() = Yomu().use { yomu ->
		connected(yomu)
		settings.choose(game, Story("tower", "The tower"))
		val before = System.currentTimeMillis()
		start("昨日の約束を忘れていた。")
		tapWord("約束、やくそく")
		waitFor("the card") { find("Word after") != null }
		assertEquals("in a file before it is sent", listOf("昨日の約束を忘れていた。"), waitingLines())
		assertEquals("a line still being read stays here", emptyList<JSONObject>(), yomu.lines())
		// Passing over a word isn't looking it up; staying on it is.
		tap("Word after")
		tap("Word after")
		SystemClock.sleep(1_500)

		scene("誰もいないはずなのに。")
		waitFor("the lookups") { yomu.lookups().size == 2 }
		val first = yomu.lines().single()
		assertEquals("昨日の約束を忘れていた。", first.getString("text"))
		assertEquals("tower", first.getString("work"))
		assertTrue("$first", first.getLong("ts") in before..System.currentTimeMillis() && first.getLong("readMs") in 1_500..60_000)
		assertEquals(listOf("約束", "忘れる"), yomu.lookups().map { it.getJSONObject("payload").getString("lemma") })
		assertTrue("each is filed under its line", yomu.lookups().all { it.getInt("lineId") == Yomu.LINE })

		waitFor("the second line") { lines().lastOrNull() == "Appeared 誰もいないはずなのに。" }
		run("input keyevent KEYCODE_HOME")
		waitFor("the line that was on the screen") { yomu.lines().size == 2 }
		scene("誰もいないはずなのに。")
		waitFor("it again") { lines().count { it == "Appeared 誰もいないはずなのに。" } == 2 }
		run("input keyevent KEYCODE_HOME")
		waitFor("its longer time") { yomu.lines().size == 3 }
		val (left, back) = yomu.lines().drop(1)
		assertEquals("it is the same line", left.getString("id"), back.getString("id"))
		assertTrue(back.getLong("readMs") > left.getLong("readMs"))
		waitFor("nothing to be left") { waitingLines().isEmpty() }
	}

	@Test
	fun linesWaitForYomuAndForTheirStory() {
		val gone = Yomu()
		connected(gone)
		gone.close()
		start("昨日の約束を忘れていた。")
		waitFor("the line") { lines().size == 1 }
		tap(TAB)
		tap("Choose the story, to send its lines to your yomu")
		waitFor("the choice") { appFind("Start this story") != null }
		waitFor("it to say why there are none") { appFind("Your yomu isn’t answering, so its stories can’t be shown. You can still start a new one.") != null }
		appTap("story_title")
		run("input text Clock%sTower")
		run("input keyevent KEYCODE_ESCAPE")
		waitFor("yomu to leave the game") { find(TAB) == null }
		shot("story-new")
		tap(appFind("Start this story")!!)
		waitFor("the game again") { find(TAB) != null }
		assertEquals("clock-tower", settings.story(game)!!.slug)
		assertEquals(listOf("昨日の約束を忘れていた。"), waitingLines())
		run("am start -W -n ${app.packageName}/dev.masshiro.yomu.MainActivity")
		waitFor("it to say so") { appFind("1 line is on the phone and not in your yomu yet.") != null }
		shot("waiting")

		Yomu(gone.port).use { yomu ->
			scene("昨日の約束を忘れていた。")
			waitFor("the line to be sent") { yomu.lines().isNotEmpty() }
			assertEquals("clock-tower", yomu.lines().first().getString("work"))
			assertEquals("Clock Tower", yomu.lines().first().getString("title"))
		}
	}

	@Test
	fun aStoryIsPickedAndItsNamesStayWhole() = Yomu().use { yomu ->
		connected(yomu)
		start("桐嶺ユイは笑った。")
		tap(TAB)
		tap("Choose the story, to send its lines to your yomu")
		waitFor("yomu's stories") { appFind("The tower") != null }
		waitFor("yomu to leave the game") { find(TAB) == null }
		shot("story-pick")
		tap(appFind("The tower")!!)
		waitFor("the name") { find("桐嶺ユイ、きりみねゆい") != null }
		assertEquals(Story("tower", "The tower"), settings.story(game))
		tap(TAB)
		waitFor("the menu to say it") { find("Story: The tower") != null }
		shot("menu-story")
	}

	@Test
	fun theMenuFitsWithLargeTextOnAFoldedPhone() {
		try {
			run("settings put system font_scale 2.0")
			settings.choose(game, Story("tower", "The tower and the girl who never once rang its bell"))
			shape(2376, 968, 700)
			start("昔の学校の", "--ei top 700")
			tap(TAB)
			waitFor("the menu") { find("Pause yomu") != null }
			shot("menu-large")
			assertTrue("${find("Pause yomu")}", find("Pause yomu")!!.top >= 0)
		} finally {
			run("settings put system font_scale 1.0")
			run("wm size reset")
		}
	}

	@Test
	fun aDraggedCardStaysThereAndTheNextOneOpensThere() = Yomu().use { yomu ->
		connected(yomu)
		start("昔の学校の/覚えてる？", "--ez bright true")
		tapWord("学校、がっこう")
		waitFor("the meaning") { find("学校、がっこう. school. All meanings") != null }
		val automatic = find("Word before")!!
		val grip = find(GRIP)!!
		assertTrue("$grip is large enough to press", grip.height() >= 24 * dp && grip.width() >= 48 * dp - 1)
		finger("DOWN", grip)
		finger("MOVE", grip.by(100, 300))
		shot("move")
		finger("MOVE", Rect(SceneActivity.LEFT + 500, SceneActivity.TOP, SceneActivity.LEFT + 502, SceneActivity.TOP + 2))
		shot("move-covers")
		val far = Rect(1300, 1300, 1302, 1302)
		finger("MOVE", far)
		finger("UP", far)
		waitFor("the card where it was put") { find("Word before")!!.top > 1200 }
		val put = find("Word before")!!
		shot("move-rest")
		assertTrue("the word stays open", find("学校、がっこう. school. All meanings") != null)

		tapWord("覚え、おぼえ")
		waitFor("the next word") { find("Not in the dictionary") != null }
		assertEquals(put, find("Word before"))
		tap(OPEN_TAB)
		waitFor("it to go") { find("Word before") == null }
		scene("昔の学校の", "--ez bright true")
		waitFor("the new line's words") { find("覚え、おぼえ") == null && find("学校、がっこう") != null }
		tapWord("学校、がっこう")
		waitFor("the card in the player's place") { find("Word before") == put }
		tap("学校、がっこう. school. All meanings")
		waitFor("the list") { find("1  school  noun") != null }
		val list = find("Close")!!
		assertTrue("$list grows from there and stays on the screen", Rect(0, 0, screen.width(), screen.height()).contains(list))
		shot("move-list")
		tap("Close")
		waitFor("the card again") { find("1  school  noun") == null }
		SystemClock.sleep(500)

		// By the card itself, back to where it goes by itself.
		val from = find("学校、がっこう. school. All meanings")!!
		finger("DOWN", from)
		finger("MOVE", from.by(0, -100))
		val home = from.by(automatic.left - put.left + 20, automatic.top - put.top + 20)
		finger("MOVE", home)
		shot("move-near")
		finger("UP", home)
		waitFor("its automatic place") { find("Word before") == automatic }
		assertEquals("the drag was no press", null, find("1  school  noun"))
		assertEquals(null, settings.ownPlace(here()))
		assertEquals("the game heard none of it", emptyList<String>(), game())
	}

	@Test
	fun theCardMovesWithoutDragging() {
		start("昔の学校の")
		tapWord("学校、がっこう")
		waitFor("the card") { find("Word before") != null }
		val before = find("Word before")!!
		tap(GRIP)
		waitFor("the buttons") { find("Move up") != null && find("Word before") == null }
		repeat(3) { tap("Move down") }
		tap("Move right")
		shot("move-buttons")
		tap("Done")
		waitFor("the card") { find("Word before") != null }
		val step = Math.round(24 * dp)
		assertEquals(before.by(step, 3 * step), find("Word before"))

		tap(GRIP)
		tap("Automatic place")
		tap("Done")
		waitFor("the card where it was") { find("Word before") == before }
		tap(GRIP)
		tap("Hide")
		waitFor("it to be put away") { find("yomu: 学校 is put away. Brings it back") != null && find("Move up") == null }
		assertEquals("the game heard none of it", emptyList<String>(), game())
	}

	@Test
	fun onePressPutsTheCardAwayAndOneBringsItBack() = Yomu().use { yomu ->
		connected(yomu)
		settings.choose(game, Story("tower", "The tower"))
		start("昨日の約束を忘れていた。", "--ei band 500")
		tapWord("約束、やくそく")
		waitFor("the meaning") { find("promise; appointment") != null }
		val card = find("Word before")!!
		tap("All meanings")
		waitFor("the list") { find("2  rule  noun") != null }
		tap(OPEN_TAB)
		waitFor("nothing over the game") { find("Word before") == null && find("2  rule  noun") == null && find(GRIP) == null }
		val back = "yomu: 約束 is put away. Brings it back"
		assertTrue(find(back) != null)
		shot("away")
		assertTrue("words can still be tapped", find("昨日、きのう") != null)
		tap(back)
		waitFor("all of it again") { find("2  rule  noun") != null }
		assertEquals("the same line", null, earlierLine())
		tap("Close")
		waitFor("the card") { find("2  rule  noun") == null }
		SystemClock.sleep(500)
		tap(OPEN_TAB)
		waitFor("it to go") { find(back) != null }

		scene("誰もいないはずなのに。", "--ei band 500")
		waitFor("the next line's words") { find("誰、だれ") != null }
		assertTrue("it is kept over a new line", find(back) != null)
		tap(back)
		waitFor("the card, and which line it is of") { earlierLine() != null && find("promise; appointment") != null }
		shot("away-earlier")
		assertTrue("${find("Word before")} is under the game, like $card", find("Word before")!!.top >= screen.height() - 500)
		waitFor("the first line to be with yomu") { yomu.lines().isNotEmpty() }
		tap("Word after")
		tap("Word after")
		SystemClock.sleep(1_500)
		run("input keyevent KEYCODE_HOME")
		waitFor("the lookups") { yomu.lookups().size == 2 }
		assertEquals(listOf("約束", "忘れる"), yomu.lookups().map { it.getJSONObject("payload").getString("lemma") })
		assertEquals("the word went with its own line", "昨日の約束を忘れていた。", yomu.linesBeforeLookup(1))
	}

	@Test
	fun holdingTheTabOpensTheMenuWhateverIsOpenAndAnotherWordReplacesWhatWasPutAway() {
		start("昔の学校の")
		tapWord("学校、がっこう")
		waitFor("the card") { find("Word before") != null }
		val at = find(OPEN_TAB)!!
		tap(at)
		waitFor("it to be put away") { find("yomu: 学校 is put away. Brings it back") != null }
		run("input swipe ${at.centerX()} ${at.centerY()} ${at.centerX()} ${at.centerY()} 900")
		waitFor("the menu") { find("Pause yomu") != null }
		run("input tap 1500 300")
		waitFor("only the menu to close") { find("Pause yomu") == null && find("yomu: 学校 is put away. Brings it back") != null }
		tapWord("昔、むかし")
		waitFor("the other card") { find(OPEN_TAB) != null }
		tapWord("昔、むかし")
		waitFor("nothing to be left") { find(TAB) != null }
	}

	@Test
	fun movingFitsInEveryShape() {
		try {
			movedIn("folded-side", 2376, 968, 700)
			run("settings put system font_scale 2.0")
			movedIn("large", screen.width(), screen.height(), SceneActivity.TOP)
			movedIn("large-folded-upright", 968, 2376, 1200)
		} finally {
			run("settings put system font_scale 1.0")
			run("wm size reset")
		}
	}

	private fun movedIn(name: String, width: Int, height: Int, top: Int) {
		shape(width, height, top)
		start("昔の学校の", "--ei top $top --ez bright true")
		tapWord("学校、がっこう")
		waitFor("the card in $name") { find(GRIP) != null }
		tap(GRIP)
		val whole = Rect(0, 0, width, height)
		for (button in listOf("Move left", "Move up", "Move down", "Move right", "Automatic place", "Hide", "Done")) {
			waitFor(button) { find(button) != null }
			val at = find(button)!!
			assertTrue("$name: $button is whole, $at", whole.contains(at) && at.height() >= 48 * dp - 1 && at.width() >= 48 * dp - 1)
		}
		repeat(3) { tap("Move up") }
		shot("move-buttons-$name")
		tap("Done")
		waitFor("the bar") { find(GRIP) != null }
		val grip = find(GRIP)!!
		finger("DOWN", grip)
		finger("MOVE", grip.by(0, -60))
		finger("MOVE", Rect(width - 4, 0, width, 4))
		shot("move-$name")
		finger("UP", Rect(width - 4, 0, width, 4))
		waitFor("the card in the corner") { find(GRIP)?.top == 0 }
		assertTrue("$name: ${find("Word after")}", whole.contains(find("Word after")!!))
		assertTrue("$name: ${find(GRIP)} can be pressed there", find(GRIP)!!.height() >= 24 * dp - 1)
	}

	private val dp = app.resources.displayMetrics.density

	private fun Rect.by(dx: Int, dy: Int) = Rect(this).apply { offset(dx, dy) }

	/** The line a brought back card says it is of. */
	private fun earlierLine() = shell.windows
		.filter { it.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
		.mapNotNull { it.root }.flatMap(::all)
		.firstOrNull { it.text?.startsWith("An earlier line") == true }?.text?.toString()

	private fun waitingLines(): List<String> = Outbox.of(app).readableDatabase.rawQuery("SELECT text FROM lines ORDER BY n", null).use { rows ->
		generateSequence { if (rows.moveToNext()) rows.getString(0) else null }.toList()
	}

	private fun appTap(id: String) {
		tap(shell.rootInActiveWindow.findAccessibilityNodeInfosByViewId("${app.packageName}:id/$id").first().let { node -> Rect().also(node::getBoundsInScreen) })
		SystemClock.sleep(500)
	}

	/** The owner's yomu, as far as the phone talks to it. */
	private class Yomu(at: Int = 0) : Closeable {
		private val socket = ServerSocket(at, 5, InetAddress.getByName("127.0.0.1"))
		val port = socket.localPort
		val asked: MutableList<String> = Collections.synchronizedList(ArrayList())
		private val sent: MutableList<Pair<String, JSONObject>> = Collections.synchronizedList(ArrayList())

		fun lines() = sent.toList().filter { it.first == "/api/phone/lines" }.map { it.second }
		/** The line that was sent last before that lookup. */
		fun linesBeforeLookup(at: Int): String {
			val all = sent.toList()
			val lookup = all.withIndex().filter { it.value.first == "/api/phone/events" }[at].index
			return all.take(lookup).last { it.first == "/api/phone/lines" }.second.getString("text")
		}
		fun lookups() = sent.toList().filter { it.first == "/api/phone/events" }.map { it.second }

		init {
			thread {
				try {
					while (true) socket.accept().use(::answer)
				} catch (_: IOException) {
					// Closed: the test is over.
				}
			}
		}

		private fun answer(from: Socket) {
			val input = from.getInputStream()
			val head = StringBuilder()
			while (!head.endsWith("\r\n\r\n")) head.append(input.read().also { if (it < 0) return }.toChar())
			val lines = head.lines()
			val path = URLDecoder.decode(lines.first().split(' ')[1], "UTF-8")
			val token = lines.first { it.startsWith("Authorization") }.substringAfter(": ")
			if ("define" in path) asked += "${path.substringAfter('?')} $token"
			val length = lines.find { it.startsWith("Content-Length") }?.substringAfter(": ")?.toInt() ?: 0
			if (length > 0) sent += path to JSONObject(input.readNBytes(length).decodeToString())
			val body = when {
				"lines" in path -> """{"accepted":1,"lines":[{"id":$LINE,"text":""}]}"""
				"works" in path -> """{"works":[{"slug":"tower","title":"The tower"},{"slug":"bell","title":"The bell"}]}"""
				"names" in path -> """{"names":[{"surface":"桐嶺ユイ","reading":"きりみねゆい"}]}"""
				"define" !in path -> "{}"
				"約束" in path -> """{"entries":[{"kanji":["約束"],"kana":["やくそく"],"senses":[
					{"pos":["n","vs"],"gloss":["promise","appointment"]},{"pos":["n"],"gloss":["rule"]}]}]}"""
				"学校" in path -> """{"entries":[{"kanji":["学校"],"kana":["がっこう"],"senses":[{"pos":["n"],"gloss":["school"]}]}]}"""
				else -> """{"entries":[]}"""
			}.toByteArray()
			val code = if (token == "Bearer let-me-in") "200 OK" else "401 No"
			from.getOutputStream().apply {
				write("HTTP/1.1 $code\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
				write(body)
				flush()
			}
		}

		override fun close() = socket.close()

		companion object {
			const val LINE = 41
		}
	}

	@Test
	fun theTabGoesWhereItIsDraggedAndStaysThere() {
		start("古い塔の鐘が鳴った。")
		val put = dragsAcrossAndBack()
		run("input keyevent KEYCODE_HOME")
		waitFor("the tab to go") { find(TAB) == null }
		scene("古い塔の鐘が鳴った。")
		waitFor("the tab where it was put") { find(TAB) == put }
	}

	/** Skipped where the phone has no back swipe, and no emulator tried so far has one that works. */
	@Test
	fun theBackSwipeLeavesTheTabAlone() {
		start("古い塔の鐘が鳴った。")
		run("input swipe 2 1400 700 1400 200")
		SystemClock.sleep(2_000)
		assumeTrue("no back swipe here", "back" in game())
		run("logcat -c")
		dragsAcrossAndBack()
	}

	/** From the very edge to the other side, back, and across again. Returns where it ended. */
	private fun dragsAcrossAndBack(): Rect {
		run("input swipe 2 ${tab().centerY()} ${screen.width() - 200} 500 400")
		waitFor("the tab at the other edge") { find(TAB)?.right == screen.width() }
		val put = tab()
		assertTrue("$put is where it was let go", abs(put.centerY() - 500) < 20)
		run("input swipe ${screen.width() - 2} 500 200 500 400")
		waitFor("the tab back on the left") { find(TAB)?.left == 0 }
		run("input swipe 2 500 ${screen.width() - 200} 500 400")
		waitFor("the tab at the other edge again") { find(TAB) == put }
		assertEquals("the game heard none of it", emptyList<String>(), game())
		return put
	}

	@Test
	fun theTabKeepsOffTheText() {
		start("古い塔の鐘が鳴った。")
		val from = tab()
		settings.mark(Overlay.Game(game, Box(0, 0, screen.width(), screen.height())), Box(0, 800, 1200, 1100))
		run("input swipe ${from.centerX()} ${from.centerY()} 100 900 400")
		waitFor("the tab above the text") { find(TAB)?.bottom == 800 }
	}

	@Test
	fun marksAGamesTextByDraggingAndReadsIt() {
		unmarked()
		scene("古い塔の鐘が鳴った。")
		serviceOn()
		tap("yomu: something needs you. Opens the menu")
		tap("Mark the game’s text")
		waitFor("the box") { find("Next") != null }
		shot("mark")

		// The box starts wide and low in the picture; its bottom right corner goes first, then the whole of it.
		val start = Box(screen.width() * 15 / 100, screen.height() * 72 / 100, screen.width() * 85 / 100, screen.height() * 92 / 100)
		val corner = (10 * dp).toInt()
		drag(start.right + corner, start.bottom + corner, start.left + 900 + corner, start.top + 200 + corner)
		drag(start.left + 450, start.top + 100, SceneActivity.LEFT + 410, SceneActivity.TOP + 30)
		shot("marked")
		tap("Next")
		waitFor("the text") { find("古い塔の鐘が鳴った。") != null }
		shot("check")
		assertEquals("nothing reached the game", emptyList<String>(), game())
		tap("Yes, start reading")
		waitFor("the line") { lines().lastOrNull() == "Appeared 古い塔の鐘が鳴った。" }
		val box = settings.box(here())!!
		assertTrue("$box", abs(box.left - (SceneActivity.LEFT - 40)) <= 3 && abs(box.width - 900) <= 3 && abs(box.height - 200) <= 3)
		assertTrue(find(TAB) != null)
	}

	@Test
	fun movesTheBoxWithButtonsAndCancelKeepsTheOldOne() {
		start("古い塔の鐘が鳴った。")
		val old = settings.box(here())!!
		openMarking()
		tap("Move without dragging", "Use buttons")
		tap("Left")
		waitFor("only the arrows that fit") { find("Move up by 1") == null }
		repeat(3) { tap("Move right by 1") }
		shot("buttons")
		tap("Next")
		tap("Yes, start reading")
		waitFor("the box") { settings.box(here()) != old }
		assertEquals(old.copy(left = old.left + 3), settings.box(here()))

		openMarking()
		tap("Move without dragging", "Use buttons")
		tap("Move down by 1")
		tap("Drag instead")
		tap("Cancel")
		waitFor("the tab") { find(TAB) != null }
		assertEquals(old.copy(left = old.left + 3), settings.box(here()))
	}

	@Test
	fun saysWhenNothingIsInTheBox() {
		start("古い塔の鐘が鳴った。")
		scene("")
		openMarking()
		tap("Next")
		waitFor("it to say so") { find("yomu found no text in the box") != null }
		tap("Adjust the box")
		waitFor("the box again") { find("Next") != null }
	}

	@Test
	fun aBoxFromAnotherShapeIsMovedAndAskedAbout() {
		unmarked()
		val folded = Box(0, 0, screen.width() / 2, screen.height() / 2)
		val box = Box((SceneActivity.LEFT - 40) / 2, (SceneActivity.TOP - 40) / 2, (SceneActivity.LEFT + 900) / 2, (SceneActivity.TOP + 260) / 2)
		settings.mark(Overlay.Game(game, folded), box)
		scene("古い塔の鐘が鳴った。")
		serviceOn()
		waitFor("the question") { find("It reads: 古い塔の鐘が鳴った。") != null }
		shot("moved")
		val fits = find("It fits")!!
		assertTrue("$fits is whole", fits.height() >= 48 * app.resources.displayMetrics.density - 1)
		assertEquals(null, settings.box(here()))
		tap("It fits")
		waitFor("the line") { lines().lastOrNull() == "Appeared 古い塔の鐘が鳴った。" }
	}

	/** A chosen game nothing else is known of. */
	private fun unmarked() {
		app.getSharedPreferences("yomu", 0).edit().clear().commit()
		app.deleteDatabase("meanings.db")
		Outbox.of(app).writableDatabase.run {
			delete("lines", null, null)
			delete("lookups", null, null)
		}
		settings.games = setOf(game)
		settings.keepsReadings = true
	}

	private fun here() = Overlay.Game(game, Box(0, 0, screen.width(), screen.height()))

	private fun openMarking() {
		tap(TAB)
		tap("Mark the text again")
		waitFor("the box") { find("Next") != null }
	}

	private fun drag(x: Int, y: Int, toX: Int, toY: Int) {
		// Slow, or the finger is thrown rather than put down.
		run("input draganddrop $x $y $toX $toY 700")
	}

	/** For a person to look at afterwards: the script fetches them. */
	private fun shot(name: String) {
		SystemClock.sleep(300)
		run("screencap -p /sdcard/Download/yomu-$name.png")
	}

	private fun start(rows: String, extras: String = "") {
		scene(rows, extras)
		serviceOn()
		waitFor("the tab") { find(TAB) != null }
	}

	private fun tab(): Rect = find(TAB) ?: throw AssertionError("no tab")

	/** Whichever of these is there: a smaller screen has shorter words. */
	private fun tap(vararg words: String) {
		waitFor(words.first()) { words.any { find(it) != null } }
		tap(words.firstNotNullOf(::find))
	}

	private fun tap(at: Rect) {
		run("input tap ${at.centerX()} ${at.centerY()}")
	}

	/** Where something of yomu's stands, by what a screen reader would say of it. */
	private fun find(words: String): Rect? = shell.windows
		.filter { it.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
		.mapNotNull { it.root }
		.flatMap(::all)
		.firstOrNull { it.isVisibleToUser && (it.text?.toString() == words || it.contentDescription?.toString() == words) }
		?.let { node -> Rect().also(node::getBoundsInScreen) }

	private fun all(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> =
		listOf(node) + (0 until node.childCount).mapNotNull(node::getChild).flatMap(::all)

	/** What the game itself was given. */
	private fun game() = run("logcat -d -v raw -s yomu-scene").lines().filter { it.isNotBlank() && !it.startsWith("-----") }

	private fun scene(rows: String, extras: String = "") {
		run("am start -W -n $game/dev.masshiro.yomu.SceneActivity ${if (rows.isEmpty()) "" else "--es rows $rows"} $extras")
		SystemClock.sleep(150)
	}

	private fun serviceOn() {
		run("logcat -c")
		run("settings put secure enabled_accessibility_services ${app.packageName}/dev.masshiro.yomu.ReaderService")
		waitFor("the service to start") { bound() }
		// The tests look for yomu's windows, which Android only lists when asked to.
		shell.serviceInfo = shell.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
	}

	private fun serviceOff() {
		run("settings delete secure enabled_accessibility_services")
		waitFor("the service to stop") { !bound() }
		SystemClock.sleep(500)
	}

	private fun bound() = "Bound services:{Service[label=yomu" in run("dumpsys accessibility")

	private fun rows() = File(kept, "readings.jsonl").takeIf { it.exists() }?.readLines().orEmpty().map(::JSONObject)

	private fun lines() = rows().filter { it.has("line") }.map { "${it.getString("event")} ${it.getString("line")}" }

	private fun log() = run("logcat -d -v raw -s yomu:I").lines().filter { it.isNotBlank() && !it.startsWith("-----") }

	private fun place(glyph: String): Rect {
		val (left, top, right, bottom) = glyph.substringAfter(' ').split(',').map(String::toInt)
		return Rect(left, top, right, bottom)
	}

	private fun waitFor(what: String, atMost: Long = 15_000, happened: () -> Boolean) {
		val end = SystemClock.elapsedRealtime() + atMost
		while (!happened()) {
			if (SystemClock.elapsedRealtime() > end) throw AssertionError("waited for $what; log ${log()}; lines ${rows()}")
			SystemClock.sleep(200)
		}
	}

	private fun run(command: String): String =
		ParcelFileDescriptor.AutoCloseInputStream(shell.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
