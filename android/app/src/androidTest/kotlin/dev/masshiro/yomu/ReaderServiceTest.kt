package dev.masshiro.yomu

import android.app.UiAutomation
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry
import dev.masshiro.yomu.core.Box
import java.io.File
import kotlin.math.abs
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The real service, reading a drawn game. For an emulator: it switches accessibility services. */
class ReaderServiceTest {
	private val phone = InstrumentationRegistry.getInstrumentation()
	private val app = phone.targetContext
	private val game = phone.context.packageName
	private val settings = Settings(app)
	// Without the flag, a test turns every accessibility service off.
	private val shell = phone.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
	private val kept = File(app.getExternalFilesDir(null), "readings")

	@Before
	fun start() {
		serviceOff()
		kept.deleteRecursively()
		val screen = app.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
		settings.games = setOf(game)
		settings.keepsReadings = true
		settings.mark(
			game,
			Box(0, 0, screen.width(), screen.height()),
			Box(SceneActivity.LEFT - 40, SceneActivity.TOP - 40, SceneActivity.LEFT + 900, SceneActivity.TOP + 260),
		)
	}

	@After
	fun stop() {
		run("am force-stop $game")
		serviceOff()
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

	private fun scene(rows: String, extras: String = "") {
		run("am start -W -n $game/dev.masshiro.yomu.SceneActivity ${if (rows.isEmpty()) "" else "--es rows $rows"} $extras")
		SystemClock.sleep(150)
	}

	private fun serviceOn() {
		run("logcat -c")
		run("settings put secure enabled_accessibility_services ${app.packageName}/dev.masshiro.yomu.ReaderService")
	}

	private fun serviceOff() {
		run("settings delete secure enabled_accessibility_services")
		SystemClock.sleep(500)
	}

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
