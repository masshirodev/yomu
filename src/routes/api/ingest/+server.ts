import { json, error } from '@sveltejs/kit';
import type { RequestHandler } from './$types';
import type { SourceKind } from '$lib/parse';
import { ingest } from '$lib/server/ingest';
import { requireIngestToken } from '$lib/server/auth';

const SOURCES: SourceKind[] = ['clipboard', 'cli', 'manual', 'ocr'];

/**
 * The entry point for text arriving from the machine playing the game.
 *
 * Deliberately source-agnostic: the clipboard bridge posts here today, and a
 * TextractorCLI reader would post the same shape. The phone has its own
 * endpoint (`/api/phone/lines`), with its own token, over the same ingest.
 */
export const POST: RequestHandler = async ({ request }) => {
	requireIngestToken(request);

	const body = await request.json().catch(() => null);
	if (!body || typeof body.text !== 'string') error(400, 'expected { text, source?, ts? }');

	return json(ingest(body, SOURCES.includes(body.source) ? body.source : 'clipboard'));
};
