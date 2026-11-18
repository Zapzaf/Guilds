package me.glaremasters.guilds.utils;

import com.google.gson.GsonBuilder;
import me.glaremasters.guilds.Guilds;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.inventory.ItemFactory;
import org.mockito.Mockito;

import java.lang.reflect.Field;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * The little of a Bukkit server the unit tests need: an item factory, so {@code ItemStack#hasItemMeta}
 * works on plain items, and the plugin's Gson, which the JSON storage reads.
 */
public final class TestServer {

    private TestServer() {}

    public static synchronized void ensure() {
        if (Bukkit.getServer() == null) {
            ItemFactory factory = Mockito.mock(ItemFactory.class);
            Mockito.when(factory.equals(Mockito.any(), Mockito.any()))
                    .thenAnswer(call -> Objects.equals(call.getArgument(0), call.getArgument(1)));

            Server server = Mockito.mock(Server.class);
            Mockito.when(server.getItemFactory()).thenReturn(factory);
            Mockito.when(server.getLogger()).thenReturn(Logger.getLogger("TestServer"));
            Mockito.when(server.getName()).thenReturn("TestServer");
            Mockito.when(server.getVersion()).thenReturn("test");
            Mockito.when(server.getBukkitVersion()).thenReturn("1.16.5-R0.1-SNAPSHOT");
            Bukkit.setServer(server);
        }

        if (Guilds.getGson() == null) {
            try {
                Field gson = Guilds.class.getDeclaredField("gson");
                gson.setAccessible(true);
                gson.set(null, new GsonBuilder().setPrettyPrinting().create());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
