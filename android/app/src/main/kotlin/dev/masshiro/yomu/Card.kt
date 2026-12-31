package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LocaleSpan
import android.text.style.TypefaceSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.masshiro.yomu.core.Answer
import dev.masshiro.yomu.core.Entry
import dev.masshiro.yomu.core.Sense
import dev.masshiro.yomu.core.Word
import java.util.Locale

/** What is pressed on a word's card. */
interface CardHears {
	fun step(by: Int)
	fun allMeanings()
	fun askAgain()
	fun closeCard()
}

/**
 * How a card is laid out. In [ROOM] and [SIDE] it lies in empty space, wide or
 * narrow; as a [STRIP] it lies over the game and is as low as it can be.
 */
enum class CardForm { ROOM, SIDE, STRIP }

/** The word that was tapped. Its height is the same for every word, so what is pressed stays in place. */
@SuppressLint("ViewConstructor")
class Card(
	context: Context,
	private val form: CardForm,
	private val hears: CardHears,
	/** The line the word is in, when the game is past it. */
	earlier: String?,
	/** Moves the card when it is dragged by anything but its small bar. */
	private val grab: Grab?,
) : LinearLayout(context) {
	private val title = line(if (form == CardForm.STRIP) 19f else 22f, Ink.TEXT)
	private val meaning = line(15f, Ink.TEXT)
	private val before = icon(context, R.drawable.before, R.string.card_before) { hears.step(-1) }
	private val after = icon(context, R.drawable.after, R.string.card_after) { hears.step(1) }
	private val again = Panel.button(context, context.getString(R.string.card_again), Weight.PLAIN, hears::askAgain)
	private val all = Panel.button(context, context.getString(R.string.card_all), Weight.PLAIN, hears::allMeanings)
	private val said = LinearLayout(context).apply {
		orientation = VERTICAL
		gravity = Gravity.CENTER_VERTICAL
		addView(title)
		addView(meaning)
	}

	init {
		orientation = VERTICAL
		background = PanelBack(context)
		accessibilityPaneTitle = context.getString(R.string.card_title)
		// A tap between the buttons is not for what lies behind.
		isClickable = true
		importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
		val lines = context.dp(PanelBack.LINES)
		setPadding(lines.toInt(), lines.toInt(), lines.toInt(), lines.toInt())
		if (earlier != null) {
			addView(line(13f, Ink.SECOND).apply {
				maxLines = if (form == CardForm.SIDE) 3 else 1
				text = SpannableStringBuilder(context.getString(R.string.card_earlier)).append("  ").apply { add(earlier, LocaleSpan(Locale.JAPANESE), ForegroundColorSpan(Ink.TEXT)) }
				setPadding(context.dp(14), context.dp(12), context.dp(14), context.dp(7))
			}, wide())
			rule()
		}
		if (form == CardForm.SIDE) {
			title.setLines(4)
			said.setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(8))
			addView(said, filling())
			rule()
			addView(row(before, after), wide())
			rule()
			addView(Flow(context, 0).apply {
				addView(all)
				addView(again)
				addView(close())
			}, wide())
		} else {
			title.setLines(1)
			said.setPadding(context.dp(4), context.dp(6), context.dp(4), context.dp(6))
			addView(LinearLayout(context).apply {
				gravity = Gravity.CENTER_VERTICAL
				minimumHeight = context.dp(if (form == CardForm.STRIP) 58 else 80)
				addView(before)
				addView(said, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
				if (form == CardForm.STRIP) addView(again)
				addView(after)
			}, filling())
			if (form == CardForm.ROOM) {
				rule()
				addView(LinearLayout(context).apply {
					addView(all)
					addView(again)
					addView(View(context), LayoutParams(0, 1, 1f))
					addView(close())
				}, wide())
			} else {
				said.setOnClickListener { hears.allMeanings() }
				meaning.compoundDrawablePadding = context.dp(4)
			}
		}
	}

	/** Under 8 dp a press stays with what was pressed; from there on the finger moves the card. */
	override fun onInterceptTouchEvent(event: MotionEvent) = grab?.touch(event) == true

	@SuppressLint("ClickableViewAccessibility")
	override fun onTouchEvent(event: MotionEvent): Boolean {
		grab?.touch(event)
		return true
	}

	/** [answer] is null until it comes. */
	fun say(word: Word, first: Boolean, last: Boolean, answer: Answer?) {
		title.text = titleOf(context, word, if (form == CardForm.SIDE) "\n" else "  ", large = null)
		title.contentDescription = spokenOf(word)
		meaning.text = when (answer) {
			null -> "…"
			is Answer.Found -> answer.short
			Answer.NotInDictionary -> context.getString(R.string.meaning_none)
			Answer.NoAnswer -> context.getString(R.string.meaning_no_answer)
			Answer.NotConnected -> context.getString(R.string.meaning_not_connected)
		}
		val found = answer is Answer.Found
		// A meaning that is cut off has the rest under All meanings. A message has nowhere else to be read.
		meaning.maxLines = if (found) MEANING_LINES.getValue(form) else Int.MAX_VALUE
		meaning.minLines = MEANING_LINES.getValue(form)
		all.visibility = if (found) VISIBLE else GONE
		again.visibility = if (answer == Answer.NoAnswer) VISIBLE else GONE
		if (form == CardForm.STRIP) {
			said.isClickable = found
			said.contentDescription = if (found) TextUtils.concat(spokenOf(word), ". ", meaning.text, ". ", context.getString(R.string.card_all)) else null
			meaning.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (found) R.drawable.more_small else 0, 0)
		}
		before.enable(!first)
		after.enable(!last)
	}

	/** How high it has to be for this word, whatever comes of asking. */
	fun heightFor(word: Word, width: Int): Int =
		listOf(ANY_MEANING, Answer.NotInDictionary, Answer.NoAnswer, Answer.NotConnected).maxOf { answer ->
			say(word, first = false, last = false, answer)
			measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
			measuredHeight
		}

	private fun View.enable(on: Boolean) {
		isEnabled = on
		alpha = if (on) 1f else 0.35f
	}

	/** The strip has no room for a Close button, so a screen reader finds it among its actions. */
	override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
		super.onInitializeAccessibilityNodeInfo(info)
		info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS)
	}

	override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
		if (action != AccessibilityNodeInfo.ACTION_DISMISS) return super.performAccessibilityAction(action, arguments)
		hears.closeCard()
		return true
	}

	private fun close() = Panel.button(context, context.getString(R.string.card_close), Weight.PLAIN, hears::closeCard)

	private fun row(vararg views: View) = LinearLayout(context).apply {
		views.forEach { addView(it, LayoutParams(0, context.dp(48), 1f)) }
	}

	private fun rule() = addView(View(context).apply { background = ColorDrawable(RULE) }, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(1)))

	/** Takes what height is left over: the card is as high as its longest message, and most words need less. */
	private fun filling() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 1f)

	private fun wide() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

	private fun line(size: Float, colour: Int) = TextView(context).apply {
		textSize = size
		setTextColor(colour)
		ellipsize = TextUtils.TruncateAt.END
		includeFontPadding = false
	}

	private companion object {
		val ANY_MEANING = Answer.Found(listOf(Entry(emptyList(), emptyList(), listOf(Sense("", emptyList())))))
		val MEANING_LINES = mapOf(CardForm.ROOM to 1, CardForm.SIDE to 2, CardForm.STRIP to 1)
	}
}

