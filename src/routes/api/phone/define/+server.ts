import type { RequestHandler } from './$types';
import { requirePhoneToken } from '$lib/server/auth';
import { define } from '$lib/server/define';

/** The reader's own lookup, behind the phone's token. */
export const GET: RequestHandler = ({ request, url }) => {
	requirePhoneToken(request);
	return define(url);
};
