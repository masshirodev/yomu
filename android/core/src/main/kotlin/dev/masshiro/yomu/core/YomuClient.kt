package dev.masshiro.yomu.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URLEncoder

/** Talks to the owner's yomu (doc/PHONE-API.md). Blocks: never on the main thread. */
class YomuClient(
	private val address: YomuAddress,
	private val token: String,
	private val timeoutMs: Int = 5_000,
) {
	enum class Status {
		HERE,

		/** yomu is there and didn't accept this token. */
		WRONG_TOKEN,

		/** yomu is there with no phone token set on its side. */
		PHONE_NOT_SET_UP,

		/** Something answered, and it isn't yomu's phone API: a sign-in page, another service. */
		NOT_YOMU,

		UNREACHABLE,
	}

	private class Said(val code: Int, val contentType: String?, val body: String)

	fun status(): Status = ask("/api/phone")?.let { statusOf(it.code, it.contentType) } ?: Status.UNREACHABLE

	/** A word's meaning, and the answer as it came, to be kept. */
	fun define(word: Word): Pair<Answer, String?> {
		val reading = word.reading?.let { "&reading=${it.encoded()}" } ?: ""
		val said = ask("/api/phone/define?lemma=${word.lemma.encoded()}&surface=${word.surface.encoded()}$reading")
			?: return Answer.NoAnswer to null
		return when (statusOf(said.code, said.contentType)) {
			Status.HERE -> when (val answer = answerOf(said.body)) {
				null -> Answer.NoAnswer to null
				else -> answer to said.body
			}
			Status.WRONG_TOKEN -> Answer.NotConnected to null
			else -> Answer.NoAnswer to null
		}
	}

	/** Null when nothing answered. */
	private fun ask(path: String): Said? =
		try {
			val connection = address.at(path).toURL().openConnection() as HttpURLConnection
			try {
				connection.connectTimeout = timeoutMs
				connection.readTimeout = timeoutMs
				// A redirect is a sign-in page. Followed, it would answer 200.
				connection.instanceFollowRedirects = false
				connection.setRequestProperty("Authorization", "Bearer $token")
				val code = connection.responseCode
				Said(code, connection.contentType, if (code == 200) connection.inputStream.use { it.reader().readText() } else "")
			} finally {
				connection.disconnect()
			}
		} catch (_: IOException) {
			null
		}

	private fun String.encoded() = URLEncoder.encode(this, "UTF-8")

	private fun statusOf(code: Int, contentType: String?): Status =
		when {
			contentType?.startsWith("application/json") != true -> Status.NOT_YOMU
			code == 200 -> Status.HERE
			code == 401 -> Status.WRONG_TOKEN
			code == 503 -> Status.PHONE_NOT_SET_UP
			else -> Status.NOT_YOMU
		}
}
