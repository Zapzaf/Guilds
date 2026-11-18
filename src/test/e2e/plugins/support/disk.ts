import { existsSync, readdirSync, readFileSync, statSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

/**
 * What Guilds has written to disk, read straight from the test server's folder.
 *
 * The bank saves a guild right after every emerald transaction, so a crash or restart cannot lose
 * emeralds that already left (or entered) a player's inventory. Reading the guild's file proves the
 * save happened, rather than trusting the in-memory balance the commands report.
 */

/** The run directory plugwright provisions: src/test/e2e/generated/local/run. */
function serverDir(): string {
    let dir = dirname(fileURLToPath(import.meta.url));
    for (let i = 0; i < 6; i++) {
        const candidate = join(dir, 'generated', 'local', 'run');
        if (existsSync(join(candidate, 'server.properties'))) return candidate;
        dir = dirname(dir);
    }
    throw new Error('Could not find the plugwright server directory (generated/local/run).');
}

function jsonFiles(dir: string): string[] {
    if (!existsSync(dir)) return [];
    return readdirSync(dir).flatMap(name => {
        const path = join(dir, name);
        return statSync(path).isDirectory() ? jsonFiles(path) : name.endsWith('.json') ? [path] : [];
    });
}

/** The bank balance in the guild's saved file, or `undefined` if no saved guild has that name. */
export function savedBank(guild: string): number | undefined {
    for (const file of jsonFiles(join(serverDir(), 'plugins', 'Guilds', 'data'))) {
        let data: { name?: string; balance?: number };
        try {
            data = JSON.parse(readFileSync(file, 'utf8'));
        } catch {
            continue; // a file being replaced right now; the caller polls
        }
        if (data.name === guild) return data.balance ?? 0;
    }
    return undefined;
}
