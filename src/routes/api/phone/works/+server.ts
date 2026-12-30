import { json } from '@sveltejs/kit';
import type { RequestHandler } from './$types';
import { requirePhoneToken } from '$lib/server/auth';
import { listWorks } from '$lib/server/db';

/** The stories yomu knows, so a game on the phone can be matched to one. */
export const GET: RequestHandler = ({ request }) => {
	requirePhoneToken(request);
	return json({ works: listWorks().map(({ slug, title }) => ({ slug, title })) });
};
