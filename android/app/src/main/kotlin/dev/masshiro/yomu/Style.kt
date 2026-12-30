package dev.masshiro.yomu

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** The drawing's colours that code needs; the layouts use the same ones from colors.xml. */
object Ink {
	const val BACK = 0xFF0A0A0A.toInt()
	const val TEXT = 0xFFFAFAFA.toInt()
	const val SECOND = 0xFFD4D4D4.toInt()
	const val OUTLINE = 0xFF737373.toInt()
	const val CHOSEN = 0xFFE5E5E5.toInt()
	const val ON_SKY = 0xFF082F49.toInt()
	const val SKY = 0xFF7DD3FC.toInt()
	const val AMBER = 0xFFFBBF24.toInt()

	/** Around everything white that lies straight on the game. */
	const val EDGE = 0xBF0A0A0A.toInt()
}

/** Density-independent pixels as real ones. */
fun Context.dp(value: Float) = value * resources.displayMetrics.density
fun Context.dp(value: Int) = Math.round(dp(value.toFloat()))

/**
 * A panel's back: near black, with a light line and a dark line around it, so
 * one of the two shows on any picture. The lines are inside its bounds: a panel
 * has [LINES] dp of room for them on every side.
 */
class PanelBack(context: Context) : Drawable() {
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
	private val lines = context.dp(LINES)
	private val light = context.dp(1f)
	private val round = context.dp(12f)
	private val at = RectF()

	override fun draw(canvas: Canvas) {
		layer(canvas, 0f, 0xBF000000.toInt())
		layer(canvas, lines - light, 0xFF606060.toInt())
		layer(canvas, lines, Ink.BACK)
	}

	private fun layer(canvas: Canvas, inset: Float, colour: Int) {
		at.set(bounds)
		at.inset(inset, inset)
		paint.color = colour
		val corner = round + lines - inset
		canvas.drawRoundRect(at, corner, corner, paint)
	}

	override fun setAlpha(alpha: Int) = Unit
	override fun setColorFilter(filter: ColorFilter?) = Unit
	@Deprecated("Android still asks", ReplaceWith("PixelFormat.TRANSLUCENT"))
	override fun getOpacity() = PixelFormat.TRANSLUCENT

	companion object {
		const val LINES = 2.5f
	}
}
