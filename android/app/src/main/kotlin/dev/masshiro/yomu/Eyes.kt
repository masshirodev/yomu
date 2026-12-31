package dev.masshiro.yomu

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.graphics.Bitmap
import android.graphics.Color
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Frame
import dev.masshiro.yomu.core.Look
import dev.masshiro.yomu.core.Reading
import dev.masshiro.yomu.core.Room
import java.io.Closeable
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/** One picture of the game, kept while its text is marked, and the room around the game in it. */
class Shot(val picture: Bitmap, val window: Box, val room: Room)

/** Takes a picture of one window and reads the marked box in it. The picture goes nowhere else. */
class Eyes(private val service: AccessibilityService) : Closeable {
	private val work: ExecutorService = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue()).apply {
		// Android can still hand over a picture after yomu is turned off.
		rejectedExecutionHandler = ThreadPoolExecutor.DiscardPolicy()
	}
	private val ocr = Ocr()

	// The last part read and what it said, in its own pixels: a still line is read once, not all day.
	private var part: Bitmap? = null
	private var said = Reading.NOTHING

	private val wanted = AtomicReference<((Bitmap, Box) -> Unit)?>()

	/**
	 * Gives away the whole of the next picture that [look] takes, once and off the
	 * main thread, with where its window stands. A picture of its own would come
	 * late: Android refuses one so soon after another. Null takes the wish back.
	 */
	fun keepNext(then: ((Bitmap, Box) -> Unit)?) = wanted.set(then)

	/**
	 * Answers off the main thread, with the part that was read when there is one;
	 * it is only good until [then] returns. With [roomIn], the screen, it looks for
	 * the empty space around the game in the same picture.
	 */
	fun look(windowId: Int, window: Box, box: Box, roomIn: Box?, cell: Int, then: (Look, Bitmap?, Room?) -> Unit) {
		service.takeScreenshotOfWindow(
			windowId,
			work,
			object : TakeScreenshotCallback {
				override fun onSuccess(result: ScreenshotResult) {
					var room: Room? = null
					val look = try {
						read(result, window, box) { picture -> room = roomIn?.let { room(picture, window, it, cell) } }
					} catch (e: Exception) {
						Look.Failed(e.toString())
					}
					then(look, part.takeIf { look is Look.Read }, room)
				}

				override fun onFailure(code: Int) = then(
					if (code == AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) Look.Refused
					else Look.Failed("code $code"),
					null,
					null,
				)
			},
		)
	}

	/** One picture to keep, off the main thread; null when Android gives none. [cell] is how finely to look for room. */
	fun shot(windowId: Int, window: Box, screen: Box, cell: Int, then: (Shot?) -> Unit) = shot(windowId, window, screen, cell, 3, then)

	private fun shot(windowId: Int, window: Box, screen: Box, cell: Int, tries: Int, then: (Shot?) -> Unit) {
		service.takeScreenshotOfWindow(
			windowId,
			work,
			object : TakeScreenshotCallback {
				override fun onSuccess(result: ScreenshotResult) = then(picture(result)?.let { Shot(it, window, room(it, window, screen, cell)) })

				override fun onFailure(code: Int) {
					if (code != AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT || tries == 0) return then(null)
					Thread.sleep(TOO_SOON)
					shot(windowId, window, screen, cell, tries - 1, then)
				}
			},
		)
	}

	/** What stands in a box of a kept picture, off the main thread. */
	fun read(shot: Shot, box: Box, then: (Reading) -> Unit) = work.execute {
		val crop = Frame(shot.window, shot.picture.width, shot.picture.height).crop(box)
		then(
			if (crop == null) Reading.NOTHING
			else ocr.read(Bitmap.createBitmap(shot.picture, crop.left, crop.top, crop.width, crop.height)),
		)
	}

	private fun room(picture: Bitmap, window: Box, screen: Box, cell: Int): Room {
		val pixels = IntArray(picture.width * picture.height)
		picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
		return Room.of(screen.width, screen.height, cell) { x, y ->
			val across = x + screen.left - window.left
			val down = y + screen.top - window.top
			// What isn't the game's window may be anything: never called empty.
			if (across !in 0 until window.width || down !in 0 until window.height) 0xFFFFFF
			else pixels[down * picture.height / window.height * picture.width + across * picture.width / window.width]
		}
	}

	private fun picture(result: ScreenshotResult): Bitmap? = result.hardwareBuffer.use { buffer ->
		val held = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
		// The reader and the checks need pixels the processor can reach.
		held.copy(Bitmap.Config.ARGB_8888, false).also { held.recycle() }
	}

	private fun read(result: ScreenshotResult, window: Box, box: Box, seen: (Bitmap) -> Unit): Look {
		val picture = picture(result) ?: return Look.Failed("no bitmap")
		var given = false
		try {
			if (picture.isFlat()) return Look.Flat
			seen(picture)
			val frame = Frame(window, picture.width, picture.height)
			val crop = frame.crop(box) ?: return Look.BoxOutside
			val next = Bitmap.createBitmap(picture, crop.left, crop.top, crop.width, crop.height)
			if (part?.sameAs(next) == true) {
				if (next !== picture) next.recycle()
				given = give(picture, window)
			} else {
				// A box around the whole window gives back the picture itself, which isn't ours to keep.
				val own = if (next === picture) picture.copy(Bitmap.Config.ARGB_8888, false) else next
				// Before the reading, which takes longest.
				given = give(picture, window)
				part?.recycle()
				part = null
				said = ocr.read(own)
				part = own
			}
			return Look.Read(said.moved { frame.onScreen(it, crop) })
		} finally {
			if (!given) picture.recycle()
		}
	}

	private fun give(picture: Bitmap, window: Box): Boolean {
		val then = wanted.getAndSet(null) ?: return false
		then(picture, window)
		return true
	}

	override fun close() {
		work.execute(ocr::close)
		work.shutdown()
	}
}

/**
 * One colour all over: a fade, or what a game that can't be pictured looks like.
 * The rim is left out, where the phone's bars leave a colour of their own.
 */
private fun Bitmap.isFlat(): Boolean {
	val first = getPixel(width / 2, height / 2)
	val inWidth = width * 8 / 10
	val inHeight = height * 8 / 10
	for (y in 0 until SAMPLES) for (x in 0 until SAMPLES) {
		val pixel = getPixel(
			(width - inWidth) / 2 + x * (inWidth - 1) / (SAMPLES - 1),
			(height - inHeight) / 2 + y * (inHeight - 1) / (SAMPLES - 1),
		)
		val apart = abs(Color.red(pixel) - Color.red(first)) +
			abs(Color.green(pixel) - Color.green(first)) +
			abs(Color.blue(pixel) - Color.blue(first))
		if (apart > 12) return false
	}
	return true
}

private const val SAMPLES = 24

/** Android gives a picture every 333 ms at most. */
private const val TOO_SOON = 350L
