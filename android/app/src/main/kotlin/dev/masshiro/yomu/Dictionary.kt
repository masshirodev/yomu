package dev.masshiro.yomu

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import dev.masshiro.yomu.core.Answer
import dev.masshiro.yomu.core.Word
import dev.masshiro.yomu.core.answerOf
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Words' meanings: from the phone when yomu gave them before, else from yomu. */
class Dictionary(context: Context, private val settings: Settings) : SQLiteOpenHelper(context, "meanings.db", null, 1) {
	private val main = Handler(Looper.getMainLooper())
	// Several at once: a yomu that isn't there takes seconds to say so, and the next word may be kept.
	private val work = ThreadPoolExecutor(0, 4, 10, TimeUnit.SECONDS, SynchronousQueue(), ThreadPoolExecutor.DiscardPolicy())

	override fun onCreate(db: SQLiteDatabase) = db.execSQL("CREATE TABLE meanings (word TEXT PRIMARY KEY, answer TEXT NOT NULL) WITHOUT ROWID")

	override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

	/** Answers on the main thread. */
	fun ask(word: Word, then: (Answer) -> Unit) = work.execute {
		val answer = kept(word) ?: fetched(word)
		main.post { then(answer) }
	}

	private fun kept(word: Word): Answer? =
		readableDatabase.rawQuery("SELECT answer FROM meanings WHERE word = ?", arrayOf(word.key)).use { if (it.moveToFirst()) answerOf(it.getString(0)) else null }

	private fun fetched(word: Word): Answer {
		val client = settings.yomu() ?: return Answer.NotConnected
		val (answer, said) = client.define(word)
		// That a word isn't there is not kept: yomu's dictionary gets new ones.
		if (answer is Answer.Found) {
			writableDatabase.replace("meanings", null, ContentValues().apply {
				put("word", word.key)
				put("answer", said)
			})
		}
		return answer
	}

	override fun close() {
		work.shutdown()
		super.close()
	}

	/** All that yomu is asked with. */
	private val Word.key get() = "$lemma\t$surface\t${reading.orEmpty()}"
}
