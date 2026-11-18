package me.glaremasters.guilds.guild;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import me.glaremasters.guilds.database.guild.provider.GuildJsonProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The guild bank survives a restart: what the bank commands save is what the plugin loads at startup.
 * Uses the real JSON storage in a temporary folder, the same way the plugin writes and reads guilds.
 */
class GuildBankPersistenceTest {

    @org.junit.jupiter.api.BeforeAll
    static void server() {
        me.glaremasters.guilds.utils.TestServer.ensure();
    }

    @Test
    @DisplayName("a saved bank balance is loaded back exactly, as after a server restart")
    void balanceSurvivesRestart(@TempDir File folder) throws Exception {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        GuildJsonProvider before = new GuildJsonProvider(folder);
        before.createContainer(null);

        UUID id = UUID.randomUUID();
        Guild guild = Guild.builder().id(id).name("Bankers").prefix("BNK").balance(0).build();
        guild.setBalance(1234);
        before.createGuild(null, id.toString(), gson.toJson(guild, Guild.class));

        // A deposit, saved straight away like the bank command does
        guild.setBalance(1234 + 64);
        before.updateGuild(null, id.toString(), gson.toJson(guild, Guild.class));

        // "Restart": a new provider reading the same folder
        List<Guild> loaded = new GuildJsonProvider(folder).getAllGuilds(null);

        assertEquals(1, loaded.size());
        assertEquals(id, loaded.get(0).getId());
        assertEquals(1298.0, loaded.get(0).getBalance());
    }
}
