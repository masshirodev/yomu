package dev.masshiro.yomu.core

import com.atilika.kuromoji.ipadic.Tokenizer

/** One word of a line. The names and the rules are kotoba's `Token`, which yomu's reader uses. */
data class Word(
	val surface: String,
	/** The dictionary form: what yomu counts a word by. */
	val lemma: String,
	/** Hiragana; null for a word the dictionary doesn't have. */
	val reading: String?,
	/** What kind of word, in the dictionary's own Japanese. */
	val pos: String,
	/** Punctuation is never looked up. */
	val lookupable: Boolean,
) {
	val romaji = toRomaji(reading ?: surface).takeIf { it != surface && !it.contains(JAPANESE) }
}

/**
 * Splits a line into words, as yomu does in the browser: a word looked up on the
 * phone has to be the same word there. Both use IPADIC, and
 * `tests/fixtures/words.tsv` holds them to it.
 *
 * Making one reads 30 MB: once, and never on the main thread.
 */
class Splitter {
	private val tokenizer = Tokenizer()

	fun split(line: String): List<Word> {
		var at = 0
		// The Java dictionary takes ― for an unknown noun, which also bends the words
		// beside it; the browser's takes it for punctuation, as both take —.
		return tokenizer.tokenize(line.replace('―', '—')).map { token ->
			val surface = line.substring(at, at + token.surface.length)
			at += surface.length
			// Said of the word as it was given to the dictionary, with the other dash.
			fun own(said: String) = if (said == token.surface) surface else said
			Word(
				surface,
				token.baseForm.takeIf { it != NONE }?.let(::own) ?: surface,
				token.reading.takeIf { it != NONE }?.let { toHiragana(own(it)) },
				token.partOfSpeechLevel1,
				token.partOfSpeechLevel1 != "記号" && surface.contains(JAPANESE),
			)
		}
	}

	private companion object {
		const val NONE = "*"
	}
}

private val JAPANESE = Regex("""[\p{IsHan}\p{IsHiragana}\p{IsKatakana}]""")
