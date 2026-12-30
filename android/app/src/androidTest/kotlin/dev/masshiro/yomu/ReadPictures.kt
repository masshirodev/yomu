package dev.masshiro.yomu

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Says what the reader makes of pictures that can't be in the repository, a
 * game's own. scripts/android-emulator.sh puts them there and prints this.
 */
class ReadPictures {
	@Test
	fun read() {
		val pictures = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "pictures")
			.listFiles().orEmpty().sorted()
		assumeTrue("no pictures to read", pictures.isNotEmpty())
		Ocr().use { ocr ->
			for (file in pictures) {
				Log.i("yomu-read", "== ${file.name}")
				for (row in ocr.read(BitmapFactory.decodeFile(file.path)).rows)
					Log.i("yomu-read", row.joinToString(" ") { "${it.text}[${it.at.left},${it.at.top} ${it.at.width}x${it.at.height}]" })
			}
		}
	}
}
