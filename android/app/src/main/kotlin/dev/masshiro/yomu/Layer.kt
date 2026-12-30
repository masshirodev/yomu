package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import dev.masshiro.yomu.core.Box

/**
 * Where yomu draws: over the game, each thing in a window of its own size, so
 * every touch outside them reaches the game. Places are the screen's own pixels,
 * the same as in the picture that was read.
 */
class Layer(private val context: Context) {
	private val windows = context.getSystemService(WindowManager::class.java)
	private val shown = HashSet<View>()

	val screen: Box
		get() = windows.maximumWindowMetrics.bounds.run { Box(left, top, right, bottom) }

	/** [touches] off leaves every touch on it to what is behind. */
	fun show(view: View, at: Box, touches: Boolean = true) {
		if (!shown.add(view)) return windows.updateViewLayout(view, params(at, touches))
		try {
			windows.addView(view, params(at, touches))
		} catch (_: WindowManager.BadTokenException) {
			// yomu is being turned off: Android takes the right to draw first and tells the service after.
			shown -= view
		}
	}

	fun remove(view: View) {
		if (shown.remove(view)) windows.removeViewImmediate(view)
	}

	fun clear() = shown.toList().forEach(::remove)

	/** How large [view] wants to be, at most [width] wide. */
	fun measure(view: View, width: Int): Pair<Int, Int> {
		view.measure(
			View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
			View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.AT_MOST),
		)
		return view.measuredWidth to view.measuredHeight
	}

	/** Whether a touch at this place on the screen was on something of ours. */
	fun holds(x: Float, y: Float) = shown.any { view ->
		val params = view.layoutParams as LayoutParams
		params.flags and LayoutParams.FLAG_NOT_TOUCHABLE == 0 &&
			x >= params.x && x < params.x + params.width && y >= params.y && y < params.y + params.height
	}

	// Left means left here, whatever way the phone's language runs: it is a place in the game's picture.
	@SuppressLint("RtlHardcoded")
	private fun params(at: Box, touches: Boolean) = LayoutParams(
		at.width,
		at.height,
		at.left,
		at.top,
		LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
		LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
			LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
			if (touches) 0 else LayoutParams.FLAG_NOT_TOUCHABLE,
		PixelFormat.TRANSLUCENT,
	).apply {
		gravity = Gravity.TOP or Gravity.LEFT
		layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
		fitInsetsTypes = 0
		windowAnimations = 0
	}
}
