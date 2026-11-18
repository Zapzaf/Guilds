package me.glaremasters.guilds.utils;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The warm-up check of /guild home: it used to throw when the player changed worlds, so nothing happened. */
class HomeTeleporterTest {

    private final World world = Mockito.mock(World.class);
    private final World nether = Mockito.mock(World.class);

    @Test
    @DisplayName("standing still, or moving less than a block, keeps the teleport")
    void standingStill() {
        assertFalse(HomeTeleporter.moved(new Location(world, 10, 64, 10), new Location(world, 10.5, 64, 10.5)));
    }

    @Test
    @DisplayName("walking away cancels the teleport")
    void walkingAway() {
        assertTrue(HomeTeleporter.moved(new Location(world, 10, 64, 10), new Location(world, 12, 64, 10)));
    }

    @Test
    @DisplayName("changing worlds cancels the teleport instead of throwing")
    void changingWorlds() {
        assertTrue(HomeTeleporter.moved(new Location(world, 10, 64, 10), new Location(nether, 10, 64, 10)));
    }
}
