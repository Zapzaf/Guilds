import { writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { expect, test } from '@plugwright/runner';
import { expectReceived } from '../plugins/support/assertions.js';
import { savedBank } from '../plugins/support/disk.js';
import { CREATION_COST } from '../plugins/support/fixtures.js';
import { MSG } from '../plugins/support/expected.js';

/**
 * Leaves a guild with a known bank balance behind, for `npm run restart-check` (restart-check.mjs),
 * which restarts the same server after the suite and checks the balance survived.
 *
 * The emeralds went in through the player's own /guild bank deposit and out through withdraw, so the
 * balance on disk is exactly what the bank commands saved.
 */

/** Where restart-check.mjs finds the guild to look for. */
const MARKER = join(dirname(fileURLToPath(import.meta.url)), '..', '..', 'generated', 'persistence-check.json');

test('a guild bank balance is saved for the restart check', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 1000 });
    guilds.keep(); // left for restart-check.mjs

    const depositing = player.getMessageBufferIndex();
    await guilds.run(player, '/guild bank deposit 500');
    await expectReceived(player, MSG.depositSuccess(player.username, '500'), depositing);

    const withdrawing = player.getMessageBufferIndex();
    await guilds.run(player, '/guild bank withdraw 179');
    await expectReceived(player, MSG.withdrawSuccess(player.username, '179'), withdrawing);

    expect(await guilds.bankOf(guild)).toBe(321);
    expect(await guilds.balanceOf(player)).toBe(1000 - CREATION_COST - 500 + 179);
    await expect.poll(() => savedBank(guild), { timeout: 5_000 }).toBe(321);

    writeFileSync(MARKER, JSON.stringify({ guild, bank: 321 }));
});
