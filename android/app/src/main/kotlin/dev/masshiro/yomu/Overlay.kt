package dev.masshiro.yomu

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.KeptLine
import dev.masshiro.yomu.core.Side
import dev.masshiro.yomu.core.TabPlace
import dev.masshiro.yomu.core.Word

/** Everything drawn over one game, from when it comes to the front until it leaves. */
class Overlay(context: Context, private val settings: Settings, private val game: Game, dictionary: Dictionary, private val asks: Asks) : Tab.Hears {
	/** A game on one shape of screen: what a place is kept for. */
	data class Game(val name: String, val screen: Box)

	/** What the player asked of yomu here. */
	interface Asks {
		fun pause(paused: Boolean)
		fun leave()
		/** No yomu in any game until its app is opened. */
		fun shut()
		/** A picture of the game now; null when there is none. */
		fun shot(then: (Shot?) -> Unit)
		fun read(shot: Shot, box: Box, then: (String) -> Unit)
		/** The next picture taken while reading, and where its window stands; it is [then]'s to recycle. Null: not wanted any more. */
		fun keepPicture(then: ((Bitmap, Box) -> Unit)?)
		/** Marking or being asked is over: look at the game again. */
		fun marked()
		/** They wanted to know this word, of the line being read or of one before it. */
		fun looked(word: Word, line: KeptLine?)
		/** The line being read. */
		fun line(): KeptLine?
		/** Opens the choice of which story this game is. */
		fun chooseStory()
		/** They touched the game itself, not anything of ours. */
		fun touchedGame()
	}

	// An accessibility service has no theme, and the layouts need one.
	private val context = ContextThemeWrapper(context, R.style.Overlay)
	private val layer = Layer(context)
	private val size = context.dp(Tab.SIZE)
	private val tab = Tab(this.context, this)
	private var place = settings.tab(game) ?: firstPlace()
	private var says = TabSays.STUDY
	private var menu: View? = null
	private var moving: TabMoving? = null
	private var sliding: ValueAnimator? = null
	private var asked: List<View> = emptyList()
	val study = Study(this.context, layer, game, settings, dictionary, { place.box(game.screen, size) }, asks, ::refresh)

	/** Nothing is read while the player marks or is asked. */
	var marking = false
		private set
	/** The player moves something of yomu's, and isn't reading. */
	val moves get() = moving != null || study.moves
	/** Where the text would be, from another shape of screen. */
	private var guess: Box? = null
	private var guessedFrom: Shot? = null

	private val text get() = settings.box(game)

	var paused = false
		set(value) {
			field = value
			if (value) study.close()
			refresh()
		}
	var needsYou = false
		set(value) {
			field = value
			refresh()
		}

	init {
		refresh()
		showTab()
	}

	fun close() {
		sliding?.cancel()
		study.close()
		layer.clear()
	}

	private fun refresh() {
		val away = study.away
		says = when {
			needsYou -> TabSays.NEEDS_YOU
			paused -> TabSays.PAUSED
			study.opened -> TabSays.OPEN
			away != null -> TabSays.PUT_AWAY
			else -> TabSays.STUDY
		}
		tab.say(says, away.orEmpty())
	}

	/** High on the left, where a thumb isn't, unless the text is there. */
	private fun firstPlace() =
		TabPlace.nearest(0, context.dp(40) + size / 2, game.screen, text, size)

	private fun showTab() {
		tab.side = place.side
		layer.show(tab, place.box(game.screen, size))
	}

	// ---- the tab ----

	/** Puts away what is open or brings it back; with neither, the menu. */
	override fun tabPressed() = when {
		menu != null -> closeMenu()
		study.opened -> study.putAway()
		says == TabSays.PUT_AWAY -> study.bringBack()
		else -> openMenu()
	}

	override fun tabHeld() = openMenu()

	override fun tabMoving(x: Int, y: Int) {
		sliding?.cancel()
		closeMenu()
		val guide = moving ?: TabMoving(context, says, text).also {
			moving = it
			layer.show(it, game.screen, touches = false)
		}
		guide.move(x.toFloat(), y.toFloat(), TabPlace.nearest(x, y, game.screen, text, size))
	}

	override fun tabDropped(x: Int, y: Int) {
		place = TabPlace.nearest(x, y, game.screen, text, size)
		settings.keepTab(game, place)
		val guide = moving ?: return
		val rest = place.box(game.screen, size)
		if (!ValueAnimator.areAnimatorsEnabled()) return tabKept()
		sliding = ValueAnimator.ofFloat(0f, 1f).apply {
			duration = 150
			addUpdateListener {
				val done = it.animatedValue as Float
				guide.move(x + (rest.left + size / 2 - x) * done, y + (rest.top + size / 2 - y) * done, place)
				if (done == 1f) tabKept()
			}
			start()
		}
	}

