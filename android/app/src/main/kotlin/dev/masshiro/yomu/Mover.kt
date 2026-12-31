package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.gripBy
import dev.masshiro.yomu.core.ninth
import kotlin.math.hypot

/** Tells a drag from a press: under 8 dp it is still a press. */
class Grab(private val context: Context, private val hears: Hears) {
	interface Hears {
		fun taken()
		/** This far from where the finger came down, which is now at [x], [y] on the screen. */
		fun moving(dx: Int, dy: Int, x: Float, y: Float)
		fun dropped()
		/** Android took the finger away: as if nothing had been moved. */
		fun kept()
	}

	private var downX = 0f
	private var downY = 0f
	private var dragging = false

	/** True while it is a drag, and for the finger's lifting that ends one. */
	fun touch(event: MotionEvent): Boolean {
		val dx = event.rawX - downX
		val dy = event.rawY - downY
		when (event.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				downX = event.rawX
				downY = event.rawY
				dragging = false
			}
			MotionEvent.ACTION_MOVE -> {
				if (!dragging && hypot(dx, dy) >= context.dp(8f)) {
					dragging = true
					hears.taken()
				}
				if (dragging) hears.moving(dx.toInt(), dy.toInt(), event.rawX, event.rawY)
			}
			MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
				dragging = false
				if (event.actionMasked == MotionEvent.ACTION_UP) hears.dropped() else hears.kept()
				return true
			}
		}
		return dragging
	}
}

