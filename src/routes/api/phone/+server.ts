import { json } from '@sveltejs/kit';
import type { RequestHandler } from './$types';
import { requirePhoneToken } from '$lib/server/auth';
import { dictionaryAvailable } from '$lib/server/dict';

/** "I'm here", for the app's status line: the address and the token both work. */
export const GET: RequestHandler = ({ request }) => {
	requirePhoneToken(request);
	return json({ ok: true, dictionary: dictionaryAvailable() });
};
