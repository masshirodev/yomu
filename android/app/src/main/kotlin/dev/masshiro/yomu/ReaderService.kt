package dev.masshiro.yomu

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Journal
import dev.masshiro.yomu.core.KeptLine
import dev.masshiro.yomu.core.LineEvent
import dev.masshiro.yomu.core.LineKeeper
import dev.masshiro.yomu.core.Look
import dev.masshiro.yomu.core.Reading
import dev.masshiro.yomu.core.Sight
import dev.masshiro.yomu.core.Splitter
import dev.masshiro.yomu.core.Trouble
import dev.masshiro.yomu.core.Word
import dev.masshiro.yomu.core.withNames
import java.util.UUID
import dev.masshiro.yomu.core.moved
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Reads the marked box of a chosen game while that game is in front, and nothing
 * at any other time: leaving the game stops it, coming back starts it again.
 */
class ReaderService : AccessibilityService() {
	private val main = Handler(Looper.getMainLooper())
	private val settings by lazy { Settings(this) }
	private val kept by lazy { Kept(this) }
	private var eyes: Eyes? = null
	private val dictionary by lazy { Dictionary(this, settings) }

	/** Splits lines into words. Its dictionary takes a moment to read, so that begins with the first game. */
	private val thinking = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue(), ThreadPoolExecutor.DiscardPolicy())
	private val splitter by lazy { Splitter() }

	private val outbox by lazy { Outbox.of(this) }
	/** By game: a line goes on when its game comes back to the front, in another shape too. */
	private val journals = HashMap<String, Journal>()

	private var watch: Watch? = null
	private val nextStep = Runnable { step() }

	/** Games the player paused; they stay so until started again, or until the phone is restarted. */
	private val paused = HashSet<String>()

	/** One game on one shape of screen, from when it came to the front until it leaves. */
	private inner class Watch(val game: Overlay.Game) : Overlay.Asks {
		val lines = LineKeeper()
		val sight = Sight()
		val journal = journals.getOrPut(game.name) { Journal(outbox.of(game.name), { UUID.randomUUID().toString() }, System::currentTimeMillis) }
		val overlay = Overlay(this@ReaderService, settings, game, dictionary, this)
		/** The line on screen, while its words may be shown. */
		var line: Reading? = null
		/** A picture is being read, or the next is due. */
		var busy = false
		/** Goes up with every touch on the game: a reading begun before it is of the old line. */
		var touches = 0
		/** The game may have changed what surrounds it since it was last looked for. */
		var wantsRoom = true

		override fun pause(paused: Boolean) {
			if (paused) this@ReaderService.paused += game.name else this@ReaderService.paused -= game.name
			Log.i(TAG, if (paused) "paused" else "resumed")
			overlay.paused = paused
			forgetLine()
			step()
		}

		override fun leave() {
			settings.games -= game.name
			stop()
		}

		override fun shut() {
			settings.closed = true
			stop()
		}

		private fun forgetLine() {
			lines.forget()
			journal.lost()
			line = null
		}

		/** Where a box from another shape of screen would be on this one, until the player says. */
		var guess: Box? = null
		private var guessing = false

		override fun shot(then: (Shot?) -> Unit) {
			// What is being read now is of before.
			touches++
			forgetLine()
			val eyes = eyes
			val window = front()
			if (eyes == null || window == null) return then(null)
			eyes.shot(window.id, window.box(), game.screen, dp(8)) { shot -> main.post { if (watch === this) then(shot) } }
		}

		override fun read(shot: Shot, box: Box, then: (String) -> Unit) {
			eyes?.read(shot, box) { reading -> main.post { if (watch === this) then(reading.text) } }
		}

		override fun keepPicture(then: ((Bitmap, Box) -> Unit)?) {
			eyes?.keepNext(then?.let { { picture, window -> main.post { if (watch === this) it(picture, window) else picture.recycle() } } })
		}

		override fun marked() {
			guess = null
			step()
		}

		/** The game has a box, but for another shape: finds the same place here. */
		fun guess() {
			val (box, picture) = settings.elsewhere(game) ?: return
			if (guessing) return
			guessing = true
			shot { shot ->
				val here = shot?.room?.game
				if (here == null) {
					guessing = false
					return@shot again(EVERY * 5)
				}
				guess = box.moved(picture, here).within(game.screen)?.also { overlay.guess(it, shot) }
				step()
			}
		}

		override fun looked(word: Word, line: KeptLine?) = journal.looked(word, line)

		override fun line() = journal.current

		override fun chooseStory() {
			startActivity(StoryActivity.of(this@ReaderService, game.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
		}

		override fun touchedGame() {
			touches++
			forgetLine()
		}
	}

	private val screenOn = object : BroadcastReceiver() {
		override fun onReceive(context: Context, intent: Intent) = lookAround()
	}

	override fun onServiceConnected() {
		eyes = Eyes(this)
		registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))
		lookAround()
	}

	/** A window came, went or changed: the one moment a game can come to the front. */
	override fun onAccessibilityEvent(event: AccessibilityEvent) = lookAround()

	override fun onInterrupt() = Unit

	override fun onDestroy() {
		stop()
		eyes?.let {
			unregisterReceiver(screenOn)
			it.close()
		}
		eyes = null
		thinking.shutdown()
		dictionary.close()
		super.onDestroy()
	}

	private fun lookAround() {
		if (watch?.busy != true) step()
	}

	private fun stop() {
		main.removeCallbacksAndMessages(null)
		watch?.overlay?.close()
		watch?.journal?.away(SystemClock.elapsedRealtime())
		watch?.journal?.lost()
		if (watch != null) Log.i(TAG, "stopped")
		watch = null
	}

	private fun step() {
		val eyes = eyes ?: return
		if (settings.closed) return stop()
		val window = front()
		if (window == null || !awake()) return stop()
		// Now and then Android can't say yet whose window it is, and nothing tells us when it can.
		val name = window.root?.packageName?.toString() ?: return again(EVERY)
		if (name !in settings.games) return stop()

		// Folding or turning the phone moves everything: start over for the new shape.
		val game = Overlay.Game(name, getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.box())
		if (watch?.game != game) {
			stop()
			watch = Watch(game).also { it.overlay.paused = name in paused }
			Log.i(TAG, "reading")
			thinking.execute { splitter }
			settings.story(name)?.let(outbox::askNames)
			outbox.send(now = true)
		}
		val current = watch ?: return
		val marked = settings.box(game)
		if (marked == null) current.overlay.needsYou = true
		current.busy = false
		val box = (marked ?: current.guess).takeUnless { current.overlay.marking || name in paused }
		if (box == null) {
			current.journal.away(SystemClock.elapsedRealtime())
			if (!current.overlay.marking && name !in paused) current.guess()
			return
		}
		val started = SystemClock.elapsedRealtime()
		if (current.overlay.moves) current.journal.away(started) else current.journal.back(started)
		current.busy = true
		val keeps = settings.keepsReadings
		val touches = current.touches
		val roomIn = if (current.wantsRoom) game.screen else null
		eyes.look(window.id, window.box(), box, roomIn, dp(8)) { look, part, room ->
			if (keeps) kept.look(name, look, part)
			main.post {
				if (watch !== current) return@post
				if (room != null) {
					current.overlay.study.room = room
					current.wantsRoom = false
				}
				if (current.touches == touches && name !in paused) seen(current, look, keeps)
				val spent = SystemClock.elapsedRealtime() - started
				again(maxOf(0, EVERY - spent))
			}
		}
	}

	private fun again(wait: Long) {
		main.removeCallbacks(nextStep)
		main.postDelayed(nextStep, wait)
	}

	private fun seen(watch: Watch, look: Look, keeps: Boolean) {
		val before = watch.sight.trouble
		val trouble = watch.sight.next(look, SystemClock.elapsedRealtime())
		if (settings.box(watch.game) == null) {
			// A guess is only worth asking about once text is there to show.
			if (look is Look.Read && look.reading.text.isNotEmpty() && !watch.overlay.marking) watch.overlay.ask(look.reading.text)
			return
		}
		watch.overlay.needsYou = trouble != null
		if (trouble != before) onTrouble(trouble)
		val reading = when (look) {
			is Look.Read -> look.reading
			Look.Flat -> Reading.NOTHING
			// No picture says nothing about the line that was there.
			else -> return
		}
		watch.journal.saw(reading.text)
		val event = watch.lines.next(reading) ?: return
		watch.journal.told(event, SystemClock.elapsedRealtime())
		if (keeps) kept.event(event)
		onLine(watch, event)
	}

	/** The text itself never goes to the phone's log. */
	private fun onLine(watch: Watch, event: LineEvent) {
		Log.i(TAG, "line ${event.javaClass.simpleName}")
		val line = when (event) {
			is LineEvent.Appeared -> event.line.also { watch.wantsRoom = true }
			is LineEvent.Grew -> event.line
			is LineEvent.Reread -> event.line
			LineEvent.Gone -> null
		}
		watch.line = line
		if (line == null) return watch.overlay.study.clear()
		// Words of the line before must not be touched while the new ones are worked out.
		if (event is LineEvent.Appeared) watch.overlay.study.clear()
		thinking.execute {
			val words = splitter.split(line.text).withNames(settings.story(watch.game.name)?.let(settings::names).orEmpty())
			main.post { if (this.watch === watch && watch.line === line) watch.overlay.study.line(line, words) }
		}
	}

	/** Null when it works again. What went wrong is only in the log so far. */
	private fun onTrouble(trouble: Trouble?) {
		Log.i(TAG, "trouble $trouble")
	}

	/** The largest app on the screen, so a small floating one over the game isn't taken for it. */
	private fun front(): AccessibilityWindowInfo? =
		windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
			.maxByOrNull { it.box().run { width.toLong() * height } }

	private fun awake() = getSystemService(PowerManager::class.java).isInteractive

	private fun AccessibilityWindowInfo.box() = Rect().also(::getBoundsInScreen).box()

	private fun Rect.box() = Box(left, top, right, bottom)

	private companion object {
		const val TAG = "yomu"

		/** Android refuses a picture within 333 ms of the last. */
		const val EVERY = 400L
	}
}