/** Moves the panel that is open: by its small bar, by the panel itself, or with buttons. */
class Mover(
	private val context: Context,
	private val layer: Layer,
	private val screen: Box,
	/** Where a panel may go. */
	private val inside: Box,
	private val panel: Moved,
) : Grab.Hears {
	/** The panel that is open. */
	interface Moved {
		val at: Box
		/** Where it goes by itself. */
		val automatic: Box
		/** The game's marked text, and its rows on the screen now. */
		val text: Box?
		val rows: List<Box>
		/** Shows it here while it moves. */
		fun put(at: Box)
		/** Keeps this place for every panel here; null for the automatic one again. */
		fun keep(at: Box?)
		fun seen(seen: Boolean)
		fun putAway()
	}

	val grab = Grab(context, this)
	private val grip = Grip(context, grab, ::openButtons)
	private var guide: Guide? = null
	private var from: Box? = null
	private var at = screen
	private var automatic = screen
	private var buttons: View? = null

	/** The player is busy with the panel, not with the story. */
	val busy get() = from != null || buttons != null

	/** The panel is there now. [anew]: its window is a new one, and the bar has to come out on top of it. */
	fun follow(anew: Boolean = false) {
		if (buttons != null) return
		if (anew) layer.remove(grip)
		place(panel.at)
	}

	private fun place(at: Box) {
		val place = gripBy(at, screen, panel.rows, context.dp(1f))
		grip.bar = at.top - place.top + context.dp(PanelBack.LINES + 1.5f)
		layer.show(grip, place)
	}

	fun seen(seen: Boolean) {
		grip.visibility = if (seen) View.VISIBLE else View.INVISIBLE
	}

	/** The panel is gone, and a finger that was moving it moves nothing any more. */
	fun close() {
		from = null
		closeGuide()
		buttons?.let(layer::remove)
		buttons = null
		layer.remove(grip)
	}

	// ---- with a finger ----

	override fun taken() {
		at = panel.at
		from = at
		automatic = panel.automatic
		guide(buttons = false)
	}

	override fun moving(dx: Int, dy: Int, x: Float, y: Float) {
		at = (from ?: return).shifted(dx, dy).inside(inside)
		panel.put(at)
		place(at)
		guide?.move(at, x, y, near())
	}

	override fun dropped() {
		from ?: return
		from = null
		closeGuide()
		panel.keep(at.takeUnless { near() })
	}

	override fun kept() {
		val was = from ?: return
		from = null
		closeGuide()
		panel.put(was)
		place(was)
	}

	private fun near() = at.apart(automatic) <= context.dp(28f)

	private fun guide(buttons: Boolean) {
		closeGuide()
		guide = Guide(context, automatic, panel.text, buttons).also {
			it.move(at, null, null, near = false)
			layer.show(it, screen, touches = false)
		}
	}

	private fun closeGuide() {
		guide?.let(layer::remove)
		guide = null
	}

	// ---- with buttons ----

	private fun openButtons() {
		if (busy) return
		at = panel.at
		automatic = panel.automatic
		guide(buttons = true)
		panel.seen(false)
		layer.remove(grip)
		buttons = LinearLayout(context).apply {
			background = PanelBack(context)
			accessibilityPaneTitle = context.getString(R.string.move_title)
			isClickable = true
			importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
			val edge = context.dp(PanelBack.LINES).toInt()
			setPadding(edge, context.dp(6), edge, context.dp(6))
			addView(Flow(context, 0).apply {
				addView(LinearLayout(context).apply {
					gravity = Gravity.CENTER_VERTICAL
					for ((picture, says, way) in ARROWS) addView(icon(context, picture, says) { nudge(way.first, way.second) })
				})
				addView(Panel.button(context, context.getString(R.string.move_automatic), Weight.PLAIN) { moved(null) }
					.apply { contentDescription = context.getString(R.string.move_automatic_place) })
				addView(Panel.button(context, context.getString(R.string.move_hide), Weight.PLAIN, panel::putAway))
				addView(Panel.button(context, context.getString(R.string.move_done), Weight.PLAIN, ::done).apply { setTextColor(Ink.SKY) })
			})
		}
		placeButtons()
	}

	private fun nudge(across: Int, down: Int) {
		val step = context.dp(24)
		moved(at.shifted(across * step, down * step).inside(inside))
	}

	private fun moved(to: Box?) {
		panel.keep(to)
		// It may have another form there.
		at = panel.at
		panel.seen(false)
		placeButtons()
		// Android reads out a panel's new title, which is how a screen reader says where it went.
		buttons?.accessibilityPaneTitle =
			if (panel.text?.within(at) != null) context.getString(R.string.move_covers)
			else context.resources.getStringArray(R.array.move_near)[ninth(at, screen)]
	}

	/** Where the panel will be, which is about as wide. */
	private fun placeButtons() {
		val view = buttons ?: return
		val (width, height) = layer.measure(view, inside.width)
		val left = (at.left + at.right - width) / 2
		val shown = Box(left, at.top, left + width, at.top + height).inside(inside)
		layer.show(view, shown)
		guide?.move(at, null, null, near = false, shown)
	}

	/** Back from the buttons to the panel. */
	fun done() {
		val view = buttons ?: return
		layer.remove(view)
		buttons = null
		closeGuide()
		panel.seen(true)
		follow()
	}

	private companion object {
		val ARROWS = listOf(
			Triple(R.drawable.before, R.string.move_panel_left, -1 to 0),
			Triple(R.drawable.up, R.string.move_panel_up, 0 to -1),
			Triple(R.drawable.down, R.string.move_panel_down, 0 to 1),
			Triple(R.drawable.after, R.string.move_panel_right, 1 to 0),
		)
	}
}

/** The small bar at the top of a panel. */
@SuppressLint("ViewConstructor")
private class Grip(context: Context, private val grab: Grab, private val press: () -> Unit) : View(context) {
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFA3A3A3.toInt() }

	/** How far down in its own window it is drawn: at the panel's top, wherever that is in it. */
	var bar = 0f
		set(value) {
			field = value
			invalidate()
		}

	init {
		contentDescription = context.getString(R.string.move_grip)
		isClickable = true
		setOnClickListener { press() }
	}

	override fun getAccessibilityClassName(): CharSequence = android.widget.Button::class.java.name

	// A press does go through performClick; lint can't follow it past the drag.
	@SuppressLint("ClickableViewAccessibility")
	override fun onTouchEvent(event: MotionEvent): Boolean {
		if (!grab.touch(event) && event.actionMasked == MotionEvent.ACTION_UP) performClick()
		return true
	}

	override fun onDraw(canvas: Canvas) {
		val half = context.dp(13f)
		val round = context.dp(1.5f)
		canvas.drawRoundRect(width / 2f - half, bar, width / 2f + half, bar + 2 * round, round, round, paint)
	}
}

