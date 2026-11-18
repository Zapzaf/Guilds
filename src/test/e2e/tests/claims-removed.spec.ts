import { expect, test } from '@plugwright/runner';
import { settleBuffer } from '../plugins/support/assertions.js';
import { stripColors } from '../plugins/support/text.js';

/**
 * Guild land claims are removed: GriefPrevention does land protection on this server. None of the
 * old claim commands may do anything, and the help no longer offers them.
 */

/** Texts only the old claim feature sent. (ACF itself answers "No command matched unclaim", which is fine.) */
const OLD_CLAIM_TEXTS = ['claim created', 'new claim', 'enable claims in the config', 'remove your guild claim', 'claim land for your guild', 'unclaim your guild land', 'claim sign'];

test('the old guild claim commands are gone', async ({ player, guilds }) => {
    await guilds.createGuild(player);

    for (const command of ['/guild claim', '/guild unclaim', '/guild admin claim', '/guild admin unclaim']) {
        const since = player.getMessageBufferIndex();
        await guilds.run(player, command);
        await settleBuffer(player);
        const reply = player.messageBuffer.slice(since).map(line => stripColors(line).toLowerCase()).join('\n');
        for (const text of OLD_CLAIM_TEXTS) {
            expect(reply).not.toContain(text);
        }
    }
});

test('the console has no unclaimall command any more', async ({ guilds }) => {
    const reply = (await guilds.console('guild console unclaimall')).toLowerCase();
    expect(reply).not.toContain('remove all claim data');
});

test('the guild help does not list claim commands', async ({ player, guilds }) => {
    await guilds.createGuild(player);

    const since = player.getMessageBufferIndex();
    await guilds.run(player, '/guild help');
    await settleBuffer(player);
    const help = player.messageBuffer.slice(since).map(line => stripColors(line).toLowerCase()).join('\n');

    expect(help).toContain('guild');
    expect(help).not.toMatch(/\bclaim\b/);
    expect(help).not.toContain('unclaim');
});