/** All of a word's meanings, in the card's place until it is closed. */
@SuppressLint("ViewConstructor")
class AllMeanings(context: Context, word: Word, found: Answer.Found, close: () -> Unit) : LinearLayout(context) {
	init {
		orientation = VERTICAL
		background = PanelBack(context)
		accessibilityPaneTitle = context.getString(R.string.card_all)
		isClickable = true
		importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
		val side = context.dp(14)
		setPadding(side, context.dp(6), context.dp(6), context.dp(6))
		addView(LinearLayout(context).apply {
			gravity = Gravity.CENTER_VERTICAL
			addView(words(titleOf(context, word, "  ", large = 19)).apply { contentDescription = spokenOf(word) }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
			addView(icon(context, R.drawable.close, R.string.card_close, close))
		}, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
		val list = LinearLayout(context).apply {
			orientation = VERTICAL
			setPadding(0, 0, context.dp(8), context.dp(6))
		}
		val entries = found.entries.take(ENTRIES)
		for (entry in entries) {
			// Two words written the same are told apart by how each is written and read.
			if (entries.size > 1) {
				list.addView(words(japanese((entry.written.take(3) + entry.read.take(2)).joinToString("、"))).apply {
					setTextColor(Ink.SECOND)
					setPadding(0, context.dp(8), 0, 0)
				})
			}
			entry.senses.forEachIndexed { at, sense ->
				list.addView(words(SpannableStringBuilder("${at + 1}  ${sense.gloss}").apply {
					if (sense.kinds.isNotEmpty()) add("  ${sense.kinds.joinToString(", ")}", ForegroundColorSpan(Ink.SECOND), AbsoluteSizeSpan(13, false).scaled(context))
				}).apply { setPadding(0, context.dp(4), 0, 0) })
			}
		}
		addView(ScrollView(context).apply { addView(list) }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
	}

	private fun words(words: CharSequence) = TextView(context).apply {
		text = words
		textSize = 15f
		setTextColor(Ink.TEXT)
	}

	private companion object {
		/** As many as yomu's reader shows. */
		const val ENTRIES = 3
	}
}

private const val RULE = 0xFF404040.toInt()

/** The word, how it is read, its romaji, and what it comes from. */
private fun titleOf(context: Context, word: Word, between: String, large: Int?) = SpannableStringBuilder().apply {
	fun size(sp: Int) = AbsoluteSizeSpan(sp, false).scaled(context)
	if (large == null) add(word.surface, LocaleSpan(Locale.JAPANESE)) else add(word.surface, LocaleSpan(Locale.JAPANESE), size(large))
	val second = { ForegroundColorSpan(Ink.SECOND) }
	word.reading?.takeIf { it != word.surface }?.let {
		append(between)
		add(it, LocaleSpan(Locale.JAPANESE), size(15), second())
	}
	word.romaji?.let {
		append(between)
		add(it, TypefaceSpan(Typeface.MONOSPACE), size(13), second())
	}
	if (word.lemma != word.surface) {
		append(between)
		add(context.getString(R.string.card_from) + " ", size(13), second())
		add(word.lemma, LocaleSpan(Locale.JAPANESE), size(15))
	}
}

/** What a screen reader says of a word: the word, then its reading. */
fun spokenOf(word: Word): CharSequence =
	japanese(listOfNotNull(word.surface, word.reading?.takeIf { it != word.surface }).joinToString("、"))

private fun japanese(text: String) = SpannableStringBuilder().apply { add(text, LocaleSpan(Locale.JAPANESE)) }

private fun SpannableStringBuilder.add(text: String, vararg spans: Any) {
	val from = length
	append(text)
	spans.forEach { setSpan(it, from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
}

/** The span takes real pixels or dp, never sp: the phone's text size is put in here. */
private fun AbsoluteSizeSpan.scaled(context: Context) = AbsoluteSizeSpan(
	android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, size.toFloat(), context.resources.displayMetrics).toInt(),
)

fun icon(context: Context, picture: Int, label: Int, then: () -> Unit) = ImageButton(context, null, 0).apply {
	setImageResource(picture)
	scaleType = android.widget.ImageView.ScaleType.CENTER
	contentDescription = context.getString(label)
	minimumWidth = context.dp(48)
	minimumHeight = context.dp(48)
	isClickable = true
	isFocusable = true
	background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x40808080), null, ColorDrawable(-1))
	setOnClickListener { then() }
}