	override fun tabKept() {
		moving?.let(layer::remove)
		moving = null
		showTab()
	}

	override fun touchedOutside(x: Float, y: Float) {
		// Of a touch on another app Android says only that there was one, at 0, 0.
		if ((x != 0f || y != 0f) && layer.holds(x, y)) return
		closeMenu()
		// The game may be on its next line already; if not, this one is back in a moment.
		study.close()
		asks.touchedGame()
	}

	// ---- the menu ----

	private fun openMenu() {
		if (menu != null) return
		study.closeCard()
		val view = View.inflate(context, R.layout.menu, null)
		view.background = PanelBack(context)
		view.findViewById<TextView>(R.id.pause).apply {
			setText(if (paused) R.string.menu_resume else R.string.menu_pause)
			choose { asks.pause(!paused) }
		}
		val marked = text
		view.findViewById<TextView>(R.id.mark).apply {
			setText(if (marked == null) R.string.menu_mark else R.string.menu_mark_again)
			choose { mark(marked ?: guess) }
		}
		if (marked == null) view.findViewById<View>(R.id.pause).visibility = View.GONE
		view.findViewById<TextView>(R.id.story).apply {
			text = settings.story(game.name)?.let { context.getString(R.string.menu_story, it.title) } ?: context.getString(R.string.menu_no_story)
			choose(asks::chooseStory)
		}
		view.findViewById<TextView>(R.id.leave).choose(asks::leave)
		view.findViewById<TextView>(R.id.close).choose(asks::shut)
		menu = view
		val (width, height) = layer.measure(view, game.screen.width)
		val edge = context.dp(14f - PanelBack.LINES).toInt()
		val left = if (place.side == Side.LEFT) game.screen.left + edge else game.screen.right - edge - width
		val top = place.box(game.screen, size).top.coerceIn(game.screen.top, maxOf(game.screen.top, game.screen.bottom - height))
		layer.show(view, Box(left, top, left + width, top + height))
	}

	private fun closeMenu() {
		menu?.let(layer::remove)
		menu = null
	}

	private fun View.choose(then: () -> Unit) = setOnClickListener {
		closeMenu()
		then()
	}

	// ---- marking the text ----

	private fun mark(from: Box?) {
		if (marking) return
		marking = true
		study.close()
		asks.shot { shot ->
			val start = from ?: (shot?.room?.game ?: game.screen).usualPlace()
			lateinit var view: Marking
			view = Marking(
				context, game.screen, start, shot,
				read = { box, then -> if (shot == null) then("") else asks.read(shot, box, then) },
				done = { box ->
					layer.remove(view)
					if (box != null) keep(box, shot)
					unmark()
				},
			)
			tab.visibility = View.INVISIBLE
			layer.show(view, game.screen)
		}
	}

	/** Most games keep their text in a wide box low in the picture. */
	private fun Box.usualPlace() = Box(left + width * 15 / 100, top + height * 72 / 100, right - width * 15 / 100, bottom - height * 8 / 100)

	private fun keep(box: Box, shot: Shot?) {
		settings.mark(game, box, shot?.room?.game ?: game.screen)
		// It may have been put on the tab's own place.
		place = settings.tab(game) ?: firstPlace()
		val middle = place.box(game.screen, size)
		place = TabPlace.nearest((middle.left + middle.right) / 2, (middle.top + middle.bottom) / 2, game.screen, box, size)
	}

	private fun unmark() {
		marking = false
		tab.visibility = View.VISIBLE
		showTab()
		asks.marked()
	}

	/** Reads where a box from another shape of screen would be on this one. */
	fun guess(box: Box, shot: Shot) {
		guess = box
		guessedFrom = shot
	}

	/** The box from another shape seems to be in the right place here: yes or no. */
	fun ask(reads: String) {
		val box = guess ?: return
		marking = true
		val marks = BoxOutline(context, box)
		val (panel, at) = panelPlace(context, game.screen, box, listOf(box), guessedFrom) { small, _ ->
			Panel(context, R.string.moved_title, small).apply {
				say(context.getString(R.string.moved_reads, reads))
				button(context.getString(R.string.moved_fits), Weight.MAIN) {
					asked.forEach(layer::remove)
					keep(box, guessedFrom)
					unmark()
				}
				button(context.getString(R.string.moved_adjust), Weight.OUTLINED) {
					asked.forEach(layer::remove)
					marking = false
					mark(box)
				}
			}.ready()
		}
		asked = listOf(marks, panel)
		layer.show(marks, game.screen, touches = false)
		layer.show(panel, at)
	}
}