/** Over the whole screen while a panel moves: its automatic place, the game's text, and the finger. */
@SuppressLint("ViewConstructor")
private class Guide(context: Context, automatic: Box, text: Box?, private val buttons: Boolean) : View(context) {
	private val marks = Marks(context)
	private val automatic = automatic.rect()
	private val text = text?.rect()
	private var panel = RectF()
	private var fingerX: Float? = null
	private var fingerY: Float? = null
	private var near = false
	/** What is seen of it: with buttons, those are. */
	private var shown = RectF()
	private val said = ArrayList<RectF>()

	fun move(panel: Box, x: Float?, y: Float?, near: Boolean, shown: Box = panel) {
		this.panel = panel.rect()
		this.shown = shown.rect()
		fingerX = x
		fingerY = y
		this.near = near
		invalidate()
	}

	override fun onDraw(canvas: Canvas) {
		val covers = text != null && RectF.intersects(text, panel)
		// The panel is in a window of its own, under this one: nothing is drawn over it.
		canvas.save()
		canvas.clipOutRect(shown)
		val round = context.dp(12f)
		val dash = context.dp(6f)
		marks.dashed(canvas, automatic, round, dash)
		if (text != null && covers) {
			marks.stripes(canvas, text, Color.argb(110, 251, 191, 36))
			marks.outline(canvas, text, context.dp(8f), Ink.BACK, 5f)
			marks.outline(canvas, text, context.dp(8f), Ink.AMBER, 2f)
		} else if (text != null && !buttons) marks.dashed(canvas, text, context.dp(8f), dash)
		canvas.restore()

		said.clear()
		if (near) say(canvas, R.string.move_let_go, Ink.TEXT, listOf(above(panel), below(panel)))
		else say(canvas, R.string.move_automatic_place, Ink.TEXT, listOf({ w, h -> middle(automatic, w, h) }))
		if (text != null) {
			val places = listOf(corner(text, 1, -1), corner(text, 1, 1), corner(text, -1, -1), corner(text, -1, 1), below(text), above(text))
			if (covers) say(canvas, R.string.move_covers, Ink.AMBER, places)
			else if (!buttons) say(canvas, R.string.move_text, Ink.TEXT, listOf(places[1], places[3], places[0], places[2]))
		}
		marks.finger(canvas, fingerX ?: return, fingerY ?: return)
	}

	/** In the first of [places] that is on the screen and clear of the panel and the finger; nowhere if there is none. */
	private fun say(canvas: Canvas, words: Int, colour: Int, places: List<(Float, Float) -> RectF>) {
		val label = context.getString(words)
		val (wide, high) = marks.size(label)
		val screen = RectF(0f, 0f, width.toFloat(), height.toFloat())
		val reach = context.dp(Marks.FINGER)
		val finger = fingerX?.let { x -> fingerY?.let { y -> RectF(x - reach, y - reach, x + reach, y + reach) } }
		val at = places.map { it(wide, high) }.firstOrNull {
			screen.contains(it) && !RectF.intersects(it, shown) && said.none { other -> RectF.intersects(it, other) } && (finger == null || !RectF.intersects(it, finger))
		} ?: return
		said += at
		marks.label(canvas, label, at, colour)
	}

	private fun middle(at: RectF, wide: Float, high: Float) =
		RectF(at.centerX() - wide / 2, at.centerY() - high / 2, at.centerX() + wide / 2, at.centerY() + high / 2)

	private fun above(at: RectF) = { wide: Float, high: Float -> middle(at, wide, high).apply { offsetTo(left, at.top - context.dp(30f) - high) } }

	private fun below(at: RectF) = { wide: Float, high: Float -> middle(at, wide, high).apply { offsetTo(left, at.bottom + context.dp(10f)) } }

	private fun corner(at: RectF, across: Int, down: Int) = { wide: Float, high: Float ->
		val edge = context.dp(8f)
		RectF(0f, 0f, wide, high).apply {
			offsetTo(if (across < 0) at.left + edge else at.right - edge - wide, if (down < 0) at.top + edge else at.bottom - edge - high)
		}
	}

	private fun Box.rect() = RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
}
