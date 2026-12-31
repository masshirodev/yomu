package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Magnifier
import dev.masshiro.yomu.core.WordMap
import kotlin.math.hypot

/** One finger on the words: a tap presses the word, a hold opens the magnifier and letting go opens what it is on. */
class Hold(
	private val context: Context,
	private val layer: Layer,
	private val screen: Box,
	/** Asks for the next picture of the game, or with null no longer. */
	private val keepPicture: (((Bitmap, Box) -> Unit)?) -> Unit,
	private val hears: Hears,
) {
	interface Hears {
		/** The words on screen now; they can change under the finger. */
		val map: WordMap?
		fun press(word: Int)
		/** Opens the word's card, also when it is open already. */
		fun show(word: Int)
		/** The word the magnifier is on. */
		fun lookAt(word: Int?)
		/** While it is open, nothing else of ours lies over the game. */
		fun magnifying(now: Boolean)
	}

	private val main = Handler(Looper.getMainLooper())
	private val whenHeld = Runnable { begin() }
	private val slop = ViewConfiguration.get(context).scaledTouchSlop

	/** The word the finger came down on; null when no finger is on the words. */
	private var pressed: Int? = null
	private var x = 0
	private var y = 0
	/** Where the finger last rested, and whether it has left the place it came down. */
	private var restX = 0
	private var restY = 0
	private var moved = false

	private var picture: Bitmap? = null
	private var window = screen
	private var magnifier: Magnifier? = null
	private var lens: Lens? = null

	fun touch(event: MotionEvent) {
		x = event.rawX.toInt()
		y = event.rawY.toInt()
		when (event.actionMasked) {
			MotionEvent.ACTION_DOWN -> down()
			MotionEvent.ACTION_MOVE -> move()
			MotionEvent.ACTION_UP -> up()
			MotionEvent.ACTION_CANCEL -> end()
		}
	}

	private fun down() {
		end()
		pressed = hears.map?.at(x, y)?.second?.word ?: return
		moved = false
		// A screen reader has the line word by word already.
		if (context.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled) return
		// By the time a hold is one, the picture is usually there.
		keepPicture(::came)
		rest()
	}

	private fun rest() {
		restX = x
		restY = y
		main.removeCallbacks(whenHeld)
		main.postDelayed(whenHeld, holdAfter())
	}

	private fun move() {
		if (pressed == null) return
		if (magnifier != null) return follow()
		if (hypot((x - restX).toFloat(), (y - restY).toFloat()) <= slop) return
		// Too far for a tap. Once the finger rests again, it is a hold there.
		moved = true
		rest()
	}

	private fun begin() {
		val map = hears.map ?: return
		if (map.at(x, y) == null) return
		magnifier = Magnifier(map, screen, context.dp(1f), context.resources.configuration.fontScale, x)
		hears.magnifying(true)
		follow()
	}

	private fun came(picture: Bitmap, window: Box) {
		if (pressed == null) return picture.recycle()
		this.picture?.recycle()
		this.picture = picture
		this.window = window
		if (magnifier != null) follow()
	}

	private fun follow() {
		val shown = magnifier?.move(hears.map ?: return, x, y) ?: return
		hears.lookAt(shown.word)
		val picture = picture ?: return
		val lens = lens ?: Lens(context, picture, window).also {
			lens = it
			layer.show(it, screen, touches = false)
		}
		lens.show(shown)
	}

	private fun up() {
		val tapped = pressed.takeIf { !moved }
		val holding = magnifier != null
		val under = hears.map?.at(x, y)?.second?.word
		end()
		if (holding) under?.let(hears::show) else tapped?.let(hears::press)
	}

	/** The finger is gone, or what it was on is. */
	fun end() {
		main.removeCallbacks(whenHeld)
		if (pressed == null) return
		pressed = null
		keepPicture(null)
		lens?.let(layer::remove)
		lens = null
		picture?.recycle()
		picture = null
		if (magnifier == null) return
		magnifier = null
		hears.lookAt(null)
		hears.magnifying(false)
	}

	/** Phones come set to 400 or 500 ms. Only someone who chose longer needs yomu to wait longer too. */
	private fun holdAfter(): Long {
		val phones = ViewConfiguration.getLongPressTimeout()
		return if (phones > USUAL) phones.toLong() else OURS
	}

	private companion object {
		const val OURS = 300L
		const val USUAL = 500
	}
}

