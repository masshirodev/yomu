package dev.masshiro.yomu

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.text.Collator
import kotlin.concurrent.thread

/** The app's own screen: the owner's yomu, and which games to read. Reading happens over the game, not here. */
class MainActivity : Activity() {
	private class App(val name: String, val label: String) {
		override fun toString() = label
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.main)
		val list = findViewById<ListView>(R.id.games)
		val head = View.inflate(this, R.layout.games_head, null)
		head.findViewById<View>(R.id.open_settings).setOnClickListener { startActivity(Intent(ACTION_ACCESSIBILITY_SETTINGS)) }
		list.addHeaderView(head, null, false)
		Connecting(this, head)
	}

	override fun onResume() {
		super.onResume()
		findViewById<View>(R.id.service_off).visibility = if (reads()) View.GONE else View.VISIBLE
		val settings = Settings(this)
		// Opening the app is how a closed yomu is started again.
		settings.closed = false
		val list = findViewById<ListView>(R.id.games)
		// The chosen ones first; a chosen game can also be left from its own menu, so this is read anew each time.
		val chosen = settings.games
		val apps = apps().sortedByDescending { it.name in chosen }
		list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_multiple_choice, apps)
		apps.forEachIndexed { at, app -> list.setItemChecked(at + list.headerViewsCount, app.name in chosen) }
		list.setOnItemClickListener { _, _, at, _ ->
			val app = apps[at - list.headerViewsCount]
			if (list.isItemChecked(at)) settings.games += app.name else settings.games -= app.name
			stories(settings)
		}
		stories(settings)
		waiting()
	}

	/** A button for each chosen game: which story it is, or that it has none yet. */
	private fun stories(settings: Settings) {
		val games = settings.games.map { App(it, StoryActivity.labelOf(this, it)) }.sortedBy { it.label }
		findViewById<View>(R.id.stories_part).visibility = if (games.isEmpty()) View.GONE else View.VISIBLE
		val rows = findViewById<LinearLayout>(R.id.stories)
		rows.removeAllViews()
		for (game in games) rows.addView(Button(this).apply {
			isAllCaps = false
			minHeight = dp(48)
			text = settings.story(game.name)?.let { getString(R.string.stories_one, game.label, it.title) } ?: getString(R.string.stories_choose, game.label)
			setOnClickListener { startActivity(StoryActivity.of(this@MainActivity, game.name)) }
		})
	}

	private fun waiting() = thread {
		val lines = Outbox.of(this).waiting()
		runOnUiThread {
			findViewById<TextView>(R.id.yomu_waiting).apply {
				visibility = if (lines == 0) View.GONE else View.VISIBLE
				text = resources.getQuantityString(R.plurals.yomu_waiting, lines, lines)
			}
		}
	}

	private fun apps(): List<App> =
		packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
			.map { App(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
			.filter { it.name != packageName }
			.distinctBy { it.name }
			.sortedWith(compareBy(Collator.getInstance()) { it.label })

	private fun reads() = getSystemService(AccessibilityManager::class.java)
		.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
		.any { it.resolveInfo.serviceInfo.packageName == packageName }
}
