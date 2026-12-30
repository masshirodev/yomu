package dev.masshiro.yomu.core

import kotlin.math.hypot

/** What of the box moves: the side it lies to, left or right and up or down. The middle is the whole box. */
enum class Part(val across: Int, val down: Int) {
	WHOLE(0, 0),
	LEFT(-1, 0),
	RIGHT(1, 0),
	TOP(0, -1),
	BOTTOM(0, 1),
	TOP_LEFT(-1, -1),
	TOP_RIGHT(1, -1),
	BOTTOM_LEFT(-1, 1),
	BOTTOM_RIGHT(1, 1),
	;

	val isCorner get() = across != 0 && down != 0
}

/**
 * The box around a game's text while it is being fitted. Handles stand outside
 * it, so a finger never covers the words, and an edge moves by as much as the
 * finger does wherever the handle was taken. [unit] is one dp in pixels.
 */
class BoxEditor(start: Box, private val screen: Box, private val unit: Float) {
	private val least = px(24)
	var box = start.within(screen)?.let(::atLeast) ?: atLeast(screen)
		private set
	private var from = box

	/** The middle of a handle: outside the box, or as near to that as the screen goes. */
	fun handle(part: Part): Pair<Int, Int> {
		val out = if (part.isCorner) px(10) else px(13)
		val edge = px(10)
		val x = beyond(part.across, box.left, box.right, out).coerceIn(screen.left + edge, screen.right - edge)
		val y = beyond(part.down, box.top, box.bottom, out).coerceIn(screen.top + edge, screen.bottom - edge)
		return x to y
	}

	private fun beyond(way: Int, low: Int, high: Int, out: Int) = when (way) {
		-1 -> low - out
		1 -> high + out
		else -> (low + high) / 2
	}

	/** What a finger put down here takes: the nearest handle, a side anywhere along it, else the box itself. */
	fun at(x: Int, y: Int): Part? {
		val near = Part.entries.filter { it != Part.WHOLE && reach(it).holds(x, y) }.minByOrNull { away(it, x, y) }
		return near ?: Part.WHOLE.takeIf { box.holds(x, y) }
	}

	/** The next [drag] counts from here. */
	fun take() {
		from = box
	}

	/** Moves [part] this far from where it was when taken; it stops at the screen's edge and never turns inside out. */
	fun drag(part: Part, dx: Int, dy: Int) {
		if (part == Part.WHOLE) {
			val left = (from.left + dx).coerceIn(screen.left, screen.right - from.width)
			val top = (from.top + dy).coerceIn(screen.top, screen.bottom - from.height)
			box = Box(left, top, left + from.width, top + from.height)
			return
		}
		box = Box(
			if (part.across < 0) (from.left + dx).coerceIn(screen.left, from.right - least) else from.left,
			if (part.down < 0) (from.top + dy).coerceIn(screen.top, from.bottom - least) else from.top,
			if (part.across > 0) (from.right + dx).coerceIn(from.left + least, screen.right) else from.right,
			if (part.down > 0) (from.bottom + dy).coerceIn(from.top + least, screen.bottom) else from.bottom,
		)
	}

	fun undo() {
		box = from
	}

	private fun reach(part: Part): Box {
		val (x, y) = handle(part)
		val (left, right) = reach(part.across, x, box.left, box.right)
		val (top, bottom) = reach(part.down, y, box.top, box.bottom)
		return Box(left, top, right, bottom)
	}

	/**
	 * How far from a handle a finger takes it, one way across the screen. Far
	 * outwards and hardly into the box, which has to stay free to be taken itself,
	 * unless the screen's edge pushed the handle in. A side reaches all along itself.
	 */
	private fun reach(way: Int, handle: Int, low: Int, high: Int) = when (way) {
		-1 -> handle - px(34) to maxOf(low + px(4), handle + px(14))
		1 -> minOf(high - px(4), handle - px(14)) to handle + px(34)
		else -> minOf(low, handle - px(24)) to maxOf(high, handle + px(24))
	}

	private fun away(part: Part, x: Int, y: Int): Float {
		val (handleX, handleY) = handle(part)
		if (part.isCorner) return hypot((x - handleX).toFloat(), (y - handleY).toFloat())
		// A side is as near as its nearest point, a little less so than a corner beside it.
		val nearX = if (part.across != 0) handleX else x.coerceIn(box.left, box.right)
		val nearY = if (part.down != 0) handleY else y.coerceIn(box.top, box.bottom)
		return hypot((x - nearX).toFloat(), (y - nearY).toFloat()) + px(12)
	}

	private fun Box.holds(x: Int, y: Int) = x in left until right && y in top until bottom

	private fun atLeast(box: Box): Box {
		val left = box.left.coerceIn(screen.left, screen.right - least)
		val top = box.top.coerceIn(screen.top, screen.bottom - least)
		return Box(left, top, maxOf(box.right, left + least), maxOf(box.bottom, top + least))
	}

	private fun px(dp: Int) = (dp * unit).toInt()
}

/** A box marked on one shape of screen, put where the same part of the game's picture is on another. */
fun Box.moved(from: Box, to: Box): Box {
	val across = to.width / from.width.toFloat()
	val down = to.height / from.height.toFloat()
	return Box(
		(to.left + (left - from.left) * across).toInt(),
		(to.top + (top - from.top) * down).toInt(),
		(to.left + (right - from.left) * across).toInt(),
		(to.top + (bottom - from.top) * down).toInt(),
	)
}
