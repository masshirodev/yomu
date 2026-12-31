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
import java.io.File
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
		val dp = app.resources.displayMetrics.density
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

	private fun start(rows: String) {
		scene(rows)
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
