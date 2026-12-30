package dev.masshiro.yomu.core

import dev.masshiro.yomu.core.YomuAddress.Parsed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class YomuAddressTest {
	private fun ok(typed: String) = assertIs<Parsed.Ok>(YomuAddress.parse(typed), typed).address.toString()

	@Test
	fun `keeps a private address as it was typed`() {
		assertEquals("http://100.64.0.1:42139", ok("http://100.64.0.1:42139"))
		assertEquals("http://100.127.255.1:42139", ok("  100.127.255.1:42139/  "))
		assertEquals("http://192.168.0.4", ok("192.168.0.4"))
		assertEquals("http://10.0.0.4", ok("10.0.0.4"))
		assertEquals("http://172.16.0.4", ok("172.16.0.4"))
		assertEquals("http://127.0.0.1:1", ok("127.0.0.1:1"))
		assertEquals("http://localhost:42139", ok("LOCALHOST:42139"))
		assertEquals("https://box.tail1234.ts.net", ok("https://box.tail1234.ts.net"))
	}

	@Test
	fun `a public address gets https, and is refused when http was asked for`() {
		assertEquals("https://yomu.example.com", ok("yomu.example.com"))
		assertEquals("https://yomu.example.com", ok("https://yomu.example.com/reader?x=1"))
		for (open in listOf("yomu.example.com", "100.63.0.1", "100.128.0.1", "172.15.0.1", "172.32.0.1", "192.169.0.1", "8.8.8.8"))
			assertEquals(Parsed.NeedsHttps, YomuAddress.parse("http://$open"), open)
	}

	@Test
	fun `a name that only looks private is not`() {
		assertEquals(Parsed.NeedsHttps, YomuAddress.parse("http://192.168.0.4.example.com"))
		assertEquals(Parsed.NeedsHttps, YomuAddress.parse("http://evilts.net"))
	}

	@Test
	fun `refuses what a request can't be sent to`() {
		for (typed in listOf("", "   ", "two words", "ftp://100.64.0.1", "http://", "http://user:pass@100.64.0.1", "1.2.3"))
			assertEquals(Parsed.NotAnAddress, YomuAddress.parse(typed), typed)
	}

	@Test
	fun `builds a path on it`() {
		val address = assertIs<Parsed.Ok>(YomuAddress.parse("100.64.0.1:42139")).address
		assertEquals("http://100.64.0.1:42139/api/phone", address.at("/api/phone").toString())
	}
}
