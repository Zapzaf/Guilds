package me.glaremasters.guilds;

import me.glaremasters.guilds.guild.GuildRolePerm;
import me.glaremasters.guilds.messages.Messages;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Guild land claims are gone: land protection is GriefPrevention's job. Nothing of the WorldGuard claim
 * feature may be left that a player, a config or another plugin could still reach.
 */
class ClaimsRemovedTest {

    @ParameterizedTest(name = "{0} no longer exists")
    @ValueSource(strings = {
            "me.glaremasters.guilds.commands.claims.CommandClaim",
            "me.glaremasters.guilds.commands.admin.claims.CommandAdminClaim",
            "me.glaremasters.guilds.utils.ClaimUtils",
            "me.glaremasters.guilds.listeners.WorldGuardListener",
            "me.glaremasters.guilds.listeners.ClaimSignListener",
            "me.glaremasters.guilds.configuration.sections.ClaimSettings",
    })
    void classIsGone(String name) {
        assertThrows(ClassNotFoundException.class, () -> Class.forName(name, false, getClass().getClassLoader()));
    }

    @Test
    @DisplayName("WorldGuardWrapper is no longer a dependency")
    void worldGuardWrapperIsGone() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("org.codemc.worldguardwrapper.WorldGuardWrapper", false, getClass().getClassLoader()));
    }

    @Test
    @DisplayName("roles have no claim permissions any more")
    void noClaimRolePermissions() {
        assertFalse(Arrays.stream(GuildRolePerm.values()).anyMatch(p -> p.name().contains("CLAIM")));
    }

    @Test
    @DisplayName("there are no claim messages any more")
    void noClaimMessages() {
        assertFalse(Arrays.stream(Messages.values()).anyMatch(m -> m.name().contains("CLAIM")));
    }

    @Test
    @DisplayName("plugin.yml grants no claim commands and no longer soft-depends on WorldGuard")
    void pluginYml() throws IOException {
        String yml = resource("/plugin.yml");
        assertFalse(yml.contains("guilds.command.claim"));
        assertFalse(yml.contains("guilds.command.unclaim"));
        assertFalse(yml.contains("WorldGuard"));
    }

    @Test
    @DisplayName("the English language file has no claim texts any more")
    void languageFile() throws IOException {
        String yml = resource("/languages/en-US.yml").toLowerCase();
        assertEquals(-1, yml.indexOf("claim"), "found a claim text in en-US.yml");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = ClaimsRemovedTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
