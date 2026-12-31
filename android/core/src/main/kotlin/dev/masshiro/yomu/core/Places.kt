package dev.masshiro.yomu.core

/**
 * Where a panel goes by itself: a strip along the game's marked text, for when
 * [Room] has no empty place for it. Above the text and the speaker's name, which
 * takes [name]; over the name rather than above [face], where the characters'
 * faces are; under the text only when there is no room above.
 */
fun stripBy(text: Box, screen: Box, width: Int, height: Int, gap: Int, name: Int = 0, face: Int = screen.top): Box {
	val left = text.left.coerceIn(screen.left, maxOf(screen.left, screen.right - width))
	val above = text.top - gap - height
	val below = text.bottom + gap
	val top = when {
		above - name >= maxOf(screen.top, face) -> above - name
		above >= screen.top -> above
		below + height <= screen.bottom -> below
		else -> screen.top
	}
	return Box(left, top, minOf(left + width, screen.right), top + height)
}

enum class Side { LEFT, RIGHT }

/**
 * Where the player put the panels: this far from the nearest side of the screen,
 * and from its top or bottom. A larger panel there grows towards the middle.
 */
data class OwnPlace(val side: Side, val across: Int, val fromTop: Boolean, val down: Int) {
	fun box(inside: Box, width: Int, height: Int): Box {
		val left = if (side == Side.LEFT) inside.left + across else inside.right - across - width
		val top = if (fromTop) inside.top + down else inside.bottom - down - height
		return Box(left, top, left + width, top + height).inside(inside)
	}

	companion object {
		fun of(at: Box, inside: Box): OwnPlace {
			val left = at.left - inside.left
			val right = inside.right - at.right
			val top = at.top - inside.top
			val bottom = inside.bottom - at.bottom
			return OwnPlace(if (left <= right) Side.LEFT else Side.RIGHT, minOf(left, right), top <= bottom, minOf(top, bottom))
		}
	}
}

/** The part of the screen a panel is in, as one of nine in reading order: 0 is the top left, 8 the bottom right. */
fun ninth(at: Box, screen: Box): Int {
	val x = ((at.left + at.right) / 2 - screen.left) * 3 / screen.width
	val y = ((at.top + at.bottom) / 2 - screen.top) * 3 / screen.height
	return y.coerceIn(0, 2) * 3 + x.coerceIn(0, 2)
}

/**
 * The place to touch for a panel's small bar: mostly above the panel, in its
 * middle, but not over [rows] of the game's text, whose words are touched too,
 * nor beyond the screen. [unit] is one dp in pixels.
 */
fun gripBy(panel: Box, screen: Box, rows: List<Box>, unit: Float): Box {
	fun px(dp: Int) = (dp * unit).toInt()
	val left = (panel.left + panel.right) / 2 - px(24)
	val right = left + px(48)
	val text = rows.filter { it.bottom <= panel.top && it.left < right && it.right > left }.maxOfOrNull { it.bottom }
	val top = maxOf(panel.top - px(36), screen.top, text ?: screen.top)
	return Box(left, top, right, maxOf(panel.top + px(12), top + px(24)))
}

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
