import { json, error } from '@sveltejs/kit';
import type { RequestHandler } from './$types';
import { requirePhoneToken } from '$lib/server/auth';
import { deliverOnce, lineWithSeq, recordEvent } from '$lib/server/db';

/**
 * A word looked up on the phone, against the line it was in.
 *
 * Filed in that line's own session rather than the open one: a phone that was
 * offline delivers last night's lookups this morning, and they belong to last
 * night.
 */
export const POST: RequestHandler = async ({ request }) => {
	requirePhoneToken(request);

	const body = await request.json().catch(() => null);
	if (typeof body?.id !== 'string' || !body.id || body.type !== 'lookup')
		error(400, "expected { id, type: 'lookup', lineId, payload, at }");

	const line = Number.isInteger(body.lineId) ? lineWithSeq(body.lineId) : null;
	if (!line) error(400, 'unknown line');

	const at = Number.isFinite(body.at) ? Number(body.at) : Date.now();
	return json(
		deliverOnce(`event:${body.id}`, () => {
			recordEvent(line.session_id, line.id, body.type, body.payload ?? null, at);
			return { ok: true };
		})
	);
};
