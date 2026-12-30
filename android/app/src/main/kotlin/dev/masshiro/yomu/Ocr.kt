package dev.masshiro.yomu

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import dev.masshiro.yomu.core.Box
import dev.masshiro.yomu.core.Glyph
import dev.masshiro.yomu.core.Reading
import java.io.Closeable

/** ML Kit's Japanese reader, which runs on the phone. Blocks: never on the main thread. */
class Ocr : Closeable {
	private val reader = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())

	/** Places are in the picture's own pixels. */
	fun read(picture: Bitmap): Reading {
		val found = Tasks.await(reader.process(InputImage.fromBitmap(picture, 0)))
		return Reading.of(
			found.textBlocks.flatMap { it.lines }.map { line ->
				line.elements.flatMap { it.symbols }.mapNotNull { symbol ->
					symbol.boundingBox?.let { Glyph(symbol.text, Box(it.left, it.top, it.right, it.bottom)) }
				}
			},
		)
	}

	override fun close() = reader.close()
}
