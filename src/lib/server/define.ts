import { json, error } from '@sveltejs/kit';
import { dictionaryAvailable, lookup } from './dict';

/** A tapped word's dictionary entries, for the reader and for the phone. */
export function define(url: URL): Response {
	const lemma = url.searchParams.get('lemma') ?? '';
	const surface = url.searchParams.get('surface') ?? undefined;
	const reading = url.searchParams.get('reading') ?? undefined;

	if (!lemma && !surface) error(400, 'expected lemma or surface');
	if (!dictionaryAvailable()) error(503, 'dictionary not built — run scripts/build-dict.js');

	return json({ entries: lookup(lemma, surface, reading) });
}
