import type { SourceKind } from '$lib/parse';
import { emptyState, parseEvent, screenText } from '$lib/parse';
import { cleanMarkup, type Dialect } from '$lib/markup';
import {
	appendLines,
	currentSession,
	lastLineOf,
	listNames,
	noteGameReading,
	noteName,
	type StoredLine
} from './db';
import { workForIngest } from './work';
import { publish } from './bus';
import { saveState, stateFor } from './parse-state';

export type Incoming = {
	text: string;
	ts?: unknown;
	work?: string;
	title?: string;
	dialect?: string;
	thread?: string;
};

/** What a sender is told: how many lines were new, and which lines its text is. */
export type Ingested = { accepted: number; lines: { id: number; text: string }[] };

const answer = ({ id, text }: StoredLine) => ({ id, text });

/**
 * Text from a game, by whatever route it came, into the line store.
 *
 * Shared by the clipboard bridge's endpoint and the phone's: nothing past here
 * knows how the text was obtained.
 */
export function ingest(body: Incoming, source: SourceKind): Ingested {
	// The sender's clock wins. It is the one next to the human, and the whole
	// point of timestamping at the event is that later hops add latency.
	const ts = Number.isFinite(body.ts) ? Number(body.ts) : Date.now();

	// The work the bridge says it is playing. Unknown slugs create a work rather
	// than erroring: starting a new VN should not need a setup step first.
	const work = workForIngest(body.work, body.title, body.dialect);
	const sessionId = currentSession(work.id, ts);

	// A screen shows the text with its markup already applied.
	const dialect = source === 'ocr' ? 'none' : ((work.dialect as Dialect) ?? 'none');

	// Engine markup comes off before anything else looks at the text. Left in,
	// `%p-1;` and `#ff8A00;` are tokenised as words and ranked as vocabulary.
	//
	// The ruby it carries is kept, not discarded: it is the strongest reading
	// source there is. 運命石の扉 reads シュタインズゲート, which no dictionary
	// and no tokenizer will ever produce.
	const { text, ruby } = cleanMarkup(body.text, dialect);
	for (const r of ruby) noteGameReading(work.id, r.base, r.reading);

	// A speaker name arriving as its own event is held until the line it belongs
	// to shows up, so attribution survives name and dialogue being on separate
	// Textractor threads.
	// Known names let the parser spot third-person narration about a character
	// (ヒロは…) and refuse to attribute it to them, which is how narration was
	// getting labelled as dialogue.
	const known = listNames(work.id).map((n) => n.surface);

	// A screen is compared with this story's own last line: the carried state
	// can hold another story's, and the same 「……」 there is not an echo here.
	const last = source === 'ocr' ? lastLineOf(work.id) : null;
	const before =
		source === 'ocr'
			? { ...emptyState(), lastText: last?.text ?? null, lastAt: last?.received_at ?? 0 }
			: stateFor(sessionId);

	const { lines, state } = parseEvent({ source, text, ts, thread: body.thread }, before, {
		names: known,
		now: ts
	});
	saveState(sessionId, state);

	// Every speaker the name thread produces is a character name the tokenizer
	// does not know. Collecting them here means the cast assembles itself as the
	// story introduces it, and only the readings ever need typing.
	for (const line of lines) {
		if (line.speaker) noteName(work.id, line.speaker, ts);
	}

	if (lines.length === 0) {
		// The line already on screen, read again after a break. Nothing is stored,
		// but the sender still needs that line's id to log lookups against it.
		return { accepted: 0, lines: last?.text === screenText(text) ? [answer(last)] : [] };
	}

	const stored = appendLines(sessionId, source, lines, ts);
	publish(work.id, stored);

	return { accepted: stored.length, lines: stored.map(answer) };
}
