package dev.masshiro.yomu

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import dev.masshiro.yomu.core.Answer
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Reading
import dev.masshiro.yomu.core.Room
import dev.masshiro.yomu.core.Word
import dev.masshiro.yomu.core.WordMap
import dev.masshiro.yomu.core.stripBy

/** The line on screen as words that can be touched, and the card of the one that was. */
class Study(
	private val context: Context,
	private val layer: Layer,
	private val screen: Box,
	private val dictionary: Dictionary,
	/** The box that was marked, and where the tab stands. */
	private val text: () -> Box?,
	private val tab: () -> Box,
	keepPicture: (((Bitmap, Box) -> Unit)?) -> Unit,
	/** The player wanted to know this word. */
	private val looked: (Word) -> Unit,
) : CardHears, Hold.Hears {
	/** The empty space around the game in its last picture. */
	var room: Room? = null

	override var map: WordMap? = null
		private set
	private val hold = Hold(context, layer, screen, keepPicture, this)
	private var rows: List<WordRow> = emptyList()
	/** The word whose card is open, and what came of asking for its meaning. */
	private var open: Int? = null
	/** The word the magnifier is on, while it is open. */
	private var held: Int? = null
	private var answer: Answer? = null
	private var card: Card? = null
	private var meanings: AllMeanings? = null
	private val main = Handler(Looper.getMainLooper())
	/** Kept while the line stays, so the card doesn't move from word to word. */
	private var place: Pair<CardForm, Box>? = null

	/** A line, or the one that was there with more or slightly other text. */
	fun line(line: Reading, words: List<Word>) {
		val before = open?.let { map?.words?.getOrNull(it) }
		val next = WordMap.of(line, words, context.dp(10))
		map = next
		next.rows.forEachIndexed { at, row ->
			val view = rows.getOrNull(at) ?: WordRow(context, ::press, hold::touch).also { rows = rows + it }
			view.show(row, next.words)
			layer.show(view, row.at)
		}
		// A window that goes takes the finger on it along, and says nothing.
		if (rows.size > next.rows.size) hold.end()
		rows.drop(next.rows.size).forEach(layer::remove)
		rows = rows.take(next.rows.size)
		// Only what the card says of a word that is still there stays true.
		if (before == null || words.getOrNull(open ?: 0) != before) closeCard() else mark()
	}

	/** The line is over. */
	fun clear() {
		hold.end()
		closeCard()
		rows.forEach(layer::remove)
		rows = emptyList()
		map = null
	}

	// ---- a finger on the words ----

	override fun press(word: Int) = if (word == open) closeCard() else show(word)

	override fun lookAt(word: Int?) {
		if (held == word) return
		held = word
		mark()
	}

	override fun magnifying(now: Boolean) {
		val seen = if (now) View.INVISIBLE else View.VISIBLE
		card?.visibility = seen
		meanings?.visibility = seen
	}

	override fun show(word: Int) {
		openCard(word)
		open?.let { map?.words?.get(it) }?.let(looked)
	}

	private fun openCard(word: Int) {
		val map = map ?: return
		main.removeCallbacksAndMessages(null)
		closeMeanings()
		open = word
		mark()
		// With text from top to bottom, the next word can be under the card.
		val covered = place?.let { (_, at) -> map.drawn(word).any { it.within(at) != null } } == true
		if (covered) {
			card?.let(layer::remove)
			card = null
			place = null
		}
		val (form, at) = place ?: placeFor(map, word).also { place = it }
		val card = card ?: Card(context, form, this).also {
			card = it
			if (ValueAnimator.areAnimatorsEnabled()) {
				it.alpha = 0f
				it.animate().alpha(1f).duration = 120
			}
		}
		ask(word)
		layer.show(card, at)
	}

	private fun ask(word: Int) {
		answer = null
		say()
		val asked = map?.words?.get(word) ?: return
		dictionary.ask(asked) { came ->
			if (open != word || map?.words?.get(word) != asked) return@ask
			answer = came
			say()
		}
	}

	private fun say() {
		val map = map ?: return
		val word = open ?: return
		card?.say(map.words[word], map.beside(word, -1) == null, map.beside(word, 1) == null, answer)
	}

	private fun mark() {
		val drawn = (held ?: open)?.let { map?.drawn(it) }.orEmpty()
		rows.forEach { it.marked = drawn }
	}

	/** Empty space first, as wide as there is; else a strip by the text. */
	private fun placeFor(map: WordMap, word: Int): Pair<CardForm, Box> {
		val text = text() ?: map.rows.first().at
		val margin = context.dp(8)
		for ((form, wanted) in listOf(CardForm.ROOM to 520, CardForm.ROOM to 345, CardForm.SIDE to 220, CardForm.SIDE to 160)) {
			val width = minOf(context.dp(wanted), screen.width - 2 * margin)
			val height = Card(context, form, this).heightFor(map.words[word], width)
			room?.place(width, width, height, text, margin, tab())?.let { return form to it }
		}
		val inside = Box(screen.left + margin, screen.top + margin, screen.right - margin, screen.bottom - margin)
		// Wider with larger text, so that it stays low.
		val width = minOf((context.dp(400) * maxOf(1f, context.resources.configuration.fontScale)).toInt(), inside.width)
		val height = Card(context, CardForm.STRIP, this).heightFor(map.words[word], width)
		val game = room?.game ?: screen
		val letters = map.drawn(word).first()
		val strip = stripBy(
			text, inside, width, height, context.dp(4),
			// A speaker's name is about as high as the text, in a frame of its own.
			name = letters.height * 8 / 5, face = (game.top + game.bottom) / 2,
		)
		// With text from top to bottom it has to cover some: never the word itself.
		if (map.drawn(word).none { it.within(strip) != null }) return CardForm.STRIP to strip
		return CardForm.STRIP to strip.copy(top = inside.bottom - height, bottom = inside.bottom)
	}

	// ---- what is pressed on the card ----

	override fun step(by: Int) {
		openCard(map?.beside(open ?: return, by) ?: return)
		// On the way to another word, this one wasn't looked up.
		main.postDelayed({ open?.let { map?.words?.get(it) }?.let(looked) }, STAYED)
	}

	override fun askAgain() {
		ask(open ?: return)
	}

	override fun allMeanings() {
		val found = answer as? Answer.Found ?: return
		val word = map?.words?.get(open ?: return) ?: return
		val (_, at) = place ?: return
		closeMeanings()
		val view = AllMeanings(context, word, found, ::closeMeanings)
		val margin = context.dp(8)
		val width = maxOf(at.width, minOf(context.dp(400), screen.width - 2 * margin))
		val left = at.left.coerceIn(screen.left + margin, maxOf(screen.left + margin, screen.right - margin - width))
		// Never smaller than the card, which stays open behind it.
		val wanted = maxOf(layer.measure(view, width).second, at.height)
		// It grows from the card away from the text, and scrolls when that isn't enough.
		val up = at.bottom - screen.top - margin
		val down = screen.bottom - margin - at.top
		val overText = text()?.let { at.top < it.top } == true
		view.also { meanings = it }
		if (overText && up >= minOf(wanted, down)) {
			val high = minOf(wanted, up)
			layer.show(view, Box(left, at.bottom - high, left + width, at.bottom))
		} else {
			layer.show(view, Box(left, at.top, left + width, at.top + minOf(wanted, down)))
		}
	}

	private fun closeMeanings() {
		meanings?.let(layer::remove)
		meanings = null
	}

	override fun closeCard() {
		main.removeCallbacksAndMessages(null)
		closeMeanings()
		card?.let(layer::remove)
		card = null
		place = null
		answer = null
		val was = open ?: return
		open = null
		mark()
		// A screen reader goes on from the word it left.
		rows.forEach { it.focus(was) }
	}

	private companion object {
		const val STAYED = 1000L
	}
}

