package me.glaremasters.guilds.utils

import ch.jalu.configme.SettingsManager
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import me.glaremasters.guilds.Guilds
import me.glaremasters.guilds.configuration.sections.CooldownSettings
import me.glaremasters.guilds.guild.GuildHome
import me.glaremasters.guilds.messages.Messages
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause

/**
 * Teleports players to their guild home, for `/guild home` and the guild info menu.
 *
 * The player is always told what happened. Before, a teleport that another plugin cancelled, a home
 * in a world that isn't loaded, or a player who changed worlds during the warm-up ended silently
 * (the last two threw inside the delayed task, where nobody saw the error), which looked like
 * "/guild home does nothing".
 *
 * The teleport uses [TeleportCause.COMMAND], like `/home` and `/spawn` of other plugins, so protection
 * plugins treat it as a player command. GriefPrevention only cancels ender pearl and chorus fruit
 * teleports into claims, so it lets guild homes through, also into claims the player has no trust in.
 */
object HomeTeleporter {
    private val warmingUp: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    /**
     * Teleports [player] to [home], after the configured warm-up.
     *
     * @param onTeleported called once the player has actually arrived, for example to start the cooldown
     */
    @JvmStatic
    fun teleport(guilds: Guilds, settings: SettingsManager, player: Player, home: GuildHome, onTeleported: () -> Unit = {}) {
        val issuer = guilds.commandManager.getCommandIssuer(player)
        val target = home.location()
        if (target == null) {
            issuer.sendInfo(Messages.HOME__WORLD_NOT_LOADED)
            return
        }

        if (!settings.getProperty(CooldownSettings.WU_HOME_ENABLED) || player.hasPermission("guilds.warmup.bypass")) {
            arrive(guilds, player, target, onTeleported)
            return
        }

        if (!warmingUp.add(player.uniqueId)) {
            return // already waiting to be teleported
        }

        val start = player.location
        val wait = settings.getProperty(CooldownSettings.WU_HOME)
        issuer.sendInfo(Messages.HOME__WARMUP, "{amount}", wait.toString())

        Bukkit.getScheduler().runTaskLater(guilds, Runnable {
            warmingUp.remove(player.uniqueId)
            if (!player.isOnline) return@Runnable

            if (moved(start, player.location)) {
                guilds.commandManager.getCommandIssuer(player).sendInfo(Messages.HOME__CANCELLED)
            } else {
                arrive(guilds, player, home.location() ?: target, onTeleported)
            }
        }, wait.coerceAtLeast(0) * 20L)
    }

    private fun arrive(guilds: Guilds, player: Player, target: Location, onTeleported: () -> Unit) {
        val issuer = guilds.commandManager.getCommandIssuer(player)
        if (player.teleport(target, TeleportCause.COMMAND)) {
            issuer.sendInfo(Messages.HOME__TELEPORTED)
            onTeleported()
        } else {
            issuer.sendInfo(Messages.HOME__BLOCKED)
        }
    }

    /** Whether the player moved more than a block, or into another world, during the warm-up. */
    @JvmStatic
    fun moved(from: Location, to: Location): Boolean =
        from.world != to.world || from.distanceSquared(to) > 1.0
}
