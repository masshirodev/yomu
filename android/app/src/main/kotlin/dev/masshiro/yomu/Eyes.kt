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
import java.io.Closeable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

/** Takes a picture of one window and reads the marked box in it. The picture goes nowhere else. */
class Eyes(private val service: AccessibilityService) : Closeable {
	private val work: ExecutorService = Executors.newSingleThreadExecutor()
	private val ocr = Ocr()

	// The last part read and what it said, in its own pixels: a still line is read once, not all day.
	private var part: Bitmap? = null
	private var said = Reading.NOTHING

	/**
	 * Answers off the main thread, with the part that was read when there is one;
	 * it is only good until [then] returns.
	 */
	fun look(windowId: Int, window: Box, box: Box, then: (Look, Bitmap?) -> Unit) {
		service.takeScreenshotOfWindow(
			windowId,
			work,
			object : TakeScreenshotCallback {
				override fun onSuccess(result: ScreenshotResult) {
					val look = try {
						read(result, window, box)
					} catch (e: Exception) {
						Look.Failed(e.toString())
					}
					then(look, part.takeIf { look is Look.Read })
				}

				override fun onFailure(code: Int) = then(
					if (code == AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) Look.Refused
					else Look.Failed("code $code"),
					null,
				)
			},
		)
	}

	private fun read(result: ScreenshotResult, window: Box, box: Box): Look {
		val picture = result.hardwareBuffer.use { buffer ->
			val held = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return Look.Failed("no bitmap")
			// The reader and the checks below need pixels the processor can reach.
			held.copy(Bitmap.Config.ARGB_8888, false).also { held.recycle() }
		}
		try {
			if (picture.isFlat()) return Look.Flat
			val frame = Frame(window, picture.width, picture.height)
			val crop = frame.crop(box) ?: return Look.BoxOutside
			val next = Bitmap.createBitmap(picture, crop.left, crop.top, crop.width, crop.height)
			if (part?.sameAs(next) == true) {
				if (next !== picture) next.recycle()
			} else {
				// A box around the whole window gives back the picture itself, recycled below.
				val own = if (next === picture) picture.copy(Bitmap.Config.ARGB_8888, false) else next
				part?.recycle()
				part = null
				said = ocr.read(own)
				part = own
			}
			return Look.Read(said.moved { frame.onScreen(it, crop) })
		} finally {
			picture.recycle()
		}
	}

	override fun close() {
		work.execute(ocr::close)
		work.shutdown()
	}
}

/** One colour all over: a fade, or what a game that can't be pictured looks like. */
private fun Bitmap.isFlat(): Boolean {
	val first = getPixel(width / 2, height / 2)
	for (y in 0 until SAMPLES) for (x in 0 until SAMPLES) {
		val pixel = getPixel(x * (width - 1) / (SAMPLES - 1), y * (height - 1) / (SAMPLES - 1))
		val apart = abs(Color.red(pixel) - Color.red(first)) +
			abs(Color.green(pixel) - Color.green(first)) +
			abs(Color.blue(pixel) - Color.blue(first))
		if (apart > 12) return false
	}
	return true
}

private const val SAMPLES = 24
