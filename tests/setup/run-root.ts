/**
 * One scratch root per test run (Vitest's `globalSetup`, vite.config.ts).
 * Written once by hajime and the app's from then on.
 *
 * Every spec that asks `os.tmpdir()` for a directory gets one inside this
 * root, because `TMPDIR` points into it before any worker starts, and the
 * root goes when the run ends, whatever the specs forgot to remove. Roots of
 * runs that were killed before their teardown are swept once they are a day
 * old. Without it a suite's leftovers pile up in /tmp, which is RAM on the
 * workstation: 11 GB of them once (doc/SURVEY-2026-11.md, finding 2).
 */
import { mkdtempSync, readdirSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

/** A root's name: the app's, the run's pid and its start, so a sweep knows its own. */
export const PREFIX = 'yomu-run-';

/** Set for the run, so a second call in the same run (once per project) reuses the root. */
const ROOT = 'TEST_RUN_ROOT';

const DAY = 24 * 60 * 60 * 1000;

/**
 * This app's roots and nothing else: the whole name, `<PREFIX><pid>-<start>-`
 * and the six characters mkdtemp adds. A prefix match alone took another
 * app's live root for its own when one name begins with the other (`kata`
 * and `kata-run`), and read its pid as a start time (Hajime c120).
 */
const escaped = PREFIX.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const OWN = new RegExp(`^${escaped}(\\d+)-(\\d+)-[A-Za-z0-9]{6}$`);

/** Removes the roots of earlier runs that are older than a day, and returns their names. */
export function sweep(base: string, now = Date.now()): string[] {
	const gone: string[] = [];
	for (const name of readdirSync(base)) {
		const started = Number(name.match(OWN)?.[2]);
		if (!(now - started > DAY)) continue;
		rmSync(join(base, name), { recursive: true, force: true });
		gone.push(name);
	}
	return gone;
}

export default function setup() {
	if (process.env[ROOT]) return;
	const base = tmpdir();
	sweep(base);
	const root = mkdtempSync(join(base, `${PREFIX}${process.pid}-${Date.now()}-`));
	const before = process.env.TMPDIR;
	process.env[ROOT] = root;
	process.env.TMPDIR = root;
	return () => {
		rmSync(root, { recursive: true, force: true });
		delete process.env[ROOT];
		if (before === undefined) delete process.env.TMPDIR;
		else process.env.TMPDIR = before;
	};
}
