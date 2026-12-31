package dev.masshiro.yomu

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import dev.masshiro.yomu.core.Splitter
import dev.masshiro.yomu.core.Story
import dev.masshiro.yomu.core.storyFor
import java.util.UUID
import kotlin.concurrent.thread

/** Which of yomu's stories a game is, so that one read here and on the computer is one. */
class StoryActivity : Activity() {
	private val settings by lazy { Settings(this) }
	private val game by lazy { requireNotNull(intent.getStringExtra(GAME)) }
	private var known: List<Story> = emptyList()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.story)
		findViewById<TextView>(R.id.story_which).text = getString(R.string.story_which, labelOf(this, game))
		findViewById<View>(R.id.story_start).setOnClickListener { start() }
		list(listOfNotNull(settings.story(game)))
		val says = findViewById<TextView>(R.id.story_says)
		says.setText(R.string.story_asking)
		thread {
			val yomu = settings.yomu()
			val stories = yomu?.stories()
			runOnUiThread {
				if (stories != null) list((stories + known).distinctBy { it.slug })
				says.setText(
					when {
						yomu == null -> R.string.story_not_connected
						stories == null -> R.string.story_no_answer
						stories.isEmpty() -> R.string.story_none
						else -> R.string.story_pick
					},
				)
			}
		}
	}

	private fun list(stories: List<Story>) {
		known = stories
		val now = settings.story(game)
		val rows = findViewById<LinearLayout>(R.id.story_list)
		rows.removeAllViews()
		for (story in stories) rows.addView(RadioButton(this).apply {
			text = story.title
			minHeight = dp(48)
			isChecked = story.slug == now?.slug
			setOnClickListener { choose(story) }
		}, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
	}

	private fun start() {
		val field = findViewById<EditText>(R.id.story_title)
		val title = field.text.toString().trim()
		if (title.isEmpty()) {
			field.error = getString(R.string.story_no_title)
			field.requestFocus()
			return
		}
		findViewById<View>(R.id.story_start).isEnabled = false
		val known = known
		thread {
			val story = storyFor(title, known, Splitter().split(title), UUID.randomUUID().toString().take(6))
			runOnUiThread { choose(story) }
		}
	}

	private fun choose(story: Story) {
		Outbox.of(this).choose(game, story)
		finish()
	}

	companion object {
		private const val GAME = "game"

		fun of(context: Context, game: String): Intent = Intent(context, StoryActivity::class.java).putExtra(GAME, game)

		/** What the phone calls this app; its package name when it is gone. */
		fun labelOf(context: Context, game: String): String = try {
			context.packageManager.run { getApplicationLabel(getApplicationInfo(game, 0)).toString() }
		} catch (_: android.content.pm.PackageManager.NameNotFoundException) {
			game
		}
	}
}
