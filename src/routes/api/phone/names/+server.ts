import { json } from '@sveltejs/kit';
import type { RequestHandler } from './$types';
import { requirePhoneToken } from '$lib/server/auth';
import { listNames, workBySlug } from '$lib/server/db';

/**
 * One story's names and readings, so the phone keeps a name in one piece.
 *
 * A story yomu doesn't know yet has none. The reader falls back to the story
 * read last, which here would hand a new game somebody else's cast.
 */
export const GET: RequestHandler = ({ request, url }) => {
	requirePhoneToken(request);
	const work = workBySlug(url.searchParams.get('work') ?? '');
	return json({ names: work ? listNames(work.id) : [] });
};
