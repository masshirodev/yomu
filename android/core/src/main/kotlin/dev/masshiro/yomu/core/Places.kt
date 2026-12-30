package dev.masshiro.yomu.core

/**
 * Where a panel goes by itself: a strip along the game's marked text, for when
 * [Room] has no empty place for it. Above the text, where the speaker's name is
 * and the player has read already; under it only when there is no room above.
 */
fun stripBy(text: Box, screen: Box, width: Int, height: Int, gap: Int): Box {
	val left = text.left.coerceIn(screen.left, maxOf(screen.left, screen.right - width))
	val above = text.top - gap - height
	val below = text.bottom + gap
	val top = when {
		above >= screen.top -> above
		below + height <= screen.bottom -> below
		else -> screen.top
	}
	return Box(left, top, minOf(left + width, screen.right), top + height)
}

enum class Side { LEFT, RIGHT }

/** Where the tab rests: at one edge of the screen, its top this many pixels down. */
data class TabPlace(val side: Side, val top: Int) {
	/** The square it takes, [size] on a side. */
	fun box(screen: Box, size: Int): Box {
		val left = if (side == Side.LEFT) screen.left else screen.right - size
		return Box(left, screen.top + top, left + size, screen.top + top + size)
	}

	companion object {
		/** The nearest edge to where it was let go, and the nearest height there that is clear of the text. */
		fun nearest(x: Int, y: Int, screen: Box, text: Box?, size: Int): TabPlace {
			val side = if (x - screen.left < screen.right - x) Side.LEFT else Side.RIGHT
			val lowest = maxOf(0, screen.height - size)
			val wanted = TabPlace(side, (y - screen.top - size / 2).coerceIn(0, lowest))
			if (text == null || wanted.box(screen, size).within(text) == null) return wanted
			return listOf(text.top - screen.top - size, text.bottom - screen.top)
				.filter { it in 0..lowest }
				.minByOrNull { kotlin.math.abs(it - wanted.top) }
				?.let { TabPlace(side, it) } ?: wanted
		}
	}
}
