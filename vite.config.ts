import tailwindcss from '@tailwindcss/vite';
import adapter from '@sveltejs/adapter-node';
import { sveltekit } from '@sveltejs/kit/vite';
import { defineConfig } from 'vitest/config';

export default defineConfig({
	plugins: [
		tailwindcss(),
		sveltekit({
			compilerOptions: {
				// Force runes mode for the project, except for libraries. Can be removed in svelte 6.
				runes: ({ filename }) =>
					filename.split(/[/\\]/).includes('node_modules') ? undefined : true
			},
			adapter: adapter()
		})
	],
	// The dev port stays in the `dev` script, where it has always been; preview
	// gets its own so it never meets a running dev server (AGENTS.local.md).
	preview: { port: 42149, strictPort: true },
	test: {
		// Points TMPDIR into one folder per run and removes it afterwards, so a
		// spec's leftovers never pile up in /tmp (RAM on the workstation).
		globalSetup: ['./tests/setup/run-root.ts'],
		// The floor (doc/TESTING.md, "Coverage"): what src/lib holds, the lowest of
		// the four metrics rounded down. 38 when hajime adopted yomu, 47 since the
		// phone's paths. Over src/lib, where the logic lives: a route is a page,
		// held by the design sweep instead. Raise it, never lower it.
		coverage: {
			provider: 'v8',
			include: ['src/lib/**/*.{ts,svelte}'],
			exclude: ['src/lib/**/*.{test,spec}.ts', 'src/lib/**/*.d.ts'],
			thresholds: { lines: 47, branches: 47, functions: 47, statements: 47 }
		}
	}
});
