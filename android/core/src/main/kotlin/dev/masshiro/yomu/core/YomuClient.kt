package dev.masshiro.yomu.core

import java.io.IOException
import java.net.HttpURLConnection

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

	fun status(): Status =
		try {
			val connection = address.at("/api/phone").toURL().openConnection() as HttpURLConnection
			try {
				connection.connectTimeout = timeoutMs
				connection.readTimeout = timeoutMs
				// A redirect is a sign-in page. Followed, it would answer 200.
				connection.instanceFollowRedirects = false
				connection.setRequestProperty("Authorization", "Bearer $token")
				statusOf(connection.responseCode, connection.contentType)
			} finally {
				connection.disconnect()
			}
		} catch (_: IOException) {
			Status.UNREACHABLE
		}

	private fun statusOf(code: Int, contentType: String?): Status =
		when {
			contentType?.startsWith("application/json") != true -> Status.NOT_YOMU
			code == 200 -> Status.HERE
			code == 401 -> Status.WRONG_TOKEN
			code == 503 -> Status.PHONE_NOT_SET_UP
			else -> Status.NOT_YOMU
		}
}
