package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import dev.masshiro.yomu.Panel.Companion.dress
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.BoxEditor
import dev.masshiro.yomu.core.Part

/**
 * Marking a game's text, over the whole screen so nothing reaches the game: fit
 * the box, see what yomu reads in it, say yes. [read] answers with that text.
 */
@SuppressLint("ViewConstructor")
class Marking(
	context: Context,
	private val screen: Box,
	start: Box,
	private val shot: Shot?,
	private val read: (Box, (String) -> Unit) -> Unit,
	private val done: (Box?) -> Unit,
) : FrameLayout(context) {
	private val editor = BoxEditor(start, screen, context.dp(1f))
	private val picture = BoxView(context, editor, shot, ::dragging)
	private var panel: Panel? = null

	init {
		addView(picture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
		drag()
	}

	private fun drag() {
		picture.visibility = VISIBLE
		picture.chosen = null
		show { small, brief ->
			Panel(context, if (small) R.string.mark_drag_small else R.string.mark_drag, small).apply {
				if (!small && !brief) say(context.getString(R.string.mark_drag_how))
				button(context.getString(R.string.mark_next), Weight.MAIN, ::check)
				button(context.getString(if (small || brief) R.string.mark_buttons_small else R.string.mark_buttons), Weight.OUTLINED) { buttons(Part.WHOLE) }
				button(context.getString(R.string.mark_cancel), Weight.PLAIN) { done(null) }
			}.ready()
		}
	}

	private fun buttons(part: Part) {
		picture.chosen = part
		show { small, brief ->
			Panel(context, R.string.mark_with_buttons, small).apply {
				val parts = Flow(context, 0)
				for ((each, name) in PARTS) {
					val here = each == part
					val label = context.getString(name)
					parts.addView(
						Panel.button(context, if (here) "✓ $label" else label, if (here) Weight.CHOSEN else Weight.PLAIN) { buttons(each) }
							.apply {
								isSelected = here
								contentDescription = label
							},
					)
				}
				add(parts)
				val arrows = Flow(context, context.dp(8))
				for (arrow in ARROWS) if (part == Part.WHOLE || (arrow.dx != 0) == (part.across != 0)) arrows.addView(arrow(arrow, part))
				add(arrows)
				if (!small && !brief) say(context.getString(R.string.mark_step))
				button(context.getString(R.string.mark_next), Weight.MAIN, ::check)
				button(context.getString(R.string.mark_drag_instead), Weight.OUTLINED, ::drag)
			}.ready()
		}
	}

	private class Arrow(val sign: String, val says: Int, val dx: Int, val dy: Int)

	/** One step for a press; held, it goes on by itself and faster. */
	@SuppressLint("ClickableViewAccessibility")
	private fun arrow(arrow: Arrow, part: Part): Button {
		val button = Panel.button(context, arrow.sign, Weight.OUTLINED) { picture.nudge(part, arrow.dx, arrow.dy) }
		button.contentDescription = context.getString(arrow.says)
		button.textSize = 22f
		var since = 0L
		val again = object : Runnable {
			override fun run() {
				val held = SystemClock.uptimeMillis() - since
				val step = if (held < 1_500) 1 else if (held < 3_000) 4 else 10
				picture.nudge(part, arrow.dx * step, arrow.dy * step)
				button.postDelayed(this, 40)
			}
		}
		button.setOnTouchListener { _, event ->
			when (event.actionMasked) {
				MotionEvent.ACTION_DOWN -> {
					since = SystemClock.uptimeMillis()
					button.postDelayed(again, ViewConfiguration.getLongPressTimeout().toLong())
				}
				MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
					button.removeCallbacks(again)
					if (event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()) {
						// It has moved already: not a press as well.
						button.isPressed = false
						return@setOnTouchListener true
					}
				}
			}
			false
		}
		return button
	}

	private fun check() {
		val box = editor.box
		panel?.let(::removeView)
		panel = null
		read(box) { text ->
			picture.chosen = null
			picture.visibility = INVISIBLE
			show { small, _ ->
				Panel(context, if (text.isEmpty()) R.string.check_nothing else R.string.check_title, small).apply {
					if (text.isEmpty()) say(context.getString(R.string.check_nothing_how)) else say(text, japanese = true)
					button(context.getString(R.string.check_yes), if (text.isEmpty()) Weight.OUTLINED else Weight.MAIN) { done(box) }
					button(context.getString(R.string.check_adjust), if (text.isEmpty()) Weight.MAIN else Weight.OUTLINED, ::drag)
				}.ready()
			}
		}
	}

	private fun dragging(now: Boolean) {
		val panel = panel ?: return
		if (now) {
			// Only out of the way when it is in it.
			if (picture.busy().any { it.within(panel.place()) != null }) panel.visibility = INVISIBLE
		} else {
			panel.visibility = VISIBLE
			put(panel)
		}
	}

	private fun Panel.place() = (layoutParams as LayoutParams).run { Box(leftMargin, topMargin, leftMargin + width, topMargin + height) }

	private var make: ((Boolean, Boolean) -> Panel)? = null

	private fun show(make: (small: Boolean, brief: Boolean) -> Panel) {
		this.make = make
		put(null)
	}

	/** The fullest form that has room outside the game, else the small one at the end of the screen away from the box. */
	private fun put(old: Panel?) {
		val make = make ?: return
		val (next, at) = panelPlace(context, screen, editor.box, picture.busy(), shot, make)
		// The one that is there stays if nothing about it changes, and with it the focus.
		if (old != null && old.place() == at) return
		panel?.let(::removeView)
		panel = next
		addView(next, LayoutParams(at.width, at.height).apply { setMargins(at.left, at.top, 0, 0) })
	}

	private companion object {
		val PARTS = listOf(
			Part.WHOLE to R.string.part_whole,
			Part.LEFT to R.string.part_left,
			Part.RIGHT to R.string.part_right,
			Part.TOP to R.string.part_top,
			Part.BOTTOM to R.string.part_bottom,
		)
		val ARROWS = listOf(
			Arrow("←", R.string.move_left, -1, 0),
			Arrow("→", R.string.move_right, 1, 0),
			Arrow("↑", R.string.move_up, 0, -1),
			Arrow("↓", R.string.move_down, 0, 1),
		)
	}
}

/**
 * Makes a panel in the first form that has room outside the game, and says where.
 * The small form may lie over the game, at the end of the screen where it covers least of [busy].
 */
fun panelPlace(context: Context, screen: Box, text: Box, busy: List<Box>, shot: Shot?, make: (small: Boolean, brief: Boolean) -> Panel): Pair<Panel, Box> {
	val margin = context.dp(10)
	val most = minOf(screen.width - 2 * margin, context.dp(800))
	if (shot != null) {
		for (brief in listOf(false, true)) for (width in listOf(most, minOf(most, context.dp(345)))) {
			val panel = make(false, brief)
			val high = panel.high(width)
			shot.room.place(width, width, high, text, margin)?.let { return panel to it }
		}
	}
	val panel = make(true, true)
	panel.measure(View.MeasureSpec.makeMeasureSpec(most, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED)
	val width = panel.measuredWidth
	val high = panel.measuredHeight
	val left = ((text.left + text.right - width) / 2).coerceIn(screen.left + margin, maxOf(screen.left + margin, screen.right - margin - width))
	val ends = listOf(screen.top + margin, screen.bottom - margin - high).map { Box(left, it, left + width, it + high) }
	return panel to ends.minBy { end -> busy.sumOf { it.within(end)?.run { this.width * height } ?: 0 } }
}

private fun ViewGroup.high(width: Int): Int {
	measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
	return measuredHeight
}
