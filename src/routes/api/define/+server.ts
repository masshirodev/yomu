import type { RequestHandler } from './$types';
import { define } from '$lib/server/define';

/**
 * Definition lookup for a clicked token.
 *
 * Browser-only, so it sits behind Authentik with the reader rather than taking
 * a token. The phone asks at `/api/phone/define`.
 */
export const GET: RequestHandler = ({ url }) => define(url);
