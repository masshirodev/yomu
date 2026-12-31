import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { mkdirSync, mkdtempSync, rmSync } from 'node:fs';
import { join } from 'node:path';

/**
 * What the phone can reach, through the real routes and a real database.
 * Each case gets a fresh file and a fresh module registry, as in works.test.ts.
 */
const env = vi.hoisted((): Record<string, string | undefined> => ({}));
vi.mock('$env/dynamic/private', () => ({ env }));
vi.mock('$lib/server/dict', () => ({
	dictionaryAvailable: () => true,
	lookup: (lemma: string) => [{ lemma }]
}));

let dir: string;

beforeEach(() => {
	mkdirSync('temp', { recursive: true });
	dir = mkdtempSync(join('temp', 'yomu-phone-'));
	process.env.YOMU_DB = join(dir, 'test.db');
	for (const key of Object.keys(env)) delete env[key];
	env.YOMU_PHONE_TOKEN = 'phone-secret';
	env.YOMU_INGEST_TOKEN = 'bridge-secret';
	vi.resetModules();
});

afterEach(() => rmSync(dir, { recursive: true, force: true }));

const ROUTES = {
	'GET /api/phone': () => import('../../routes/api/phone/+server'),
	'GET /api/phone/define': () => import('../../routes/api/phone/define/+server'),
	'GET /api/phone/names': () => import('../../routes/api/phone/names/+server'),
	'GET /api/phone/works': () => import('../../routes/api/phone/works/+server'),
	'POST /api/phone/lines': () => import('../../routes/api/phone/lines/+server'),
	'POST /api/phone/events': () => import('../../routes/api/phone/events/+server'),
	'POST /api/ingest': () => import('../../routes/api/ingest/+server')
};
type Route = keyof typeof ROUTES;

/** A request as SvelteKit would make it: a refusal thrown by a route is its status. */
async function call(
	route: Route,
	options: { token?: string; body?: unknown; query?: string } = {}
) {
	const [method, path] = route.split(' ');
	const { token = 'phone-secret', body, query = '' } = options;
	const url = new URL(`http://yomu${path}${query}`);
	const request = new Request(url, {
		method,
		headers: token ? { authorization: `Bearer ${token}` } : {},
		body: method === 'POST' ? (typeof body === 'string' ? body : JSON.stringify(body)) : undefined
	});
	const module = (await ROUTES[route]()) as unknown as Record<
		string,
		(event: { request: Request; url: URL }) => Response | Promise<Response>
	>;
	try {
		const response = await module[method]({ request, url });
		return { status: response.status, data: await response.json() };
	} catch (thrown) {
		if (thrown && typeof thrown === 'object' && 'status' in thrown)
			return { status: thrown.status, data: null };
		throw thrown;
	}
}

const line = (id: string, text: string, ts: number, work = 'vn') =>
	call('POST /api/phone/lines', { body: { id, text, ts, work } });

const phoneRoutes = (Object.keys(ROUTES) as Route[]).filter((r) => r.includes('/api/phone'));

describe('the phone token', () => {
	it.each(phoneRoutes)('is asked for by %s', async (route) => {
		expect((await call(route, { token: '' })).status).toBe(401);
		expect((await call(route, { token: 'phone-secreT' })).status).toBe(401);
		// The bridge's token opens the bridge's endpoint and not the phone's.
		expect((await call(route, { token: 'bridge-secret' })).status).toBe(401);
	});

	it.each(phoneRoutes)('refuses everybody at %s in production when unset', async (route) => {
		delete env.YOMU_PHONE_TOKEN;
		env.NODE_ENV = 'production';
		expect((await call(route)).status).toBe(503);
	});

	it('does not open the bridge endpoint', async () => {
		const body = { text: '雨が降っている。' };
		expect((await call('POST /api/ingest', { body })).status).toBe(401);
		expect((await call('POST /api/ingest', { body, token: 'bridge-secret' })).status).toBe(200);
	});

	it('is not needed on a development machine that set none', async () => {
		delete env.YOMU_PHONE_TOKEN;
		expect((await call('GET /api/phone', { token: '' })).status).toBe(200);
	});
});

describe('GET /api/phone', () => {
	it('says yomu is here', async () => {
		expect((await call('GET /api/phone')).data).toEqual({ ok: true, dictionary: true });
	});
});

