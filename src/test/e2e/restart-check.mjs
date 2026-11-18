// Restarts the e2e test server and checks that a guild bank balance survived the restart.
//
// Run after the e2e suite (./gradlew plugwrightTest), which leaves a guild behind through
// tests/persistence.spec.ts and writes generated/persistence-check.json:
//
//     cd src/test/e2e && npm run restart-check
//
// Starts generated/local/run/server.jar, waits until the server is up, asks the console for the
// guild's bank balance, stops the server and exits 0 if the balance is the one saved before.
// Needs `java` (21 or newer) on the PATH, or JAVA_HOME set. Like the suite (acceptEula in build.gradle.kts),
// it accepts the Minecraft EULA for this test server with the startup flag.
import { spawn } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const run = join(here, 'generated', 'local', 'run');
const marker = join(here, 'generated', 'persistence-check.json');

if (!existsSync(marker)) {
    console.error(`No ${marker}: run the e2e suite first (./gradlew plugwrightTest).`);
    process.exit(2);
}
const { guild, bank } = JSON.parse(readFileSync(marker, 'utf8'));
const java = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'java') : 'java';

console.log(`Restarting the test server to check that "${guild}" still has ${bank} emeralds…`);
const server = spawn(java, ['-Xmx2G', '-Dcom.mojang.eula.agree=true', '-jar', 'server.jar', '--nogui'], { cwd: run, stdio: ['pipe', 'pipe', 'inherit'] });

let output = '';
server.on('exit', code => { if (state !== 'stopping') { console.log(`FAIL: the server exited (code ${code}) while ${state}`); process.exit(1); } });
let state = 'starting';
const timer = setTimeout(() => finish(false, `timed out while ${state}`), 240_000);

function finish(ok, message) {
    clearTimeout(timer);
    console.log(ok ? `PASS: ${message}` : `FAIL: ${message}`);
    if (state !== 'stopping') {
        state = 'stopping';
        server.stdin.write('stop\n');
    }
    server.on('exit', () => process.exit(ok ? 0 : 1));
    setTimeout(() => { server.kill(); process.exit(ok ? 0 : 1); }, 60_000).unref();
}

server.stdout.on('data', chunk => {
    output += chunk.toString();
    if (state === 'starting' && /Done \(/.test(output)) {
        state = 'asking';
        output = '';
        server.stdin.write(`guild admin bank balance ${guild}\n`);
    } else if (state === 'asking') {
        const match = output.replace(/§./g, '').match(/has ([\d,]+(?:\.\d+)?) emeralds in its bank/);
        if (match) {
            const found = Number(match[1].replace(/,/g, ''));
            finish(found === bank, `after the restart "${guild}" has ${found} emeralds (expected ${bank})`);
        } else if (/no exist|does not exist|couldn't find/i.test(output)) {
            finish(false, `after the restart the guild "${guild}" was not found`);
        }
    }
});
