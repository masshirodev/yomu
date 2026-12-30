package dev.masshiro.yomu

import android.content.Context
import android.content.SharedPreferences
import dev.masshiro.yomu.core.Box

/** What the owner chose, kept on the phone. A game is its package name. */
class Settings(context: Context) {
	private val store: SharedPreferences = context.getSharedPreferences("yomu", Context.MODE_PRIVATE)

	/** The games yomu reads. Nothing else is ever pictured. */
	var games: Set<String>
		get() = store.getStringSet("games", null).orEmpty().toSet()
		set(value) {
			store.edit().putStringSet("games", value).apply()
		}

	/** Keeps each new reading and its picture on the phone, to look into a misread. Off unless asked for. */
	var keepsReadings: Boolean
		get() = store.getBoolean("keeps-readings", false)
		set(value) {
			store.edit().putBoolean("keeps-readings", value).apply()
		}

	/** Where the text stands in a game, on a screen of this size: folded, open and turned differ. */
	fun box(game: String, screen: Box): Box? =
		store.getString(key(game, screen), null)?.split(',')?.map(String::toInt)?.let { (l, t, r, b) -> Box(l, t, r, b) }

	fun mark(game: String, screen: Box, box: Box) {
		store.edit().putString(key(game, screen), "${box.left},${box.top},${box.right},${box.bottom}").apply()
	}

	private fun key(game: String, screen: Box) = "box $game ${screen.width}x${screen.height}"
}
