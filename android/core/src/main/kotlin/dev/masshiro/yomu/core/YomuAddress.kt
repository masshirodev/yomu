package dev.masshiro.yomu.core

import java.net.URI
import java.net.URISyntaxException

/** Where the owner's yomu is, checked before anything is sent there. */
class YomuAddress private constructor(private val base: String) {
	fun at(path: String): URI = URI(base + path)

	override fun toString() = base

	sealed interface Parsed {
		data class Ok(val address: YomuAddress) : Parsed

		/** Not something a request can be sent to. */
		data object NotAnAddress : Parsed

		/** `http` to a public address: the token and the text would travel in the open. */
		data object NeedsHttps : Parsed
	}

	companion object {
		private val IPV4 = Regex("""(\d{1,3})\.(\d{1,3})\.\d{1,3}\.\d{1,3}""")

		/** What the owner typed or pasted. Without a scheme, a private address gets `http`. */
		fun parse(typed: String): Parsed {
			val text = typed.trim()
			val uri = uriOf(if ("://" in text) text else "http://$text") ?: return Parsed.NotAnAddress
			val scheme = uri.scheme.lowercase()
			val host = uri.host?.lowercase()
			if (host == null || scheme !in setOf("http", "https") || uri.userInfo != null) return Parsed.NotAnAddress

			val private = isPrivate(host)
			if (scheme == "http" && !private && "://" in text) return Parsed.NeedsHttps

			val safe = if (private) scheme else "https"
			val port = if (uri.port == -1) "" else ":${uri.port}"
			return Parsed.Ok(YomuAddress("$safe://$host$port"))
		}

		private fun uriOf(text: String): URI? =
			try {
				URI(text)
			} catch (_: URISyntaxException) {
				null
			}

		/**
		 * Reached without crossing the open internet: this device, a home network,
		 * or a tailnet, which encrypts what it carries (100.64.0.0/10, *.ts.net).
		 */
		private fun isPrivate(host: String): Boolean {
			if (host == "localhost" || host.endsWith(".ts.net")) return true
			val (a, b) = IPV4.matchEntire(host)?.destructured?.toList()?.map(String::toInt) ?: return false
			return when (a) {
				10, 127 -> true
				100 -> b in 64..127
				172 -> b in 16..31
				192 -> b == 168
				else -> false
			}
		}
	}
}
