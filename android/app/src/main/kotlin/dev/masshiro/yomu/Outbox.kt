package dev.masshiro.yomu

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import android.util.Log
import dev.masshiro.yomu.core.Journal
import dev.masshiro.yomu.core.Lookup
import dev.masshiro.yomu.core.ReadLine
import dev.masshiro.yomu.core.Story
import dev.masshiro.yomu.core.YomuClient
import dev.masshiro.yomu.core.YomuClient.Sent
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * What was read and looked up, on the phone until yomu has it. In a file from the
 * moment it is read, so closing the app loses nothing, and in the order it was
 * read. A game with no story yet keeps its lines here until it has one.
 *
 * One for the whole app: two would send the same lines at once.
 */
class Outbox private constructor(context: Context) : SQLiteOpenHelper(context, "outbox.db", null, 1) {
	private val settings = Settings(context)
	private val writing = Executors.newSingleThreadExecutor()
	private val sending = ScheduledThreadPoolExecutor(1)

	/** Both only on [sending]: no try before this, and how long to wait after the next failure. */
	private var quietUntil = 0L
	private var patience = FIRST_WAIT

	init {
		// What was on the screen when the app was last stopped is over.
		writing.execute { writableDatabase.execSQL("UPDATE lines SET due = 1") }
	}

	override fun onCreate(db: SQLiteDatabase) {
		db.execSQL(
			"""CREATE TABLE lines (
				n INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE, game TEXT NOT NULL, slug TEXT, title TEXT,
				text TEXT NOT NULL, at INTEGER NOT NULL, read_ms INTEGER, due INTEGER NOT NULL)""",
		)
		db.execSQL(
			"""CREATE TABLE lookups (
				id TEXT PRIMARY KEY, line TEXT NOT NULL, lemma TEXT NOT NULL, surface TEXT NOT NULL, pos TEXT NOT NULL,
				at INTEGER NOT NULL) WITHOUT ROWID""",
		)
	}

	override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

	/** Where one game's journal goes. */
	fun of(game: String) = object : Journal.Keeps {
		override fun line(line: ReadLine, due: Boolean) {
			writing.execute {
				keep(game, line, due)
				if (due) send()
			}
		}

		override fun lookup(line: ReadLine, lookup: Lookup) = writing.execute {
			keep(game, line, due = false)
			writableDatabase.execSQL(
				"INSERT INTO lookups (id, line, lemma, surface, pos, at) VALUES (?, ?, ?, ?, ?, ?)",
				arrayOf<Any?>(lookup.id, line.id, lookup.lemma, lookup.surface, lookup.pos, lookup.at),
			)
		}
	}

	private fun keep(game: String, line: ReadLine, due: Boolean) {
		val story = settings.story(game)
		writableDatabase.execSQL(
			"""INSERT INTO lines (id, game, slug, title, text, at, read_ms, due) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
				ON CONFLICT (id) DO UPDATE SET text = excluded.text, read_ms = excluded.read_ms, due = excluded.due""",
			arrayOf<Any?>(line.id, game, story?.slug, story?.title, line.text, line.at, line.readMs, if (due) 1 else 0),
		)
	}

	/** The game's story from now on; lines that were waiting for one go to it. */
	fun choose(game: String, story: Story) {
		settings.choose(game, story)
		askNames(story)
		writing.execute {
			writableDatabase.execSQL("UPDATE lines SET slug = ?, title = ? WHERE game = ? AND slug IS NULL", arrayOf<Any?>(story.slug, story.title, game))
			send(now = true)
		}
	}

	/** How many lines yomu doesn't have yet. Reads the file: not on the main thread. */
	fun waiting(): Int = readableDatabase.rawQuery("SELECT count(*) FROM lines WHERE due = 1", null).use {
		it.moveToFirst()
		it.getInt(0)
	}

	/** Sends what is due. [now]: also if yomu was just out of reach. */
	fun send(now: Boolean = false) = sending.execute { trySending(now) }

	private fun trySending(now: Boolean) {
		if (now) quietUntil = 0
		if (SystemClock.elapsedRealtime() < quietUntil) return
		if (deliver()) {
			patience = FIRST_WAIT
			return
		}
		Log.i(TAG, "yomu didn't take it; again in ${patience / 60_000} min")
		quietUntil = SystemClock.elapsedRealtime() + patience
		// Counts only while the phone is awake, so it never wakes it.
		sending.schedule({ trySending(now = false) }, patience, TimeUnit.MILLISECONDS)
		patience = minOf(patience * 2, LONGEST_WAIT)
	}

	/** The newest names of a story's characters, for the lines after this. */
	fun askNames(story: Story) = sending.execute {
		settings.yomu()?.names(story.slug)?.let { settings.keepNames(story, it) }
	}

	/** False: some of it is to be tried again. */
	private fun deliver(): Boolean {
		// Connecting it sends again.
		val yomu = settings.yomu() ?: return true
		while (true) {
			val (line, story) = next() ?: return true
			when (val sent = yomu.send(line, story)) {
				Sent.NotYet -> return false
				Sent.Refused -> {
					Log.w(TAG, "yomu refused a line")
					forgetLookups(line)
				}
				is Sent.Taken -> if (sent.line == null) forgetLookups(line) else if (!deliverLookups(yomu, line, sent.line!!)) return false
			}
			// Unless more was said of it meanwhile: that goes next.
			writableDatabase.execSQL(
				"DELETE FROM lines WHERE id = ? AND due = 1 AND text = ? AND read_ms IS ?",
				arrayOf<Any?>(line.id, line.text, line.readMs),
			)
		}
	}

	private fun deliverLookups(yomu: YomuClient, line: ReadLine, at: Long): Boolean {
		val all = readableDatabase.rawQuery("SELECT id, lemma, surface, pos, at FROM lookups WHERE line = ? ORDER BY at", arrayOf(line.id)).use { rows ->
			generateSequence { if (rows.moveToNext()) Lookup(rows.getString(0), rows.getString(1), rows.getString(2), rows.getString(3), rows.getLong(4)) else null }.toList()
		}
		for (lookup in all) {
			if (yomu.send(lookup, at) == Sent.NotYet) return false
			writableDatabase.execSQL("DELETE FROM lookups WHERE id = ?", arrayOf(lookup.id))
		}
		return true
	}

	private fun forgetLookups(line: ReadLine) = writableDatabase.execSQL("DELETE FROM lookups WHERE line = ?", arrayOf(line.id))

	private fun next(): Pair<ReadLine, Story>? =
		readableDatabase.rawQuery("SELECT id, text, at, read_ms, slug, title FROM lines WHERE due = 1 AND slug IS NOT NULL ORDER BY n LIMIT 1", null).use {
			if (it.moveToFirst()) ReadLine(it.getString(0), it.getString(1), it.getLong(2), it.longOrNull(3)) to Story(it.getString(4), it.getString(5)) else null
		}

	private fun Cursor.longOrNull(at: Int) = if (isNull(at)) null else getLong(at)

	companion object {
		private const val TAG = "yomu"
		private const val FIRST_WAIT = 60_000L
		private const val LONGEST_WAIT = 30 * 60_000L

		private var only: Outbox? = null

		@Synchronized
		fun of(context: Context): Outbox = only ?: Outbox(context.applicationContext).also { only = it }
	}
}
