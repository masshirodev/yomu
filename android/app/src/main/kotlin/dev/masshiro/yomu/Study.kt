package dev.masshiro.yomu

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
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
import dev.masshiro.yomu.core.KeptLine
import dev.masshiro.yomu.core.LineKeeper
import dev.masshiro.yomu.core.OwnPlace
import dev.masshiro.yomu.core.Reading
import dev.masshiro.yomu.core.Room
import dev.masshiro.yomu.core.Word
import dev.masshiro.yomu.core.WordMap
import dev.masshiro.yomu.core.stripBy

/** Where the player put the panels, and the form and width the card had there. */
data class Own(val form: CardForm, val width: Int, val place: OwnPlace)

/** The line on screen as words that can be touched, and the card of the one that was. */
class Study(
	private val context: Context,
	private val layer: Layer,
	private val game: Overlay.Game,
	private val settings: Settings,
	private val dictionary: Dictionary,
	/** Where the tab stands. */
	private val tab: () -> Box,
	private val asks: Overlay.Asks,
	/** A card opened, closed, or was put away. */
	private val changed: () -> Unit,
) : CardHears, Hold.Hears, Mover.Moved {
	/** A word whose card is open or put away. Its line can be over by then: [map] is no longer the one on screen. */
	private class Shown(var map: WordMap, val word: Int, var line: KeptLine?) {
		/** What came of asking for its meaning. */
		var answer: Answer? = null
		/** When it was put away: all its meanings were open. */
		var all = false

		val asked get() = map.words[word]
	}

	/** The empty space around the game in its last picture. */
	var room: Room? = null

	override var map: WordMap? = null
		private set
	private val screen = game.screen
	private val inside = context.dp(8).let { Box(screen.left + it, screen.top + it, screen.right - it, screen.bottom - it) }
	private val hold = Hold(context, layer, screen, asks::keepPicture, this)
	private val mover = Mover(context, layer, screen, inside, this)
	override var rows: List<Box> = emptyList()
		private set
	private var views: List<WordRow> = emptyList()
	private var open: Shown? = null
	private var hidden: Shown? = null
	/** The word the magnifier is on, while it is open. */
	private var held: Int? = null
	private var card: Card? = null
	private var meanings: AllMeanings? = null
	private var meaningsAt = screen
	private val main = Handler(Looper.getMainLooper())
	/** Kept while the line stays, so the card doesn't move from word to word. */
	private var place: Pair<CardForm, Box>? = null
	/** Known from placing it, or once asked: working it out takes long enough to feel at the start of a drag. */
	private var automaticCard: Box? = null

	val opened get() = open != null
	/** The word that was put away. */
	val away get() = hidden?.asked?.surface
	val moves get() = mover.busy

	/** A line, or the one that was there with more or slightly other text. */
	fun line(line: Reading, words: List<Word>) {
		val was = map
		val next = WordMap.of(line, words, context.dp(10))
		map = next
		rows = next.rows.map { it.at }
		next.rows.forEachIndexed { at, row ->
			val view = views.getOrNull(at) ?: WordRow(context, ::press, hold::touch).also { views = views + it }
			view.show(row, next.words)
			layer.show(view, row.at)
		}
		// A window that goes takes the finger on it along, and says nothing.
		if (views.size > next.rows.size) hold.end()
		views.drop(next.rows.size).forEach(layer::remove)
		views = views.take(next.rows.size)

		hidden?.let { if (it.goesOn(was, next)) it.now(next) }
		val open = open ?: return
		when {
			open.goesOn(was, next) -> {
				val earlier = open.map !== was
				open.now(next)
				if (earlier) reopen(open, upgraded = true) else mark()
			}
			// Only what the card says of a word that is still there stays true.
			open.map === was -> closeCard()
		}
	}

	/** Whether its word is still there, in what is surely still its line. */
	private fun Shown.goesOn(was: WordMap?, next: WordMap) =
		next.words.getOrNull(word) == asked && (map === was || LineKeeper.goesOn(map.text, next.text))

	private fun Shown.now(next: WordMap) {
		map = next
		line = asks.line()
	}

	/** The line is over. A card brought back from an earlier one isn't about it, and stays. */
	fun clear() {
		hold.end()
		if (open?.map === map) closeCard()
		views.forEach(layer::remove)
		views = emptyList()
		rows = emptyList()
		map = null
	}

	/** The player turned to the game or to something else of yomu's. What was put away stays so. */
	fun close() {
		closeCard()
		clear()
	}

	// ---- a finger on the words ----

	override fun press(word: Int) = if (open?.map === map && word == open?.word) closeCard() else show(word)

	override fun lookAt(word: Int?) {
		if (held == word) return
		held = word
		mark()
	}

	override fun magnifying(now: Boolean) {
		if (now) mover.done()
		seen(!now)
	}

	override fun show(word: Int) {
		openCard(Shown(map ?: return, word, asks.line()))
		looked()
	}

	private fun looked() = open?.let { asks.looked(it.asked, it.line) }

	private fun openCard(next: Shown) {
		main.removeCallbacksAndMessages(null)
		closeMeanings()
		mover.done()
		hidden = null
		// With text from top to bottom, the next word can be under the card, unless the player wants it there.
		val covered = settings.ownPlace(game) == null && place?.let { (_, at) -> next.map.drawn(next.word).any { it.within(at) != null } } == true
		if (covered || open?.map !== next.map) dropCard()
		open = next
		mark()
		showCard(next)
		if (next.answer == null) ask(next) else say()
		changed()
	}

	private fun showCard(shown: Shown) {
		val (form, at) = place ?: placeFor(shown).also { place = it }
		val anew = card == null
		val card = card ?: Card(context, form, this, shown.earlier, mover.grab).also {
			card = it
			if (ValueAnimator.areAnimatorsEnabled()) {
				it.alpha = 0f
				it.animate().alpha(1f).duration = 120
			}
		}
		layer.show(card, at)
		mover.follow(anew)
	}

	private val Shown.earlier get() = map.text.takeIf { map !== this@Study.map }

	private fun ask(shown: Shown) {
		shown.answer = null
		say()
		dictionary.ask(shown.asked) { came ->
			shown.answer = came
			if (open === shown) say()
		}
	}

	private fun say() {
		val (map, word, answer) = open?.run { Triple(map, word, answer) } ?: return
		card?.say(map.words[word], map.beside(word, -1) == null, map.beside(word, 1) == null, answer)
	}

	private fun mark() {
		val drawn = (held ?: open?.takeIf { it.map === map }?.word)?.let { map?.drawn(it) }.orEmpty()
		views.forEach { it.marked = drawn }
	}

	// ---- where the card goes ----

	/** Where the player put it, else where it goes by itself. */
	private fun placeFor(shown: Shown): Pair<CardForm, Box> {
		val own = settings.ownPlace(game) ?: return automaticFor(shown).also { automaticCard = it.second }
		val width = minOf(own.width, inside.width)
		return own.form to own.place.box(inside, width, highOf(own.form, shown, width))
	}

	private fun highOf(form: CardForm, shown: Shown, width: Int) = Card(context, form, this, shown.earlier, null).heightFor(shown.asked, width)

	/** Empty space first, as wide as there is, and low if it has to be; else a strip by the text. */
	private fun automaticFor(shown: Shown): Pair<CardForm, Box> {
		val letters = shown.map.drawn(shown.word)
		val text = text ?: shown.map.rows.first().at
		// The strip is wider with larger text, so that it stays low.
		val large = maxOf(1f, context.resources.configuration.fontScale)
		for ((form, wanted) in listOf(CardForm.ROOM to 520f, CardForm.ROOM to 345f, CardForm.SIDE to 220f, CardForm.SIDE to 160f, CardForm.STRIP to 400 * large)) {
			val width = minOf(context.dp(wanted).toInt(), inside.width)
			room?.place(width, width, highOf(form, shown, width), text, context.dp(8), tab())?.let { return form to it }
		}
		val width = minOf(context.dp(400 * large).toInt(), inside.width)
		val height = highOf(CardForm.STRIP, shown, width)
		val picture = room?.game ?: screen
		val strip = stripBy(
			text, inside, width, height, context.dp(4),
			// A speaker's name is about as high as the text, in a frame of its own.
			name = letters.first().height * 8 / 5, face = (picture.top + picture.bottom) / 2,
		)
		// With text from top to bottom it has to cover some: never the word itself.
		if (letters.none { it.within(strip) != null }) return CardForm.STRIP to strip
		return CardForm.STRIP to strip.copy(top = inside.bottom - height, bottom = inside.bottom)
	}

	// ---- moving it ----

	override val at get() = if (meanings != null) meaningsAt else place?.second ?: screen

	override val automatic: Box
		get() {
			val shown = open ?: return screen
			val at = automaticCard ?: automaticFor(shown).second.also { automaticCard = it }
			return if (meanings == null) at else meaningsBy(at, shown, own = null) ?: at
		}

	override val text get() = settings.box(game)

	override fun put(at: Box) {
		val list = meanings
		if (list != null) {
			meaningsAt = at
			// It lies behind the list, and stays there.
			card?.visibility = View.INVISIBLE
			layer.show(list, at)
		} else card?.let { layer.show(it, at) }
	}

	override fun keep(at: Box?) {
		val shown = open ?: return
		val (form, box) = place ?: return
		settings.keepPlace(game, at?.let { Own(form, box.width, OwnPlace.of(it, inside)) })
		reopen(shown)
	}

	/** The same card in the place and the form it has now; [upgraded] when its line turned out to be the one on screen. */
	private fun reopen(shown: Shown, upgraded: Boolean = false) {
		val next = placeFor(shown)
		val all = meanings != null
		if (card != null && next.first == place?.first && next.second.width == place?.second?.width && !all && !upgraded) {
			place = next
			return showCard(shown)
		}
		closeMeanings()
		dropCard()
		place = next
		showCard(shown)
		say()
		mark()
		if (all) allMeanings()
	}

	override fun seen(seen: Boolean) {
		val now = if (seen) View.VISIBLE else View.INVISIBLE
		card?.visibility = now
		meanings?.visibility = now
		mover.seen(seen)
	}

	// ---- putting it away ----

	override fun putAway() {
		val was = open ?: return
		was.all = meanings != null
		closeCard()
		hidden = was
		changed()
	}

	fun bringBack() {
		val was = hidden ?: return
		openCard(was)
		if (was.all) allMeanings()
	}

	// ---- what is pressed on the card ----

	override fun step(by: Int) {
		val from = open ?: return
		openCard(Shown(from.map, from.map.beside(from.word, by) ?: return, from.line))
		// On the way to another word, this one wasn't looked up.
		main.postDelayed(::looked, STAYED)
	}

	override fun askAgain() {
		ask(open ?: return)
	}

	override fun allMeanings() {
		val shown = open ?: return
		val found = shown.answer as? Answer.Found ?: return
		val (_, card) = place ?: return
		closeMeanings()
		meaningsAt = meaningsBy(card, shown, settings.ownPlace(game)) ?: return
		meanings = AllMeanings(context, shown.asked, found, ::closeList).also { layer.show(it, meaningsAt) }
		mover.follow(anew = true)
	}

	/** It grows from the card away from the text, or from the player's own place, and scrolls when that isn't enough. */
	private fun meaningsBy(card: Box, shown: Shown, own: Own?): Box? {
		val found = shown.answer as? Answer.Found ?: return null
		val width = maxOf(card.width, minOf(context.dp(400), inside.width))
		// Never smaller than the card, which stays open behind it.
		val wanted = maxOf(layer.measure(AllMeanings(context, shown.asked, found) {}, width).second, card.height)
		if (own != null) return own.place.box(inside, width, minOf(wanted, inside.height))
		val left = card.left.coerceIn(inside.left, maxOf(inside.left, inside.right - width))
		val up = card.bottom - inside.top
		val down = inside.bottom - card.top
		val overText = text?.let { card.top < it.top } == true
		if (!overText || up < minOf(wanted, down)) return Box(left, card.top, left + width, card.top + minOf(wanted, down))
		return Box(left, card.bottom - minOf(wanted, up), left + width, card.bottom)
	}

	/** Back to the card behind it. */
	private fun closeList() {
		closeMeanings()
		mover.follow()
	}

	private fun closeMeanings() {
		meanings?.let(layer::remove)
		meanings = null
		card?.visibility = View.VISIBLE
	}

	private fun dropCard() {
		card?.let(layer::remove)
		card = null
		place = null
		automaticCard = null
	}

	override fun closeCard() {
		main.removeCallbacksAndMessages(null)
		mover.close()
		closeMeanings()
		dropCard()
		val was = open ?: return
		open = null
		mark()
		// A screen reader goes on from the word it left.
		if (was.map === map) views.forEach { it.focus(was.word) }
		changed()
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
