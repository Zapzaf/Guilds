import { expect, test } from '@plugwright/runner';
import { commandWithout, expectReceived } from '../plugins/support/assertions.js';
import { savedBank } from '../plugins/support/disk.js';
import { CREATION_COST, STARTING_BALANCE } from '../plugins/support/fixtures.js';
import { MSG } from '../plugins/support/expected.js';
import { guildList } from '../plugins/support/state.js';

/**
 * The guild bank, in emeralds: what it reports, what moves into it, what comes back out, what it
 * refuses, and the tier upgrade it pays for.
 *
 * Every test checks both sides of a transfer: the emeralds the player carries (counted by the server)
 * and the bank balance. Together they must always add up, so nothing can be duplicated or lost.
 */

test('a new guild starts with an empty bank', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player);

    const since = player.getMessageBufferIndex();
    await guilds.run(player, '/guild bank balance');
    await expectReceived(player, MSG.bankBalance, since);
    await expectReceived(player, '0', since);

    expect(await guilds.bankOf(guild)).toBe(0);
});

test('creating a guild costs emeralds from the inventory', async ({ player, guilds }) => {
    await guilds.createGuild(player, { balance: 500 });
    expect(await guilds.balanceOf(player)).toBe(500 - CREATION_COST);
});

test('a deposit moves emeralds from the inventory into the bank, and saves it at once', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 1000 });

    const since = player.getMessageBufferIndex();
    await guilds.run(player, '/guild bank deposit 250');
    await expectReceived(player, MSG.depositSuccess(player.username, '250'), since);

    expect(await guilds.balanceOf(player)).toBe(1000 - CREATION_COST - 250);
    expect(await guilds.bankOf(guild)).toBe(250);
    // Already in the guild's file: a restart or crash now can't lose those emeralds
    await expect.poll(() => savedBank(guild), { timeout: 5_000 }).toBe(250);
});

test('a withdrawal moves emeralds from the bank into the inventory, and saves it at once', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 1000 });
    await guilds.setBank(guild, 400);

    const since = player.getMessageBufferIndex();
    await guilds.run(player, '/guild bank withdraw 150');
    await expectReceived(player, MSG.withdrawSuccess(player.username, '150'), since);

    expect(await guilds.bankOf(guild)).toBe(250);
    expect(await guilds.balanceOf(player)).toBe(1000 - CREATION_COST + 150);
    await expect.poll(() => savedBank(guild), { timeout: 5_000 }).toBe(250);
});

test('"all" deposits every emerald the player carries', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 300 });

    const since = player.getMessageBufferIndex();
    await guilds.run(player, '/guild bank deposit all');
    await expectReceived(player, MSG.depositSuccess(player.username, String(300 - CREATION_COST)), since);

    expect(await guilds.balanceOf(player)).toBe(0);
    expect(await guilds.bankOf(guild)).toBe(300 - CREATION_COST);
});

test('a deposit of more emeralds than the player carries is refused and moves nothing', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 300 });

    await commandWithout(player, guilds, '/guild bank deposit 500', MSG.notEnoughMoney, MSG.depositSuccess(player.username, '500'));

    expect(await guilds.balanceOf(player)).toBe(300 - CREATION_COST);
    expect(await guilds.bankOf(guild)).toBe(0);
});

test('a withdrawal larger than the bank is refused and moves nothing', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 1000 });
    await guilds.setBank(guild, 100);

    await commandWithout(player, guilds, '/guild bank withdraw 101', MSG.notEnoughBank, MSG.withdrawSuccess(player.username, '101'));

    expect(await guilds.bankOf(guild)).toBe(100);
    expect(await guilds.balanceOf(player)).toBe(1000 - CREATION_COST);
});

test('a withdrawal that would not fit in the inventory is refused, so no emerald is dropped', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: CREATION_COST });
    await guilds.setBank(guild, 500);

    // Fill all 36 slots with cobblestone: there is no room for a single emerald
    await guilds.console(`minecraft:give ${player.username} minecraft:cobblestone ${36 * 64}`);

    await commandWithout(player, guilds, '/guild bank withdraw 10', MSG.bankInventoryFull, MSG.withdrawSuccess(player.username, '10'));

    expect(await guilds.bankOf(guild)).toBe(500);
    expect(await guilds.balanceOf(player)).toBe(0);
    await guilds.console(`minecraft:clear ${player.username} minecraft:cobblestone`);
});

test('renamed emeralds are not money and cannot be deposited', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: CREATION_COST });
    await guilds.console(`minecraft:give ${player.username} minecraft:emerald[minecraft:custom_name='"Fake"'] 64`);

    await commandWithout(player, guilds, '/guild bank deposit 1', MSG.notEnoughMoney, MSG.depositSuccess(player.username, '1'));

    expect(await guilds.bankOf(guild)).toBe(0);
    await guilds.console(`minecraft:clear ${player.username} minecraft:emerald`);
});

