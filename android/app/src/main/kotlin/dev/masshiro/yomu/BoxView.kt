package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.BoxEditor
import dev.masshiro.yomu.core.Part

/** The game standing still, dark but for the box around its text, which is dragged into place. */
@SuppressLint("ViewConstructor")
class BoxView(
	context: Context,
	private val editor: BoxEditor,
	private val shot: Shot?,
	private val dragging: (Boolean) -> Unit,
) : View(context) {
	/** What the buttons move; null while fingers do it. */
	var chosen: Part? = null
		set(value) {
			field = value
			invalidate()
		}

	private var taken: Part? = null
	private var old: Box? = null
	private var downX = 0
	private var downY = 0
	private var fingerX = 0
	private var fingerY = 0
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
	private val at = RectF()
	private val outline = Path()

	init {
		contentDescription = context.getString(R.string.mark_box)
	}

	fun nudge(part: Part, dx: Int, dy: Int) {
		editor.take()
		editor.drag(part, dx, dy)
		invalidate()
	}

	/** What the enlarged view and the handles need around the box: nothing else should lie there. */
	fun busy(): List<Box> {
		val box = editor.box
		val around = dp(47)
		val handles = Box(box.left - around, box.top - around, box.right + around, box.bottom + around)
		return listOfNotNull(handles, enlarged()?.first)
	}

	// Moving without a finger is what the buttons are for.
	@SuppressLint("ClickableViewAccessibility")
	override fun onTouchEvent(event: MotionEvent): Boolean {
		val x = event.x.toInt()
		val y = event.y.toInt()
		fingerX = x
		fingerY = y
		when (event.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				taken = editor.at(x, y) ?: return true
				downX = x
				downY = y
				editor.take()
				old = editor.box
				dragging(true)
			}
			MotionEvent.ACTION_MOVE -> taken?.let { editor.drag(it, x - downX, y - downY) }
			// The last move can be a little short of where the finger lifted.
			MotionEvent.ACTION_UP -> taken?.let {
				editor.drag(it, x - downX, y - downY)
				letGo()
			}
			MotionEvent.ACTION_CANCEL -> taken?.let {
				editor.undo()
				letGo()
			}
		}
		invalidate()
		return true
	}

	private fun letGo() {
		taken = null
		old = null
		dragging(false)
	}

	override fun onDraw(canvas: Canvas) {
		val box = editor.box
		drawScene(canvas, box)
		old?.takeIf { taken == Part.WHOLE }?.let { drawOld(canvas, it) }
		at.set(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat())
		// Outside the box, so the line never covers the text it is being fitted to.
		stroke(at, 0f, 5f, Ink.BACK)
		stroke(at, 0f, 2f, Ink.SKY)
		val lit = taken ?: chosen
		for (part in Part.entries) if (part != Part.WHOLE) drawHandle(canvas, part, part == lit)
		enlarged()?.let { (place, x, y) -> drawEnlarged(canvas, place, x, y) }
		if (taken != null) drawFinger(canvas)
	}

	private lateinit var on: Canvas

	private fun drawScene(canvas: Canvas, box: Box) {
		on = canvas
		if (shot != null) {
			at.set(shot.window.left.toFloat(), shot.window.top.toFloat(), shot.window.right.toFloat(), shot.window.bottom.toFloat())
			paint.color = Ink.BACK
			canvas.drawBitmap(shot.picture, null, at, paint)
		}
		canvas.save()
		canvas.clipOutRect(box.left, box.top, box.right, box.bottom)
		canvas.drawColor(0x8C000000.toInt())
		canvas.restore()
	}

	private fun drawOld(canvas: Canvas, old: Box) {
		at.set(old.left.toFloat(), old.top.toFloat(), old.right.toFloat(), old.bottom.toFloat())
		paint.style = Paint.Style.STROKE
		paint.color = Ink.BACK
		paint.strokeWidth = context.dp(4f)
		canvas.drawRect(at, paint)
		paint.color = Ink.TEXT
		paint.strokeWidth = context.dp(2f)
		paint.pathEffect = DashPathEffect(floatArrayOf(context.dp(6f), context.dp(6f)), 0f)
		canvas.drawRect(at, paint)
		paint.pathEffect = null
		paint.style = Paint.Style.FILL
	}

	private fun stroke(rect: RectF, round: Float, width: Float, colour: Int) {
		val line = context.dp(width)
		paint.style = Paint.Style.STROKE
		paint.strokeWidth = line
		paint.color = colour
		val out = context.dp(2.5f)
		on.drawRoundRect(rect.left - out, rect.top - out, rect.right + out, rect.bottom + out, round, round, paint)
		paint.style = Paint.Style.FILL
	}

	private fun drawHandle(canvas: Canvas, part: Part, lit: Boolean) {
		val (x, y) = editor.handle(part)
		val wide = context.dp(if (part.isCorner) 7f else if (part.across != 0) 3f else 15f)
		val high = context.dp(if (part.isCorner) 7f else if (part.across != 0) 15f else 3f)
		val round = context.dp(7f)
		val edge = context.dp(2f)
		paint.color = Ink.BACK
		canvas.drawRoundRect(x - wide - edge, y - high - edge, x + wide + edge, y + high + edge, round + edge, round + edge, paint)
		paint.color = if (lit) Ink.SKY else Ink.TEXT
		canvas.drawRoundRect(x - wide, y - high, x + wide, y + high, round, round, paint)
	}

	/** Where the enlarged view lies, and the place on the box's edge in the middle of it. */
	private fun enlarged(): Triple<Box, Int, Int>? {
		val part = (taken ?: chosen)?.takeIf { it != Part.WHOLE && shot != null } ?: return null
		val box = editor.box
		val x = if (part.across < 0) box.left else if (part.across > 0) box.right else along(fingerX, box.left, box.right)
		val y = if (part.down < 0) box.top else if (part.down > 0) box.bottom else along(fingerY, box.top, box.bottom)
		val wide = dp(190)
		val high = dp(112)
		val edge = dp(4)
		val left = (x - wide / 2).coerceIn(edge, maxOf(edge, width - wide - edge))
		val above = box.top - dp(44) - high
		val top = if (above >= edge) above else minOf(box.bottom + dp(44), height - high - edge)
		return Triple(Box(left, top, left + wide, top + high), x, y)
	}

	private fun along(finger: Int, low: Int, high: Int) = if (taken == null) (low + high) / 2 else finger.coerceIn(low, high)

	private fun drawEnlarged(canvas: Canvas, place: Box, x: Int, y: Int) {
		at.set(place.left.toFloat(), place.top.toFloat(), place.right.toFloat(), place.bottom.toFloat())
		val round = context.dp(12f)
		outline.reset()
		outline.addRoundRect(at, round, round, Path.Direction.CW)
		canvas.save()
		canvas.clipPath(outline)
		canvas.drawColor(Ink.BACK)
		canvas.translate((place.left + place.right) / 2f, (place.top + place.bottom) / 2f)
		canvas.scale(ZOOM, ZOOM)
		canvas.translate(-x.toFloat(), -y.toFloat())
		val box = editor.box
		drawScene(canvas, box)
		// The edge itself is the inner side of the line: what is inside it is read.
		at.set(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat())
		paint.style = Paint.Style.STROKE
		for ((width, colour) in listOf(3f to Ink.BACK, 1.5f to Ink.SKY)) {
			val line = context.dp(width) / ZOOM
			paint.strokeWidth = line * 2
			paint.color = colour
			canvas.drawRect(at.left - line, at.top - line, at.right + line, at.bottom + line, paint)
		}
		paint.style = Paint.Style.FILL
		canvas.restore()
		at.set(place.left.toFloat(), place.top.toFloat(), place.right.toFloat(), place.bottom.toFloat())
		on = canvas
		at.inset(context.dp(2.5f), context.dp(2.5f))
		stroke(at, round, 5f, Ink.BACK)
		stroke(at, round, 2f, Ink.TEXT)
	}

	private fun drawFinger(canvas: Canvas) {
		val round = context.dp(24f)
		paint.color = 0x47FFFFFF
		canvas.drawCircle(fingerX.toFloat(), fingerY.toFloat(), round, paint)
		paint.style = Paint.Style.STROKE
		paint.strokeWidth = context.dp(4f)
		paint.color = Ink.BACK
		canvas.drawCircle(fingerX.toFloat(), fingerY.toFloat(), round, paint)
		paint.strokeWidth = context.dp(2f)
		paint.color = Ink.TEXT
		canvas.drawCircle(fingerX.toFloat(), fingerY.toFloat(), round, paint)
		paint.style = Paint.Style.FILL
	}

	private fun dp(value: Int) = context.dp(value)

	private companion object {
		const val ZOOM = 2.2f
	}
}

/** Only shows where a box is. */
@SuppressLint("ViewConstructor")
class BoxOutline(context: Context, private val box: Box) : View(context) {
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

	override fun onDraw(canvas: Canvas) {
		val out = context.dp(2.5f)
		for ((width, colour) in listOf(5f to Ink.BACK, 2f to Ink.SKY)) {
			paint.strokeWidth = context.dp(width)
			paint.color = colour
			canvas.drawRect(box.left - out, box.top - out, box.right + out, box.bottom + out, paint)
		}
	}
}
