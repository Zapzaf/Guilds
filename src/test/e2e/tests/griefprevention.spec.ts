import { expect, test } from '@plugwright/runner';
import { expectReceived } from '../plugins/support/assertions.js';
import { SETHOME_COST } from '../plugins/support/fixtures.js';
import { MSG } from '../plugins/support/expected.js';
import { teleportAndSettle } from '../plugins/support/state.js';

/**
 * Guild homes beside GriefPrevention, which this server uses for land protection instead of guild
 * claims. A guild home inside a GriefPrevention claim must still work for every guild member, also
 * one who isn't trusted in that claim: GriefPrevention protects the land, it doesn't stop teleports.
 *
 * Positions are asserted on the bot's own coordinates, not just on the "teleported" line.
 */

/** Far from the other specs' homes, so the claim made here can't overlap anything. */
const HOME = { x: 1200, y: 90, z: 1200 };
const ELSEWHERE = { x: -1200, y: 90, z: -1200 };

/** GriefPrevention's own reply to a successful /claim. */
const CLAIM_CREATED = 'Claim created!';

test('the guild master and an untrusted member can both teleport to a home inside a GriefPrevention claim', async ({
    player,
    createPlayer,
    guilds,
}) => {
    const guild = await guilds.createGuild(player);
    await guilds.setBank(guild, SETHOME_COST);
    const member = await createPlayer({ username: guilds.playerName() });
    await guilds.addMember(player, member, guild);

    // The master claims the land around the home with GriefPrevention, trusting nobody
    await guilds.console(`adjustbonusclaimblocks ${player.username} 5000`);
    const home = await teleportAndSettle(player, HOME.x, HOME.y, HOME.z);
    const claiming = player.getMessageBufferIndex();
    await guilds.run(player, '/claim');
    await expectReceived(player, CLAIM_CREATED, claiming);

    const setting = player.getMessageBufferIndex();
    await guilds.run(player, '/guild sethome');
    await expectReceived(player, MSG.sethomeSuccess, setting);

    // The member, who has no trust in the claim, goes home
    await player.teleport(ELSEWHERE.x, ELSEWHERE.y, ELSEWHERE.z);
    await member.teleport(ELSEWHERE.x, ELSEWHERE.y, ELSEWHERE.z);

    const memberGoing = member.getMessageBufferIndex();
    await guilds.run(member, '/guild home');
    await expectReceived(member, MSG.homeTeleported, memberGoing);
    await expect(member).toBeNear(home.x, home.y, home.z, { tolerance: 1.5 });

    // …and so does the master
    const masterGoing = player.getMessageBufferIndex();
    await guilds.run(player, '/guild home');
    await expectReceived(player, MSG.homeTeleported, masterGoing);
    await expect(player).toBeNear(home.x, home.y, home.z, { tolerance: 1.5 });

    // Nobody was told the teleport was blocked
    expect(member.messageBuffer.slice(memberGoing).some(line => line.includes(MSG.homeBlocked))).toBe(false);

    const abandoning = player.getMessageBufferIndex();
    await guilds.run(player, '/abandonclaim');
    await expect.poll(() => player.messageBuffer.length > abandoning, { timeout: 10_000 }).toBe(true);
});
