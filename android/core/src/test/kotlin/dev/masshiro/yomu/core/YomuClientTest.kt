package dev.masshiro.yomu.core

import com.sun.net.httpserver.HttpServer
import dev.masshiro.yomu.core.YomuClient.Status
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class YomuClientTest {
	private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { start() }
	private val asked = mutableListOf<String>()

	@AfterTest
	fun stop() = server.stop(0)

	private fun address() =
		assertIs<YomuAddress.Parsed.Ok>(YomuAddress.parse("127.0.0.1:${server.address.port}")).address

	private fun answering(code: Int, type: String? = "application/json", location: String? = null): Status {
		server.createContext("/") { exchange ->
			asked += "${exchange.requestURI} ${exchange.requestHeaders.getFirst("Authorization")}"
			type?.let { exchange.responseHeaders.set("Content-Type", it) }
			location?.let { exchange.responseHeaders.set("Location", it) }
			exchange.sendResponseHeaders(code, -1)
			exchange.close()
		}
		return YomuClient(address(), "secret").status()
	}

	@Test
	fun `asks the phone's path with the token`() {
		assertEquals(Status.HERE, answering(200))
		assertEquals(listOf("/api/phone Bearer secret"), asked)
	}

	@Test
	fun `tells a wrong token from none set on yomu's side`() {
		assertEquals(Status.WRONG_TOKEN, answering(401))
	}

	@Test
	fun `says when yomu has no phone token`() {
		assertEquals(Status.PHONE_NOT_SET_UP, answering(503))
	}

	@Test
	fun `does not follow a sign-in page`() {
		assertEquals(Status.NOT_YOMU, answering(302, "text/html", "/login"))
		assertEquals(1, asked.size)
	}

	@Test
	fun `a page that isn't yomu's is not yomu`() {
		assertEquals(Status.NOT_YOMU, answering(200, "text/html"))
	}

	@Test
	fun `nor is an answer with no type`() {
		assertEquals(Status.NOT_YOMU, answering(200, null))
	}

	@Test
	fun `nor is a yomu from before the phone`() {
		assertEquals(Status.NOT_YOMU, answering(404))
	}

	@Test
	fun `nobody there`() {
		val client = YomuClient(address(), "secret")
		server.stop(0)
		assertEquals(Status.UNREACHABLE, client.status())
	}

	@Test
	fun `a yomu that never answers is given up on`() {
		val done = CountDownLatch(1)
		server.createContext("/") { done.await() }
		assertEquals(Status.UNREACHABLE, YomuClient(address(), "secret", timeoutMs = 200).status())
		done.countDown()
	}

	private fun defining(code: Int, body: String, type: String = "application/json"): Pair<Answer, String?> {
		server.createContext("/") { exchange ->
			asked += "${exchange.requestURI} ${exchange.requestHeaders.getFirst("Authorization")}"
			exchange.responseHeaders.set("Content-Type", type)
			exchange.sendResponseHeaders(code, body.toByteArray().size.toLong())
			exchange.responseBody.use { it.write(body.toByteArray()) }
		}
		return YomuClient(address(), "secret").define(Word("a&b", "約束", "や", "名詞", true))
	}

	@Test
	fun `asks for a word and keeps what came`() {
		val none = """{"entries":[]}"""
		assertEquals(Answer.NotInDictionary to none, defining(200, none))
		assertEquals(listOf("/api/phone/define?lemma=%E7%B4%84%E6%9D%9F&surface=a%26b&reading=%E3%82%84 Bearer secret"), asked)
	}

	@Test
	fun `leaves out a reading there isn't`() {
		defining(200, "{}")
		asked.clear()
		YomuClient(address(), "secret").define(Word("a", "a", null, "名詞", true))
		assertEquals(listOf("/api/phone/define?lemma=a&surface=a Bearer secret"), asked)
	}

	@Test
	fun `tells no answer from not being let in`() {
		assertEquals(Answer.NotConnected to null, defining(401, "{}"))
	}

	@Test
	fun `anything else is no answer`() {
		assertEquals(Answer.NoAnswer to null, defining(503, "{}"))
	}

	@Test
	fun `an answer that isn't yomu's is no answer`() {
		assertEquals(Answer.NoAnswer to null, defining(200, "[]"))
		server.stop(0)
		assertEquals(Answer.NoAnswer to null, YomuClient(address(), "secret").define(Word("a", "a", null, "名詞", true)))
	}
}
