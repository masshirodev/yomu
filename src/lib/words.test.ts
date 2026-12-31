import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { afterAll, beforeAll, describe, expect, it, vi } from 'vitest';
import { applyNames, tokenize, toRomaji, type Token } from 'kotoba';

/**
 * The reader and the phone app split a line into the same words.
 *
 * The phone has its own splitter (android/core, `Splitter`). A word looked up
 * there and here has to be one word, or yomu counts it as two. This writes
 * `tests/fixtures/words.tsv` from what the reader does; the app's `WordsTest` is
 * held to the same file. After a change on this side, run
 * `yarn run test src/lib/words.test.ts -u`, then the app's tests. The same holds
 * for `names.tsv`: characters' names, each kept in one piece.
 *
 * The sentences are out of copyright (Aozora Bunko: Soseki, Dazai,
 * Miyazawa) or written for this file. Never a game's.
 */
const fixtures = join(process.cwd(), 'tests', 'fixtures');

async function split(file: string, then = (tokens: Token[]) => tokens): Promise<string> {
	const lines = readFileSync(join(fixtures, file), 'utf8').trim().split('\n');
	const blocks: string[] = [];
	for (const line of lines) {
		const words = then(await tokenize(line)).map((t) =>
			[
				t.surface,
				t.lemma,
				t.reading ?? '',
				t.pos,
				t.lookupable,
				toRomaji(t.reading ?? t.surface)
			].join('\t')
		);
		blocks.push([line, ...words].join('\n'));
	}
	return blocks.join('\n\n') + '\n';
}

describe('words, as the phone splits them', () => {
	beforeAll(() => {
		vi.stubGlobal('window', {});
		vi.stubGlobal('fetch', async (url: string) => {
			const bytes = readFileSync(join(process.cwd(), 'static', url));
			return new Response(new Uint8Array(bytes));
		});
	});
	afterAll(() => {
		vi.unstubAllGlobals();
	});

	it('match the shared list', async () => {
		await expect(await split('word-lines.txt')).toMatchFileSnapshot(join(fixtures, 'words.tsv'));
	}, 60_000);

	it('match the shared list where characters have names', async () => {
		const names = readFileSync(join(fixtures, 'names.json'), 'utf8');
		const joined = await split('name-lines.txt', (t) => applyNames(t, JSON.parse(names).names));
		await expect(joined).toMatchFileSnapshot(join(fixtures, 'names.tsv'));
	}, 60_000);
});
