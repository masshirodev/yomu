package dev.masshiro.yomu.core

import kotlin.math.roundToInt

/** A picture of a window: where the window stands on the screen, and the picture's own size. */
class Frame(private val window: Box, private val width: Int, private val height: Int) {
	private val across = width / window.width.toFloat()
	private val down = height / window.height.toFloat()

	/** A box on the screen as a part of the picture; null when too little of it is in the window. */
	fun crop(box: Box): Box? = Box(
		((box.left - window.left) * across).roundToInt(),
		((box.top - window.top) * down).roundToInt(),
		((box.right - window.left) * across).roundToInt(),
		((box.bottom - window.top) * down).roundToInt(),
	).within(Box(0, 0, width, height))?.takeIf { it.width >= SMALLEST && it.height >= SMALLEST }

	/** A place inside that part, back on the screen. */
	fun onScreen(at: Box, crop: Box) = Box(
		((at.left + crop.left) / across).roundToInt() + window.left,
		((at.top + crop.top) / down).roundToInt() + window.top,
		((at.right + crop.left) / across).roundToInt() + window.left,
		((at.bottom + crop.top) / down).roundToInt() + window.top,
	)

	private companion object {
		/** ML Kit refuses a picture smaller than this on either side. */
		const val SMALLEST = 32
	}
}
