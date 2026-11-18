import { expect, test } from '@plugwright/runner';
import { MSG } from './support/expected.js';
import { stripColors } from './support/text.js';

/**
 * Runs before every other spec in the session, and aborts the whole run on failure.
 *
 * Guilds disables itself rather than starting in a broken state when Vault or a Vault permission
 * plugin is missing — which on Paper means nothing in the suite fails for the right reason later,
 * everything just fails. These checks turn that into one clear failure at the top.
 *
 * There is deliberately no economy plugin: Guilds pays in emeralds, and must start without one.
 */

/** Names as they appear in the server log, not in the plugin's own wording. */
const REQUIRED_PLUGINS = ['Vault', 'LuckPerms', 'GriefPrevention'] as const;

test('Guilds and its hard dependencies are enabled', async ({ server }) => {
    const log = server.session.consoleLog.slice().join('\n');

    for (const plugin of REQUIRED_PLUGINS) {
        expect(log).toContain(`Enabling ${plugin}`);
        expect(log).not.toContain(`Could not load '${plugin}'`);
    }

    // Guilds no longer needs an economy plugin: it starts, and says it pays in emeralds.
    expect(log).toContain('Enabling Guilds');
    expect(log).not.toContain('Disabling Guilds');
    expect(log).toContain('Currency: emeralds');
    expect(log).not.toContain("you don't have an Economy plugin");
});

test('the permission provider Vault needs is registered, and no economy is', async ({ server }) => {
    const vaults = stripColors(await server.execute('vault-info'));

    // Guilds calls Permission#playerHas, and disables itself without a permission provider. There
    // is no economy on this server, and Guilds must work anyway.
    expect(vaults).toContain('Permission:');
    expect(vaults).not.toMatch(/Economy: (?!(null|None))/);

    // …and LuckPerms, not Vault's own SuperPerms shim, is what the permission tests drive.
    expect(vaults.toLowerCase()).toContain('luckperms');
});

test('Guilds commands are reachable and its language is English', async ({ player, guilds }) => {
    await guilds.fund(player, 1000);

    // `/guild check` has no side effects, so this cannot perturb a later spec, and it only
    // answers for a player Guilds recognises — which is what "the command layer is alive" means.
    await guilds.run(player, '/guild check');
    await expect(player).toHaveReceivedMessage(MSG.noPendingInvites, { timeout: 10_000 });

    // `settings.messagesLanguage` in the staged config. A mismatch here would silently make
    // every message assertion in the suite meaningless.
    await guilds.run(player, '/guild language en-US');
    await expect(player).toHaveReceivedMessage(MSG.languageSet('en-US'));
});
