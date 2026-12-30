package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Side
import dev.masshiro.yomu.core.TabPlace
import kotlin.math.hypot

/** What the tab says while nothing is open. */
enum class TabSays(val words: Int) {
	STUDY(R.string.tab_study),
	PAUSED(R.string.tab_paused),
	NEEDS_YOU(R.string.tab_needs_you),
}

/** The thin mark at the screen's edge: press, hold, or drag it elsewhere. */
@SuppressLint("ViewConstructor")
class Tab(context: Context, private val hears: Hears) : View(context) {
	interface Hears {
		fun tabPressed()
		fun tabHeld()
		/** The finger is here, in screen pixels, and took the tab with it. */
		fun tabMoving(x: Int, y: Int)
		fun tabDropped(x: Int, y: Int)
		fun tabKept()
		/** A touch somewhere else on the screen, at 0, 0 when Android won't say where. */
		fun touchedOutside(x: Float, y: Float)
	}

	var says = TabSays.STUDY
		set(value) {
			field = value
			contentDescription = context.getString(value.words)
			invalidate()
		}
	var side = Side.LEFT
		set(value) {
			field = value
			invalidate()
		}
	/** Drawn elsewhere while it moves; its window stays, or the finger would lose it. */
	private var moving = false
	private var held = false
	private var downX = 0f
	private var downY = 0f
	private val hold = Runnable {
		held = true
		hears.tabHeld()
	}
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

	init {
		says = TabSays.STUDY
		isClickable = true
		setOnClickListener { hears.tabPressed() }
	}

	override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
		// Android's back swipe starts at this edge too, and would take the drag.
		systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
	}

	override fun onDraw(canvas: Canvas) {
		if (!moving) drawTab(canvas, context, paint, says, side, width.toFloat(), 0f)
	}

	// A press does go through performClick; lint can't follow it past the hold and the drag.
	@SuppressLint("ClickableViewAccessibility")
	override fun onTouchEvent(event: MotionEvent): Boolean {
		val x = event.rawX
		val y = event.rawY
		when (event.actionMasked) {
			MotionEvent.ACTION_OUTSIDE -> hears.touchedOutside(x, y)
			MotionEvent.ACTION_DOWN -> {
				downX = x
				downY = y
				held = false
				postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
			}
			MotionEvent.ACTION_MOVE -> {
				if (!moving && !held && hypot(x - downX, y - downY) >= context.dp(8f)) {
					removeCallbacks(hold)
					moving = true
					invalidate()
				}
				if (moving) hears.tabMoving(x.toInt(), y.toInt())
			}
			MotionEvent.ACTION_UP -> {
				removeCallbacks(hold)
				if (moving) hears.tabDropped(x.toInt(), y.toInt()) else if (!held) performClick()
				settle()
			}
			MotionEvent.ACTION_CANCEL -> {
				removeCallbacks(hold)
				if (moving) hears.tabKept()
				settle()
			}
		}
		return true
	}

	private fun settle() {
		moving = false
		invalidate()
	}

	companion object {
		const val SIZE = 48
	}
}

/** While the tab moves: the two edges it can rest at, where it would, and the text it keeps off. */
@SuppressLint("ViewConstructor")
class TabMoving(context: Context, private val says: TabSays, private val text: Box?) : View(context) {
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
	private val at = RectF()
	private var x = 0f
	private var y = 0f
	private var rest = TabPlace(Side.LEFT, 0)

	fun move(x: Float, y: Float, rest: TabPlace) {
		this.x = x
		this.y = y
		this.rest = rest
		invalidate()
	}