describe('POST /api/phone/lines', () => {
	it('stores a line as read off a screen and answers with its id', async () => {
		const { data } = await line('a', '雨が降っている。', 1000);
		expect(data).toEqual({
			accepted: 1,
			lines: [{ id: expect.any(Number), text: '雨が降っている。' }]
		});

		const { db } = await import('./db');
		const row = db.prepare('SELECT source, received_at FROM lines').get();
		expect(row).toEqual({ source: 'ocr', received_at: 1000 });
	});

	it('stores a line sent twice once, and gives the same answer', async () => {
		const first = await line('a', '雨が降っている。', 1000);
		await line('b', '傘がない。', 9000);
		expect((await line('a', '雨が降っている。', 1000)).data).toEqual(first.data);

		const { lastLineOf, workBySlug } = await import('./db');
		expect(lastLineOf(workBySlug('vn')!.id)?.seq).toBe(1);
	});

	it('gives the same line its old id when it is read again after a break', async () => {
		const first = await line('a', '雨が降っている。', 1000);
		const again = await line('b', '雨が降っている。', 1000 + 60 * 60_000);
		expect(again.data).toEqual({ accepted: 0, lines: first.data.lines });
	});

	it('never answers a misread with the line before it', async () => {
		await line('a', '雨が降っている。', 1000);
		expect((await line('b', 'SELECT START', 9000)).data).toEqual({ accepted: 0, lines: [] });
	});

	it("does not take another story's line for this one's", async () => {
		await line('a', '「……」はい。', 1000, 'vn-a');
		expect((await line('b', '「……」はい。', 1500, 'vn-b')).data.accepted).toBe(1);
	});

	it('gives a line sent again its later text and reading time, and stores no second one', async () => {
		const send = (text: string, readMs?: number) =>
			call('POST /api/phone/lines', { body: { id: 'a', text, ts: 1000, work: 'vn', readMs } });
		const id = (await send('雨が降って、')).data.lines[0].id;
		const again = await send('雨が降って、\n傘がない。', 4200.4);
		expect(again.data).toEqual({ accepted: 1, lines: [{ id, text: '雨が降って、傘がない。' }] });
		// A phone that was shut down in the middle doesn't know the time any more.
		await send('雨が降って、傘がない。');

		const { db, sessionSamples } = await import('./db');
		const { session_id } = db.prepare('SELECT session_id FROM lines').get() as {
			session_id: number;
		};
		expect(db.prepare('SELECT text, read_ms FROM lines').all()).toEqual([
			{ text: '雨が降って、傘がない。', read_ms: 4200 }
		]);
		expect(sessionSamples(session_id).advances).toEqual([{ at: 1000, length: 11, readMs: 4200 }]);
	});

	it('leaves a line it already had as it was', async () => {
		await line('a', '雨が降っている。', 1000);
		const body = { id: 'b', text: '雨が降っている。', ts: 60 * 60_000, work: 'vn', readMs: 9 };
		expect((await call('POST /api/phone/lines', { body })).data.accepted).toBe(0);
		const { db } = await import('./db');
		expect(db.prepare('SELECT read_ms FROM lines').all()).toEqual([{ read_ms: null }]);
	});

	it.each([
		'not json',
		{ text: 'はい。', work: 'vn' },
		{ id: 'a', work: 'vn' },
		{ id: 'a', text: 'はい。' },
		{ id: 'a', text: 'はい。', work: ' ' }
	])('refuses %j', async (body) => {
		expect((await call('POST /api/phone/lines', { body })).status).toBe(400);
	});
});

describe('POST /api/phone/events', () => {
	const lookup = (id: string, lineId: unknown, at?: number) =>
		call('POST /api/phone/events', {
			body: { id, type: 'lookup', lineId, at, payload: { lemma: '雨' } }
		});

	it("files a late lookup in its line's own session, once", async () => {
		const old = (await line('a', '雨が降っている。', 1000)).data.lines[0].id;
		await line('b', '翌朝になった。', 1000 + 60 * 60_000);

		expect((await lookup('e', old, 2000)).status).toBe(200);
		expect((await lookup('e', old, 2000)).status).toBe(200);

		const { db } = await import('./db');
		const rows = db.prepare('SELECT session_id, line_id, payload, at FROM events').all();
		const { session_id } = db.prepare('SELECT session_id FROM lines WHERE id = ?').get(old) as {
			session_id: number;
		};
		expect(rows).toEqual([{ session_id, line_id: old, payload: '{"lemma":"雨"}', at: 2000 }]);
	});

	it('refuses a line yomu does not have, and any other kind of event', async () => {
		expect((await lookup('e', 999)).status).toBe(400);
		expect((await lookup('e', 'x')).status).toBe(400);
		const body = { id: 'e', type: 'reveal', lineId: 1 };
		expect((await call('POST /api/phone/events', { body })).status).toBe(400);
	});
});

describe('what the phone reads', () => {
	it('defines a word', async () => {
		const query = `?lemma=${encodeURIComponent('雨')}`;
		expect((await call('GET /api/phone/define', { query })).data).toEqual({
			entries: [{ lemma: '雨' }]
		});
		expect((await call('GET /api/phone/define')).status).toBe(400);
	});

	it("lists stories, and names from the story asked for and no other's", async () => {
		const db = await import('./db');
		db.noteName(db.ensureWork('vn', 'A story'), '桜羽エマ', 1);

		expect((await call('GET /api/phone/works')).data.works).toContainEqual({
			slug: 'vn',
			title: 'A story'
		});
		const names = async (work: string) =>
			(await call('GET /api/phone/names', { query: `?work=${work}` })).data.names;
		expect(await names('vn')).toMatchObject([{ surface: '桜羽エマ', reading: null }]);
		expect(await names('new-game')).toEqual([]);
	});
});
