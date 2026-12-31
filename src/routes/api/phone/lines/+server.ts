import { json, error } from '@sveltejs/kit';
import type { RequestHandler } from './$types';
import { requirePhoneToken } from '$lib/server/auth';
import { screenText } from '$lib/parse';
import { deliverOnce, settleLine } from '$lib/server/db';
import { ingest, type Ingested } from '$lib/server/ingest';

/**
 * One finished line read off the phone's screen.
 *
 * `work` is required here, unlike on the bridge's endpoint: a phone line with
 * no game would be filed under whatever was read last, on any machine.
 *
 * The phone sends a line when its game is left, and again under the same id if
 * the reader comes back to it: the line then has its later text and time.
 */
export const POST: RequestHandler = async ({ request }) => {
	requirePhoneToken(request);

	const body = await request.json().catch(() => null);
	if (
		typeof body?.id !== 'string' ||
		!body.id ||
		typeof body.text !== 'string' ||
		typeof body.work !== 'string' ||
		!body.work.trim()
	)
		error(400, 'expected { id, text, work, title?, ts?, readMs? }');

	const answer = deliverOnce<Ingested>(`line:${body.id}`, () => ingest(body, 'ocr'));
	// A line yomu had before this one was sent keeps what it had.
	if (answer.accepted === 1) {
		const readMs = Number.isFinite(body.readMs) ? Math.max(0, Math.round(body.readMs)) : null;
		const text = screenText(body.text) || answer.lines[0].text;
		settleLine(answer.lines[0].id, text, readMs);
		answer.lines[0].text = text;
	}
	return json(answer);
};
