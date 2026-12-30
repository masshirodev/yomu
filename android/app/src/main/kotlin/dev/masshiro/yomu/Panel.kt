package dev.masshiro.yomu

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** Lays its children in a row and starts a new one when it is full: a folded phone is narrow. */
@SuppressLint("ViewConstructor")
class Flow(context: Context, private val gap: Int) : ViewGroup(context) {
	override fun onMeasure(widthSpec: Int, heightSpec: Int) {
		val most = if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(widthSpec)
		measureChildren(MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED)
		val (width, height) = place(most) { _, _, _ -> }
		setMeasuredDimension(resolveSize(width, widthSpec), height)
	}

	override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
		place(right - left) { child, x, y -> child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight) }
	}

	private fun place(most: Int, put: (View, Int, Int) -> Unit): Pair<Int, Int> {
		var x = 0
		var y = 0
		var row = 0
		var widest = 0
		for (child in (0 until childCount).map(::getChildAt)) {
			if (x > 0 && x + child.measuredWidth > most) {
				x = 0
				y += row + gap
				row = 0
			}
			put(child, x, y)
			widest = maxOf(widest, x + child.measuredWidth)
			x += child.measuredWidth + gap
			row = maxOf(row, child.measuredHeight)
		}
		return widest to y + row
	}
}

enum class Weight { MAIN, OUTLINED, PLAIN, CHOSEN }

/** One dark panel with words and buttons. [small] puts all of it in one row where there is width for it. */
@SuppressLint("ViewConstructor")
class Panel(context: Context, title: Int, private val small: Boolean) : LinearLayout(context) {
	private val row = Flow(context, context.dp(8))
	private val heading = words(context.getString(title), if (small) 15f else 20f, Ink.TEXT).apply { isAccessibilityHeading = true }

	init {
		orientation = VERTICAL
		background = PanelBack(context)
		accessibilityPaneTitle = context.getString(title)
		// A tap between the buttons is not for what lies behind.
		isClickable = true
		importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
		val side = context.dp(if (small) 10 else 18)
		val end = context.dp(if (small) 8 else 16)
		setPadding(side, end, side, end)
	}

	fun say(words: CharSequence, japanese: Boolean = false) = words(words, if (japanese) 20f else 15f, if (japanese) Ink.TEXT else Ink.SECOND)
		.apply {
			if (japanese) textLocale = Locale.JAPANESE
			setPadding(0, context.dp(6), 0, 0)
			this@Panel.addView(this, own())
		}

	fun button(label: CharSequence, weight: Weight, then: () -> Unit) = button(context, label, weight, then).also(row::addView)

	/** A row of its own above the buttons. */
	fun add(view: View) = addView(view, spaced())

	/** Call when all is in. A small panel with nothing but buttons has its title beside them. */
	fun ready() = apply {
		if (small && childCount == 0) {
			heading.setPadding(context.dp(6), context.dp(14), context.dp(6), 0)
			row.addView(heading, 0)
			addView(row, own())
		} else {
			addView(heading, 0, own())
			addView(row, spaced())
		}
	}

	/** As wide as itself, or the panel wouldn't grow to hold it. */
	private fun own() = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

	private fun spaced() = own().apply { topMargin = context.dp(if (small) 6 else 14) }

	private fun words(words: CharSequence, size: Float, colour: Int) = TextView(context).apply {
		text = words
		textSize = size
		setTextColor(colour)
	}

	companion object {
		fun button(context: Context, label: CharSequence, weight: Weight, then: () -> Unit) = Button(context, null, 0).apply {
			text = label
			isAllCaps = false
			textSize = 15f
			gravity = android.view.Gravity.CENTER
			minHeight = context.dp(48)
			minWidth = context.dp(48)
			val side = context.dp(if (weight == Weight.MAIN) 24 else 12)
			setPadding(side, 0, side, 0)
			isClickable = true
			isFocusable = true
			dress(weight)
			setOnClickListener { then() }
		}

		fun Button.dress(weight: Weight) {
			setTextColor(
				when (weight) {
					Weight.MAIN -> Ink.ON_SKY
					Weight.CHOSEN -> Ink.BACK
					else -> Ink.TEXT
				},
			)
			val shape = GradientDrawable().apply {
				cornerRadius = context.dp(8f)
				setColor(
					when (weight) {
						Weight.MAIN -> Ink.SKY
						Weight.CHOSEN -> Ink.CHOSEN
						else -> Ink.BACK
					},
				)
				if (weight == Weight.OUTLINED) setStroke(context.dp(1), Ink.OUTLINE)
			}
			background = RippleDrawable(ColorStateList.valueOf(0x40808080), shape, null)
		}
	}
}
