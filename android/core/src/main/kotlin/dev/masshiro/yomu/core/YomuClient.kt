package dev.masshiro.yomu.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URLEncoder
import org.json.JSONException
import org.json.JSONObject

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

	/** Null when yomu didn't say. */
	fun stories(): List<Story>? = said("/api/phone/works")?.let(::storiesOf)

	/** The story's names as yomu gave them, to be kept; [namesOf] reads them. */
	fun names(story: String): String? = said("/api/phone/names?work=${story.encoded()}")?.takeIf { namesOf(it) != null }

	private fun said(path: String): String? = ask(path)?.takeIf { statusOf(it.code, it.contentType) == Status.HERE }?.body

	/** What came of sending something. */
	sealed interface Sent {
		/** yomu has it. [line] is its own number for a line; null when it holds no line for this one. */
		data class Taken(val line: Long?) : Sent

		/** yomu won't ever take this. */
		data object Refused : Sent

		/** Not now: to be sent again. */
		data object NotYet : Sent
	}

	/** Sending the same line again is safe, and gives yomu its later text and reading time. */
	fun send(line: ReadLine, story: Story): Sent = send(
		"/api/phone/lines",
		JSONObject().put("id", line.id).put("text", line.text).put("ts", line.at).put("readMs", line.readMs).put("work", story.slug).put("title", story.title),
	)

	/** [line] is yomu's number for the line the word was in. */
	fun send(lookup: Lookup, line: Long): Sent = send(
		"/api/phone/events",
		JSONObject().put("id", lookup.id).put("type", "lookup").put("lineId", line).put("at", lookup.at)
			.put("payload", JSONObject().put("lemma", lookup.lemma).put("surface", lookup.surface).put("pos", lookup.pos)),
	)

	private fun send(path: String, body: JSONObject): Sent {
		val said = ask(path, "$body") ?: return Sent.NotYet
		if (said.contentType?.startsWith("application/json") != true) return Sent.NotYet
		return when (said.code) {
			200 -> try {
				Sent.Taken(JSONObject(said.body).optJSONArray("lines")?.optJSONObject(0)?.getLong("id"))
			} catch (_: JSONException) {
				Sent.NotYet
			}
			400 -> Sent.Refused
			else -> Sent.NotYet
		}
	}

	/** Null when nothing answered. Sends [body], when there is one. */
	private fun ask(path: String, body: String? = null): Said? =
		try {
			val connection = address.at(path).toURL().openConnection() as HttpURLConnection
			try {
				connection.connectTimeout = timeoutMs
				connection.readTimeout = timeoutMs
				// A redirect is a sign-in page. Followed, it would answer 200.
				connection.instanceFollowRedirects = false
				connection.setRequestProperty("Authorization", "Bearer $token")
				// Or yomu words a refusal as a page.
				connection.setRequestProperty("Accept", "application/json")
				if (body != null) {
					connection.doOutput = true
					connection.setRequestProperty("Content-Type", "application/json")
					connection.outputStream.use { it.write(body.toByteArray()) }
				}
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