	override fun onDraw(canvas: Canvas) {
		val edge = context.dp(Tab.SIZE.toFloat())
		val line = context.dp(2f)
		fill(0x4D7DD3FC)
		canvas.drawRect(0f, 0f, edge, height.toFloat(), paint)
		canvas.drawRect(width - edge, 0f, width.toFloat(), height.toFloat(), paint)
		for ((colour, from) in listOf(Ink.SKY to edge - line, Ink.BACK to edge - 2 * line)) {
			fill(colour)
			canvas.drawRect(from, 0f, from + line, height.toFloat(), paint)
			canvas.drawRect(width - from - line, 0f, width - from, height.toFloat(), paint)
		}
		if (text != null) drawText(canvas, text)

		val top = rest.top + context.dp(6f)
		val left = if (rest.side == Side.LEFT) context.dp(4f) else width - context.dp(9f)
		at.set(left, top, left + context.dp(5f), top + context.dp(36f))
		dashed(canvas, context.dp(3f), context.dp(3f))

		val round = context.dp(28f)
		fill(0xBF000000.toInt())
		canvas.drawCircle(x, y, round + context.dp(2.5f), paint)
		fill(0xFF606060.toInt())
		canvas.drawCircle(x, y, round + context.dp(1f), paint)
		fill(Ink.BACK)
		canvas.drawCircle(x, y, round, paint)
		canvas.save()
		canvas.translate(x - context.dp(6.5f), y - context.dp(24f))
		drawTab(canvas, context, paint, says, Side.LEFT, 0f, 0f)
		canvas.restore()
	}

	private fun drawText(canvas: Canvas, text: Box) {
		at.set(text.left.toFloat(), text.top.toFloat(), text.right.toFloat(), text.bottom.toFloat())
		dashed(canvas, context.dp(8f), context.dp(8f))
		val words = context.getString(R.string.tab_keeps_off)
		paint.textSize = android.util.TypedValue.applyDimension(
			android.util.TypedValue.COMPLEX_UNIT_SP, 14f, resources.displayMetrics,
		)
		val wide = paint.measureText(words)
		val middle = at.centerX()
		val bottom = at.bottom - context.dp(8f)
		val high = paint.textSize + context.dp(10f)
		fill(Ink.BACK)
		canvas.drawRoundRect(
			middle - wide / 2 - context.dp(12f), bottom - high, middle + wide / 2 + context.dp(12f), bottom,
			context.dp(6f), context.dp(6f), paint,
		)
		fill(Ink.TEXT)
		canvas.drawText(words, middle - wide / 2, bottom - high / 2 - (paint.ascent() + paint.descent()) / 2, paint)
	}

	/** White dashes on a dark line, to be seen on any picture. */
	private fun dashed(canvas: Canvas, corner: Float, dash: Float) {
		paint.style = Paint.Style.STROKE
		paint.strokeWidth = context.dp(5f)
		paint.color = Ink.BACK
		canvas.drawRoundRect(at, corner, corner, paint)
		paint.strokeWidth = context.dp(2f)
		paint.color = Ink.TEXT
		paint.pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
		canvas.drawRoundRect(at, corner, corner, paint)
		paint.pathEffect = null
	}

	private fun fill(colour: Int) {
		paint.style = Paint.Style.FILL
		paint.color = colour
	}
}

/** The bar itself, against [side] of a space [width] wide: whole, an outline, or shorter with an amber dot. */
private fun drawTab(canvas: Canvas, context: Context, paint: Paint, says: TabSays, side: Side, width: Float, top: Float) {
	val edge = context.dp(1.5f)
	fun bar(from: Float, wide: Float, high: Float, colour: Int) {
		val left = if (side == Side.LEFT) context.dp(4f) else width - context.dp(4f) - wide
		val round = wide / 2
		paint.style = Paint.Style.FILL
		paint.color = Ink.EDGE
		canvas.drawRoundRect(left - edge, top + from - edge, left + wide + edge, top + from + high + edge, round + edge, round + edge, paint)
		paint.color = colour
		canvas.drawRoundRect(left, top + from, left + wide, top + from + high, round, round, paint)
	}
	when (says) {
		TabSays.STUDY -> bar(context.dp(6f), context.dp(5f), context.dp(36f), Ink.TEXT)
		TabSays.NEEDS_YOU -> {
			bar(context.dp(6f), context.dp(5f), context.dp(24f), Ink.TEXT)
			bar(context.dp(35f), context.dp(7f), context.dp(7f), Ink.AMBER)
		}
		TabSays.PAUSED -> {
			bar(context.dp(6f), context.dp(7f), context.dp(36f), Ink.TEXT)
			val left = (if (side == Side.LEFT) context.dp(4f) else width - context.dp(11f)) + context.dp(2f)
			paint.color = Ink.BACK
			canvas.drawRoundRect(
				left, top + context.dp(8f), left + context.dp(3f), top + context.dp(40f), context.dp(2f), context.dp(2f), paint,
			)
		}
	}
}
