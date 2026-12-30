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
import dev.masshiro.yomu.core.LineEvent
import dev.masshiro.yomu.core.LineKeeper
import dev.masshiro.yomu.core.Look
import dev.masshiro.yomu.core.Reading
import dev.masshiro.yomu.core.Sight
import dev.masshiro.yomu.core.Trouble

/**
 * Reads the marked box of a chosen game while that game is in front, and nothing
 * at any other time: leaving the game stops it, coming back starts it again.
 */
class ReaderService : AccessibilityService() {
	private val main = Handler(Looper.getMainLooper())
	private val settings by lazy { Settings(this) }
	private val kept by lazy { Kept(this) }
	private var eyes: Eyes? = null

	private var watch: Watch? = null
	private val nextStep = Runnable { step() }

	/** One game on one shape of screen, from when it came to the front until it leaves. */
	private class Watch(val game: String, val screen: Box) {
		val lines = LineKeeper()
		val sight = Sight()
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
		super.onDestroy()
	}

	private fun lookAround() {
		if (watch == null) step()
	}

	private fun stop() {
		main.removeCallbacksAndMessages(null)
		if (watch != null) Log.i(TAG, "stopped")
		watch = null
	}

	private fun step() {
		val eyes = eyes ?: return
		val window = front()
		if (window == null || !awake()) return stop()
		// Now and then Android can't say yet whose window it is, and nothing tells us when it can.
		val game = window.root?.packageName?.toString() ?: return again(EVERY)
		if (game !in settings.games) return stop()

		val screen = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.box()
		// Folding or turning the phone moves everything: start over for the new shape.
		if (watch?.game != game || watch?.screen != screen) {
			stop()
			// Nothing marked yet: the next window change looks again.
			if (settings.box(game, screen) == null) return
			watch = Watch(game, screen)
			Log.i(TAG, "reading")
		}
		val current = watch ?: return
		val box = settings.box(game, screen) ?: return stop()
		val started = SystemClock.elapsedRealtime()
		val keeps = settings.keepsReadings
		eyes.look(window.id, Rect().also(window::getBoundsInScreen).box(), box) { look, part ->
			if (keeps) kept.look(game, look, part)
			main.post {
				if (watch !== current) return@post
				seen(current, look, keeps)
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
		if (trouble != before) onTrouble(trouble)
		val reading = when (look) {
			is Look.Read -> look.reading
			Look.Flat -> Reading.NOTHING
			// No picture says nothing about the line that was there.
			else -> return
		}
		val event = watch.lines.next(reading) ?: return
		if (keeps) kept.event(event)
		onLine(event)
	}

	/** Where the panels will hear of a line. The text itself never goes to the phone's log. */
	private fun onLine(event: LineEvent) {
		Log.i(TAG, "line ${event.javaClass.simpleName}")
	}

	/** Where the owner will be told; null when it works again. */
	private fun onTrouble(trouble: Trouble?) {
		Log.i(TAG, "trouble $trouble")
	}

	/** The largest app on the screen, so a small floating one over the game isn't taken for it. */
	private fun front(): AccessibilityWindowInfo? =
		windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
			.maxByOrNull { Rect().also(it::getBoundsInScreen).box().run { width.toLong() * height } }

	private fun awake() = getSystemService(PowerManager::class.java).isInteractive

	private fun Rect.box() = Box(left, top, right, bottom)

	private companion object {
		const val TAG = "yomu"

		/** Android refuses a picture within 333 ms of the last. */
		const val EVERY = 400L
	}
}
