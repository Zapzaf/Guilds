# Testing (Barangay Craft build)

This build of Guilds removes guild land claims (GriefPrevention protects land instead), pays for everything in
vanilla **emeralds** instead of an economy plugin, and makes `/guild home` always say what happened. There are
three layers of tests.

## 1. Unit tests (fast, no server)

```bash
./gradlew test
```

Needs JDK 21 or newer (Gradle downloads the Java 21 toolchain on first use). Takes about a minute. Reports are in
`build/reports/tests/test/index.html`.

| Test | What it checks |
|---|---|
| `ClaimsRemovedTest` | The claim commands, claim listeners, claim settings, WorldGuardWrapper, the claim role permissions, the claim messages and the claim entries in `plugin.yml` and `en-US.yml` are all gone |
| `ItemCurrencyTest` | Only plain emeralds count (renamed emeralds and other plugins' emerald items don't); taking and giving are exact and all-or-nothing; free space is counted right |
| `EmeraldBankTest` | Deposits and withdrawals move exactly the amount; you can't withdraw more than the bank has, deposit more than you carry, or withdraw into a full inventory; cancelled events and zero/negative amounts move nothing; 200 mixed transactions never create or lose an emerald |
| `GuildBankPersistenceTest` | A saved bank balance is loaded back exactly by a fresh storage instance, like after a restart |
| `HomeTeleporterTest` | The home warm-up check no longer throws when a player changes worlds |

All the existing unit tests still pass as well.

## 2. End-to-end tests (real Paper server with bot players)

```bash
./gradlew plugwrightTest
```

Needs Node.js 20 or newer and internet access. Plugwright downloads Paper 1.21.8, Vault, LuckPerms and
GriefPrevention 16.18.5 into `src/test/e2e/generated/local/run`, starts the server and drives it with mineflayer
bots. On a slow machine, give each test more time with `TEST_TIMEOUT=60000` (milliseconds), as CI does. Results are
in `build/reports/plugwright/`.

The bots can't connect to 26.x yet (mineflayer doesn't support it), so this suite runs on 1.21.8. The plugin code
is the same.

There is deliberately **no economy plugin** on this server. Relevant specs:

| Spec | What it checks |
|---|---|
| `bank.spec.ts` | Emeralds move between the inventory and the bank, both sides checked by the server; `all`; refusals for too many emeralds, too much from the bank, a full inventory, renamed emeralds, fractions, zero and words; 6 mixed transactions keep the total; each transaction is in the guild's file on disk right away |
| `griefprevention.spec.ts` | The guild master claims the land with GriefPrevention's `/claim` and sets the guild home inside it; a guild member who isn't trusted in the claim, and the master, both teleport there |
| `claims-removed.spec.ts` | `/guild claim`, `/guild unclaim`, the admin claim commands and the console `unclaimall` do nothing; `/guild help` lists no claim commands |
| `persistence.spec.ts` | Leaves a guild with 321 emeralds in its bank, for the restart check below |
| `guilds-preflight.spec.ts` | Guilds starts without an economy plugin and logs `Currency: emeralds` |
| all other specs | Existing guild features (creating, members, roles, homes, cooldowns, alliances, chat, codes, GUIs, admin commands…) |

### Restart check

After `plugwrightTest`, this restarts the same server and checks the guild left by `persistence.spec.ts` still has
its 321 emeralds:

```bash
cd src/test/e2e
npm run restart-check
```

Needs `java` (21 or newer) on the `PATH`, or `JAVA_HOME` set. Prints `PASS` or `FAIL` and exits with 0 or 1.

## 3. On your own server (manual, 5 minutes)

Install the Guilds jar, GriefPrevention, Vault and LuckPerms. No economy plugin is needed. Then, in Survival:

1. `/guild create Test`: takes 100 emeralds (or `cost.creation`) from your inventory.
2. `/guild bank deposit 64`, then `/guild bank balance`: 64 emeralds fewer in your inventory, 64 in the bank.
3. `/guild bank withdraw 100` with only 64 in the bank: refused, nothing moves.
4. Fill your inventory, then `/guild bank withdraw 10`: refused ("not enough free inventory space"), nothing is lost.
5. Claim land with a golden shovel or `/claim`, stand inside it, `/guild sethome`. Have a guild member who isn't
   trusted in the claim run `/guild home`: they arrive there.
6. Restart the server and run `/guild bank balance`: the same number.
7. `/guild claim` does nothing.

If `/guild home` ever prints "Your teleport to the guild home was blocked", another plugin cancelled the teleport.
The server log shows which plugins were installed when it happened.