/** The magnifier itself: the game's own picture, enlarged. It covers the screen so that it can move without its window moving. */
@SuppressLint("ViewConstructor")
private class Lens(context: Context, private val picture: Bitmap, window: Box) : View(context) {
	private var shown: Magnifier.Shown? = null
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
	private val game = RectF(window.left.toFloat(), window.top.toFloat(), window.right.toFloat(), window.bottom.toFloat())
	private val at = RectF()
	private val outline = Path()
	private val round = context.dp(12f)

	fun show(shown: Magnifier.Shown) {
		if (this.shown == shown) return
		this.shown = shown
		invalidate()
	}

	override fun onDraw(canvas: Canvas) {
		val shown = shown ?: return
		at.set(shown.at)
		for ((out, colour) in listOf(4f to 0xCC0A0A0A.toInt(), 2f to Ink.TEXT)) {
			val by = context.dp(out)
			paint.color = colour
			canvas.drawRoundRect(at.left - by, at.top - by, at.right + by, at.bottom + by, round + by, round + by, paint)
		}
		outline.reset()
		outline.addRoundRect(at, round, round, Path.Direction.CW)
		canvas.save()
		canvas.clipPath(outline)
		canvas.drawColor(Ink.BACK)
		canvas.save()
		canvas.translate(at.centerX(), at.centerY())
		canvas.scale(shown.zoom, shown.zoom)
		canvas.translate(-shown.x, -shown.y)
		paint.color = Ink.BACK
		canvas.drawBitmap(picture, null, game, paint)
		canvas.restore()
		if (shown.word != null) drawFrame(canvas, shown.frame) else drawAway(canvas)
		canvas.restore()
	}

	private fun drawFrame(canvas: Canvas, frame: Box) {
		at.set(frame)
		// The line is inside the frame, with a dark one on each side of it.
		at.inset(context.dp(1.5f), context.dp(1.5f))
		paint.style = Paint.Style.STROKE
		for ((width, colour) in listOf(6f to Ink.BACK, 3f to Ink.SKY)) {
			paint.strokeWidth = context.dp(width)
			paint.color = colour
			canvas.drawRoundRect(at, context.dp(6.5f), context.dp(6.5f), paint)
		}
		paint.style = Paint.Style.FILL
	}

	private fun drawAway(canvas: Canvas) {
		canvas.drawColor(0xA60A0A0A.toInt())
		val words = context.getString(R.string.lens_away)
		paint.typeface = MEDIUM
		paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, resources.displayMetrics)
		val room = at.width() - context.dp(44f)
		paint.textSize *= minOf(1f, room / paint.measureText(words))
		val wide = paint.measureText(words) / 2 + context.dp(14f)
		val high = paint.textSize * 0.69f + context.dp(6f)
		val x = at.centerX()
		val y = at.centerY()
		val line = context.dp(1f)
		val corner = context.dp(8f)
		paint.color = 0xFF606060.toInt()
		canvas.drawRoundRect(x - wide - line, y - high - line, x + wide + line, y + high + line, corner + line, corner + line, paint)
		paint.color = Ink.BACK
		canvas.drawRoundRect(x - wide, y - high, x + wide, y + high, corner, corner, paint)
		paint.color = Ink.TEXT
		canvas.drawText(words, x - paint.measureText(words) / 2, y - (paint.ascent() + paint.descent()) / 2, paint)
	}

	private fun RectF.set(box: Box) = set(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat())

	private companion object {
		val MEDIUM: Typeface = Typeface.create(Typeface.DEFAULT, 500, false)
	}
}
