package dev.masshiro.yomu

import android.content.Context
import android.content.SharedPreferences
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Name
import dev.masshiro.yomu.core.OwnPlace
import dev.masshiro.yomu.core.Side
import dev.masshiro.yomu.core.Story
import dev.masshiro.yomu.core.TabPlace
import dev.masshiro.yomu.core.YomuAddress
import dev.masshiro.yomu.core.YomuClient
import dev.masshiro.yomu.core.namesOf

/** What the owner chose, kept on the phone. A game is its package name. */
class Settings(context: Context) {
	private val store: SharedPreferences = context.getSharedPreferences("yomu", Context.MODE_PRIVATE)

	/** The games yomu reads. Nothing else is ever pictured. */
	var games: Set<String>
		get() = store.getStringSet("games", null).orEmpty().toSet()
		set(value) {
			store.edit().putStringSet("games", value).apply()
		}

	/** The player closed yomu: it does nothing in any game until its own app is opened. */
	var closed: Boolean
		get() = store.getBoolean("closed", false)
		set(value) {
			store.edit().putBoolean("closed", value).apply()
		}

	/** The owner's yomu, where meanings come from. */
	var address: String?
		get() = store.getString("address", null)
		set(value) {
			store.edit().putString("address", value).apply()
		}

	/** What lets this phone in there. Sealed on the phone, and never shown again. */
	var token: String?
		get() = store.getString("token", null)?.let(Secret::open)
		set(value) {
			store.edit().putString("token", value?.let(Secret::seal)).apply()
		}

	/** Null until both are given. Reads the keystore: not on the main thread. */
	fun yomu(): YomuClient? {
		val at = address?.let(YomuAddress::parse) as? YomuAddress.Parsed.Ok ?: return null
		return token?.let { YomuClient(at.address, it) }
	}

	/** Which story this game is; null until the player says. */
	fun story(game: String): Story? =
		store.getString("story $game", null)?.split('\t', limit = 2)?.let { (slug, title) -> Story(slug, title) }

	/** By way of [Outbox.choose], which also moves the lines that waited for it. */
	fun choose(game: String, story: Story) {
		store.edit().putString("story $game", "${story.slug}\t${story.title}").apply()
	}

	/** The story's characters, as yomu last said. */
	fun names(story: Story): List<Name> = store.getString("names ${story.slug}", null)?.let(::namesOf).orEmpty()

	fun keepNames(story: Story, said: String) {
		store.edit().putString("names ${story.slug}", said).apply()
	}

	/** Keeps each new reading and its picture on the phone, to look into a misread. Off unless asked for. */
	var keepsReadings: Boolean
		get() = store.getBoolean("keeps-readings", false)
		set(value) {
			store.edit().putBoolean("keeps-readings", value).apply()
		}

	/** Where the text stands in a game, on a screen of this size: folded, open and turned differ. */
	fun box(game: Overlay.Game): Box? = numbers("box", game)?.let { (l, t, r, b) -> Box(l, t, r, b) }

	/** [picture] is where the game's own picture is on that screen, to find the same place on another shape. */
	fun mark(game: Overlay.Game, box: Box, picture: Box = game.screen) = keep(
		"box", game, box.left, box.top, box.right, box.bottom, picture.left, picture.top, picture.right, picture.bottom,
	)

	/** A box this game has on some other shape of screen, and where its picture was there. */
	fun elsewhere(game: Overlay.Game): Pair<Box, Box>? = store.all.entries
		.firstOrNull { (key, _) -> key.startsWith("box ${game.name} ") && key != key("box", game) }
		?.let { (_, numbers) -> (numbers as String).split(',').map(String::toInt) }
		?.let { Box(it[0], it[1], it[2], it[3]) to Box(it[4], it[5], it[6], it[7]) }

	/** Where the player put the tab, if they did. */
	fun tab(game: Overlay.Game): TabPlace? =
		numbers("tab", game)?.let { (side, top) -> TabPlace(Side.entries[side], top) }

	fun keepTab(game: Overlay.Game, place: TabPlace) = keep("tab", game, place.side.ordinal, place.top)

	/** Where the player put the panels, if they did. */
	fun ownPlace(game: Overlay.Game): Own? = numbers("panels", game)?.let { (form, width, side, across, fromTop, down) ->
		Own(CardForm.entries[form], width, OwnPlace(Side.entries[side], across, fromTop == 1, down))
	}

	/** Null: where they go by themselves again. */
	fun keepPlace(game: Overlay.Game, own: Own?) {
		if (own == null) return store.edit().remove(key("panels", game)).apply()
		val place = own.place
		keep("panels", game, own.form.ordinal, own.width, place.side.ordinal, place.across, if (place.fromTop) 1 else 0, place.down)
	}

	private operator fun List<Int>.component6() = get(5)

	private fun numbers(what: String, game: Overlay.Game) =
		store.getString(key(what, game), null)?.split(',')?.map(String::toInt)

	private fun keep(what: String, game: Overlay.Game, vararg numbers: Int) {
		store.edit().putString(key(what, game), numbers.joinToString(",")).apply()
	}

	private fun key(what: String, game: Overlay.Game) = "$what ${game.name} ${game.screen.width}x${game.screen.height}"
}