test('fractions, zero and words are refused and move nothing', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 1000 });
    await guilds.setBank(guild, 100);

    for (const bad of ['10.5', '0', '-50', 'lots']) {
        await commandWithout(player, guilds, `/guild bank deposit ${bad}`, MSG.bankInvalidAmount, MSG.depositSuccess(player.username, bad));
        await commandWithout(player, guilds, `/guild bank withdraw ${bad}`, MSG.bankInvalidAmount, MSG.withdrawSuccess(player.username, bad));
    }

    expect(await guilds.bankOf(guild)).toBe(100);
    expect(await guilds.balanceOf(player)).toBe(1000 - CREATION_COST);
});

test('many deposits and withdrawals in a row never create or lose an emerald', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 1000 });
    const total = async () => (await guilds.balanceOf(player)) + (await guilds.bankOf(guild));
    const start = await total();

    for (const [command, amount] of [
        ['deposit', 64], ['withdraw', 10], ['deposit', 333], ['withdraw', 387], ['deposit', 1], ['withdraw', 1],
    ] as const) {
        const since = player.getMessageBufferIndex();
        await guilds.run(player, `/guild bank ${command} ${amount}`);
        const expected = command === 'deposit'
            ? MSG.depositSuccess(player.username, String(amount))
            : MSG.withdrawSuccess(player.username, String(amount));
        await expectReceived(player, expected, since);
        expect(await total()).toBe(start);
    }
    expect(await guilds.bankOf(guild)).toBe(0);
});

test('a deposit over the tier maximum is refused', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player, { balance: 2000 });
    await guilds.setBank(guild, 9_000);

    // tiers.yml gives tier 1 a max-bank-balance of 10,000, and only 1,000 more would fit.
    await commandWithout(player, guilds, '/guild bank deposit 1001', MSG.bankOverMax, MSG.depositSuccess(player.username, '1,001'));

    expect(await guilds.bankOf(guild)).toBe(9_000);
    expect(await guilds.balanceOf(player)).toBe(2000 - CREATION_COST);

    const since = player.getMessageBufferIndex();
    await guilds.run(player, '/guild bank deposit 1000');
    await expectReceived(player, MSG.depositSuccess(player.username, '1,000'), since);
    expect(await guilds.bankOf(guild)).toBe(10_000);
});

test('an upgrade costs the bank, not the player, and is refundable by cancelling', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player);
    await guilds.setBank(guild, 200);

    const warning = player.getMessageBufferIndex();
    await guilds.run(player, '/guild upgrade');
    await expectReceived(player, MSG.upgradeMoneyWarning, warning);
    await expectReceived(player, '200', warning);
    expect(await guilds.bankOf(guild)).toBe(200);

    await guilds.cancel(player);
    expect(await guilds.bankOf(guild)).toBe(200);

    await guilds.run(player, '/guild upgrade');
    await expect(player).toHaveReceivedMessage(MSG.upgradeMoneyWarning);
    await guilds.confirm(player);
    await expect(player).toHaveReceivedMessage(MSG.upgradeSuccess);

    expect(await guilds.bankOf(guild)).toBe(0);
    expect(await guilds.balanceOf(player)).toBe(STARTING_BALANCE - CREATION_COST);
});

test('an upgrade the bank cannot pay for is refused', async ({ player, guilds }) => {
    const guild = await guilds.createGuild(player);

    await commandWithout(player, guilds, '/guild upgrade', MSG.upgradeNotEnoughMoney, MSG.upgradeMoneyWarning);

    expect(await guilds.bankOf(guild)).toBe(0);
    expect((await guildList(player)).find(g => g.name === guild)!.tier).toBe(1);
});

test('the whole guild is told about a transaction, not just the player who made it', async ({
    player,
    createPlayer,
    guilds,
}) => {
    const guild = await guilds.createGuild(player, { balance: 1000 });
    const member = await createPlayer({ username: guilds.playerName() });
    await guilds.addMember(player, member, guild);

    const heard = member.getMessageBufferIndex();
    await guilds.run(player, '/guild bank deposit 100');
    await expectReceived(member, MSG.depositSuccess(player.username, '100'), heard);
    expect(await guilds.balanceOf(player)).toBe(1_000 - CREATION_COST - 100);
});

test('STARTING_BALANCE is what the fixtures actually fund', async ({ player, guilds }) => {
    await guilds.fund(player, STARTING_BALANCE);
    expect(await guilds.balanceOf(player)).toBe(STARTING_BALANCE);
});
