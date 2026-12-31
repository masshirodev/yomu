package dev.masshiro.yomu.core

import org.json.JSONException
import org.json.JSONObject

/** One of yomu's works (doc/WORKS.md): what a game's lines, words and names belong to. */
data class Story(val slug: String, val title: String)

/** A character's name; its reading, in hiragana, is null until the owner gives it one. */
data class Name(val surface: String, val reading: String?)

/** The stories yomu says it has; null when that isn't what it said. */
fun storiesOf(json: String): List<Story>? = each(json, "works") { Story(it.getString("slug"), it.getString("title")) }

fun namesOf(json: String): List<Name>? = each(json, "names") { name ->
	Name(name.getString("surface"), if (name.isNull("reading")) null else name.getString("reading").takeIf { it.isNotBlank() })
}?.filter { it.surface.isNotEmpty() }

private fun <T> each(json: String, name: String, read: (JSONObject) -> T): List<T>? =
	try {
		JSONObject(json).getJSONArray(name).let { all -> (0 until all.length()).map { read(all.getJSONObject(it)) } }
	} catch (_: JSONException) {
		null
	}

/**
 * The story a typed title means: one yomu has already, or a new one. yomu's own
 * names for stories hold only a to z, digits and dashes, so a Japanese title is
 * spelled out, and [spare] tells apart two titles that come out the same.
 */
fun storyFor(title: String, known: List<Story>, words: List<Word>, spare: String): Story {
	val clean = title.trim()
	known.find { it.title.equals(clean, ignoreCase = true) }?.let { return it }
	val spelled = words.joinToString("-") { it.romaji ?: it.surface }.lowercase()
		.replace(Regex("[^a-z0-9]+"), "-").trim('-').take(LONGEST).trim('-')
	val slug = spelled.ifEmpty { "story-$spare" }
	return Story(if (known.any { it.slug == slug }) "$slug-$spare" else slug, clean)
}

private const val LONGEST = 48

/**
 * Puts the characters' names back together: the dictionary doesn't have them and
 * takes them apart. The longest name wins, and only where it ends on a word's
 * edge. The rules are kotoba's `applyNames`; `tests/fixtures/names.tsv` holds
 * both to one answer.
 */
fun List<Word>.withNames(names: List<Name>): List<Word> {
	val longest = names.sortedByDescending { it.surface.length }
	val out = ArrayList<Word>()
	var at = 0
	while (at < size) {
		val found = longest.firstNotNullOfOrNull { name -> spanOf(name.surface, at)?.let { name to it } }
		if (found == null) {
			out += this[at++]
			continue
		}
		val (name, span) = found
		out += Word(name.surface, name.surface, name.reading, "名詞", true)
		at += span
	}
	return out
}

/** How many words from [at] spell exactly this name; null when they don't. */
private fun List<Word>.spanOf(name: String, at: Int): Int? {
	var spelled = 0
	for (next in at until size) {
		val surface = this[next].surface
		if (!name.startsWith(surface, spelled)) return null
		spelled += surface.length
		if (spelled == name.length) return next - at + 1
	}
	return null
}
