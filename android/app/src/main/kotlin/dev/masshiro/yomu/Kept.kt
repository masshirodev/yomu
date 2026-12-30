package dev.masshiro.yomu

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import dev.masshiro.yomu.core.LineEvent
import dev.masshiro.yomu.core.Look
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/**
 * What was read, kept on the phone with its picture while [Settings.keepsReadings]
 * is on: `Android/data/<app>/files/readings`. It is how a misread is looked
 * into, and it never leaves the phone by itself. Called off the main thread.
 */
class Kept(private val context: Context) {
	private var last: Look? = null

	fun look(game: String, look: Look, part: Bitmap?) {
		if (look == last) return
		last = look
		val name = "${System.currentTimeMillis()}"
		val row = JSONObject().put("at", name).put("game", game)
		if (look is Look.Read) {
			row.put("look", look.reading.text)
			val places = look.reading.glyphs.map { "${it.text} ${it.at.left},${it.at.top},${it.at.right},${it.at.bottom}" }
			row.put("places", JSONArray(places))
		} else {
			row.put("look", "$look")
		}
		write(row)
		if (part == null) return
		try {
			File(folder(), "$name.png").outputStream().use { part.compress(Bitmap.CompressFormat.PNG, 100, it) }
		} catch (e: IOException) {
			Log.w(TAG, "a picture wasn't kept", e)
		}
	}

	fun event(event: LineEvent) {
		val line = when (event) {
			is LineEvent.Appeared -> event.line
			is LineEvent.Grew -> event.line
			is LineEvent.Reread -> event.line
			LineEvent.Gone -> null
		}
		write(JSONObject().put("at", "${System.currentTimeMillis()}").put("event", event.javaClass.simpleName).put("line", line?.text))
	}

	private fun write(row: JSONObject) {
		try {
			File(folder(), "readings.jsonl").appendText("$row\n")
		} catch (e: IOException) {
			Log.w(TAG, "a reading wasn't kept", e)
		}
	}

	private fun folder() = File(context.getExternalFilesDir(null) ?: context.filesDir, "readings").apply { mkdirs() }

	private companion object {
		const val TAG = "yomu"
	}
}
