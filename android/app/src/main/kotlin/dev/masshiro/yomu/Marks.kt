package dev.masshiro.yomu

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue

/** What yomu draws straight on the game while something is moved: outlines, labels and the finger. */
class Marks(private val context: Context) {
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

	/** White dashes on a dark line, to be seen on any picture. */
	fun dashed(canvas: Canvas, at: RectF, corner: Float, dash: Float) {
		outline(canvas, at, corner, Ink.BACK, 5f)
		paint.pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
		outline(canvas, at, corner, Ink.TEXT, 2f)
		paint.pathEffect = null
	}

	fun outline(canvas: Canvas, at: RectF, corner: Float, colour: Int, width: Float) {
		paint.style = Paint.Style.STROKE
		paint.strokeWidth = context.dp(width)
		paint.color = colour
		canvas.drawRoundRect(at, corner, corner, paint)
	}

	/** Slanted stripes that leave what is under them readable. */
	fun stripes(canvas: Canvas, at: RectF, colour: Int) {
		canvas.save()
		canvas.clipRect(at)
		paint.style = Paint.Style.STROKE
		paint.strokeWidth = context.dp(6f)
		paint.color = colour
		var x = at.left - at.height()
		while (x < at.right) {
			canvas.drawLine(x, at.top, x + at.height(), at.bottom, paint)
			x += context.dp(17f)
		}
		canvas.restore()
	}

	/** How large a label with these words is. */
	fun size(words: String): Pair<Float, Float> {
		letters()
		return paint.measureText(words) + context.dp(20f) to paint.textSize * 1.4f + context.dp(8f)
	}

	fun label(canvas: Canvas, words: String, at: RectF, colour: Int) {
		letters()
		val corner = context.dp(6f)
		val line = context.dp(1f)
		paint.color = 0xFF606060.toInt()
		canvas.drawRoundRect(at.left - line, at.top - line, at.right + line, at.bottom + line, corner + line, corner + line, paint)
		paint.color = Ink.BACK
		canvas.drawRoundRect(at, corner, corner, paint)
		paint.color = colour
		canvas.drawText(words, at.left + context.dp(10f), at.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
	}

	private fun letters() {
		paint.style = Paint.Style.FILL
		paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, context.resources.displayMetrics)
	}

	fun finger(canvas: Canvas, x: Float, y: Float) {
		val round = context.dp(FINGER)
		paint.style = Paint.Style.FILL
		paint.color = 0x47FFFFFF
		canvas.drawCircle(x, y, round, paint)
		paint.style = Paint.Style.STROKE
		for ((width, colour) in listOf(4f to Ink.BACK, 2f to Ink.TEXT)) {
			paint.strokeWidth = context.dp(width)
			paint.color = colour
			canvas.drawCircle(x, y, round, paint)
		}
	}

	companion object {
		const val FINGER = 24f
	}
}
