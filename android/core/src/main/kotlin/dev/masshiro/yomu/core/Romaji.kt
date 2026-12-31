package dev.masshiro.yomu.core

/** Katakana to hiragana; everything else stays, ー too. */
fun toHiragana(text: String) = String(CharArray(text.length) { if (text[it] in 'ァ'..'ヶ') text[it] - 0x60 else text[it] })

/**
 * Kana as Hepburn romaji, by kotoba's rules (its romaji.ts says why each is so):
 * ん is always n, ー repeats the vowel, and what isn't kana stays as it is.
 */
fun toRomaji(kana: String): String {
	val text = toHiragana(kana)
	val out = StringBuilder()
	var at = 0
	while (at < text.length) {
		val pair = PAIRS[text.substring(at, minOf(at + 2, text.length))]
		if (pair != null) {
			out.append(pair)
			at += 2
			continue
		}
		val next = PAIRS[text.substring(at + 1, minOf(at + 3, text.length))] ?: text.getOrNull(at + 1)?.let(SINGLES::get) ?: ""
		out.append(
			when (val letter = text[at]) {
				// Nothing follows it at the end of a stutter, so there is nothing to double.
				'っ' -> if (next.startsWith("ch")) "t" else next.take(1)
				'ん' -> if (next.isNotEmpty() && next[0] in "aiueoy") "n'" else "n"
				'ー' -> out.lastOrNull()?.takeIf { it in "aiueo" }?.toString() ?: ""
				else -> SINGLES[letter] ?: letter.toString()
			},
		)
		at++
	}
	return out.toString()
}

private val PAIRS = table(
	"きゃ kya きゅ kyu きょ kyo しゃ sha しゅ shu しょ sho ちゃ cha ちゅ chu ちょ cho にゃ nya にゅ nyu にょ nyo " +
		"ひゃ hya ひゅ hyu ひょ hyo みゃ mya みゅ myu みょ myo りゃ rya りゅ ryu りょ ryo ぎゃ gya ぎゅ gyu ぎょ gyo " +
		"じゃ ja じゅ ju じょ jo ぢゃ ja ぢゅ ju ぢょ jo びゃ bya びゅ byu びょ byo ぴゃ pya ぴゅ pyu ぴょ pyo " +
		"ふぁ fa ふぃ fi ふぇ fe ふぉ fo うぃ wi うぇ we うぉ wo つぁ tsa つぃ tsi つぇ tse つぉ tso " +
		"てぃ ti でぃ di とぅ tu どぅ du しぇ she じぇ je ちぇ che ゔぁ va ゔぃ vi ゔぇ ve ゔぉ vo",
)

private val SINGLES = table(
	"あ a い i う u え e お o か ka き ki く ku け ke こ ko さ sa し shi す su せ se そ so " +
		"た ta ち chi つ tsu て te と to な na に ni ぬ nu ね ne の no は ha ひ hi ふ fu へ he ほ ho " +
		"ま ma み mi む mu め me も mo や ya ゆ yu よ yo ら ra り ri る ru れ re ろ ro わ wa ゐ i ゑ e を o " +
		"が ga ぎ gi ぐ gu げ ge ご go ざ za じ ji ず zu ぜ ze ぞ zo だ da ぢ ji づ zu で de ど do " +
		"ば ba び bi ぶ bu べ be ぼ bo ぱ pa ぴ pi ぷ pu ぺ pe ぽ po ゔ vu ぁ a ぃ i ぅ u ぇ e ぉ o ゃ ya ゅ yu ょ yo",
).mapKeys { it.key.single() }

private fun table(pairs: String) = pairs.split(' ').chunked(2).associate { (kana, romaji) -> kana to romaji }