/** One row of the line, lying on the game's own: a place to touch for each word, and nothing drawn until one is open. */
@SuppressLint("ViewConstructor")
private class WordRow(context: Context, private val press: (Int) -> Unit, private val touch: (MotionEvent) -> Unit) : ViewGroup(context) {
	private var row: WordMap.Row? = null
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

	/** Where the open word stands, on the screen. */
	var marked: List<Box> = emptyList()
		set(value) {
			field = value
			invalidate()
		}

	init {
		setWillNotDraw(false)
	}

	// A finger can slide to another word and stay down while the words change, so
	// the row takes it. The words' own clicks are for screen readers and keyboards.
	override fun onInterceptTouchEvent(event: MotionEvent) = true

	@SuppressLint("ClickableViewAccessibility")
	override fun onTouchEvent(event: MotionEvent): Boolean {
		touch(event)
		return true
	}

	fun show(row: WordMap.Row, words: List<Word>) {
		this.row = row
		removeAllViews()
		for (area in row.areas) addView(Touch(context).apply {
			contentDescription = spokenOf(words[area.word])
			setOnClickListener { press(area.word) }
		})
		requestLayout()
	}

	/**
	 * Lint is right that focus isn't an app's to move. Here the window that had it
	 * was just taken away, and the word is where the reader came from. Android
	 * ignores this without a screen reader.
	 */
	@SuppressLint("AccessibilityFocus")
	fun focus(word: Int) {
		val at = row?.areas?.indexOfFirst { it.word == word } ?: return
		getChildAt(at)?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
	}

	override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
		val row = row ?: return
		row.areas.forEachIndexed { at, area ->
			getChildAt(at).layout(area.at.left - row.at.left, 0, area.at.right - row.at.left, area.at.height)
		}
	}

	override fun onDraw(canvas: Canvas) {
		val row = row ?: return
		val high = context.dp(3f)
		val edge = context.dp(1f)
		for (word in marked.filter { it.within(row.at) != null && it.top >= row.at.top && it.bottom <= row.at.bottom }) {
			val left = (word.left - row.at.left).toFloat()
			val right = (word.right - row.at.left).toFloat()
			val top = minOf(word.bottom - row.at.top + edge, height - high - edge)
			paint.color = Ink.BACK
			canvas.drawRoundRect(left - edge, top - edge, right + edge, top + high + edge, high, high, paint)
			paint.color = Ink.SKY
			canvas.drawRoundRect(left, top, right, top + high, high, high, paint)
		}
	}

	private class Touch(context: Context) : View(context) {
		override fun getAccessibilityClassName(): CharSequence = Button::class.java.name
	}
}
