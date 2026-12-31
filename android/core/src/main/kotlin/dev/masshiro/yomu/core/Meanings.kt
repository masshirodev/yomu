package dev.masshiro.yomu.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One dictionary entry, as yomu answers it (doc/PHONE-API.md). */
data class Entry(val written: List<String>, val read: List<String>, val senses: List<Sense>)

data class Sense(val gloss: String, val kinds: List<String>)

/** What came of asking for a word's meaning. */
sealed interface Answer {
	data class Found(val entries: List<Entry>) : Answer {
		/** The few words for the card itself. */
		val short get() = entries.first().senses.first().gloss
	}

	/** yomu looked, and its dictionary doesn't have the word: most names. */
	data object NotInDictionary : Answer

	/** yomu didn't answer; asking again may help. */
	data object NoAnswer : Answer

	/** This phone has no address or token that yomu takes; only setting it up helps. */
	data object NotConnected : Answer
}

/** What yomu's answer says, just come or kept from before; null when it isn't one. */
fun answerOf(json: String): Answer? = entriesOf(json)?.let { if (it.isEmpty()) Answer.NotInDictionary else Answer.Found(it) }

private fun entriesOf(json: String): List<Entry>? =
	try {
		JSONObject(json).getJSONArray("entries").objects().map { entry ->
			Entry(
				entry.getJSONArray("kanji").strings(),
				entry.getJSONArray("kana").strings(),
				entry.getJSONArray("senses").objects().map { sense ->
					Sense(sense.getJSONArray("gloss").strings().joinToString("; "), sense.getJSONArray("pos").strings().mapNotNull(::kindOf).distinct())
				},
			)
		}.filter { it.senses.isNotEmpty() }
	} catch (_: JSONException) {
		null
	}

private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
private fun JSONArray.strings() = (0 until length()).map(::getString)

/** JMdict's short codes in words; null for one that says nothing to a reader. */
private fun kindOf(code: String): String? = when {
	code == "n" -> "noun"
	code == "vs" -> "する verb"
	code.startsWith("v") && code != "vi" && code != "vt" -> "verb"
	code.startsWith("adj-na") -> "な adjective"
	code.startsWith("adj-i") -> "い adjective"
	code.startsWith("adj") -> "before a noun"
	code.startsWith("adv") -> "adverb"
	code.startsWith("aux") -> "helper"
	else -> KINDS[code]
}

private val KINDS = mapOf(
	"prt" to "particle", "pn" to "pronoun", "exp" to "expression", "int" to "exclamation", "conj" to "conjunction",
	"ctr" to "counter", "num" to "number", "cop" to "to be",
	"pref" to "prefix", "n-pref" to "prefix", "suf" to "suffix", "n-suf" to "suffix",
)
