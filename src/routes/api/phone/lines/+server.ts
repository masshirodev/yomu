import { json, error } from '@sveltejs/kit';
import type { RequestHandler } from './$types';
import { requirePhoneToken } from '$lib/server/auth';
import { deliverOnce } from '$lib/server/db';
import { ingest } from '$lib/server/ingest';

/**
 * One finished line read off the phone's screen.
 *
 * `work` is required here, unlike on the bridge's endpoint: a phone line with
 * no game would be filed under whatever was read last, on any machine.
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
		error(400, 'expected { id, text, work, title?, ts? }');

	return json(deliverOnce(`line:${body.id}`, () => ingest(body, 'ocr')));
};
