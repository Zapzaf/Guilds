package me.glaremasters.guilds.utils

import me.glaremasters.guilds.guild.Guild
import org.bukkit.inventory.Inventory

/**
 * Moves emeralds between a player's inventory and their guild's bank.
 *
 * A transaction checks everything first, then asks [allow] (where the command fires its Bukkit event),
 * checks again in case a listener changed something, and only then moves the emeralds and the balance
 * together and calls [save]. Nothing in between can run, because it all happens in one call on the main
 * thread, so emeralds can't be duplicated or lost: either both sides change by exactly [amount], or neither.
 */
object EmeraldBank {
    enum class Result {
        OK,
        /** The amount isn't a whole, positive number. */
        INVALID_AMOUNT,
        /** The player doesn't have that many plain emeralds. */
        NOT_ENOUGH_EMERALDS,
        /** The deposit would go over the guild tier's maximum bank balance. */
        OVER_MAX,
        /** The bank doesn't have that many emeralds. */
        NOT_ENOUGH_IN_BANK,
        /** The emeralds wouldn't fit in the player's inventory. */
        INVENTORY_FULL,
        /** [allow] said no, for example a cancelled event. */
        CANCELLED
    }

    @JvmStatic
    fun deposit(guild: Guild, inventory: Inventory, amount: Int, maxBalance: Double,
                allow: () -> Boolean = { true }, save: (Guild) -> Unit = {}): Result {
        val check = {
            when {
                amount <= 0 -> Result.INVALID_AMOUNT
                ItemCurrency.count(inventory) < amount -> Result.NOT_ENOUGH_EMERALDS
                guild.balance + amount > maxBalance -> Result.OVER_MAX
                else -> Result.OK
            }
        }

        check().let { if (it != Result.OK) return it }
        if (!allow()) return Result.CANCELLED
        check().let { if (it != Result.OK) return it }

        if (!ItemCurrency.take(inventory, amount)) return Result.NOT_ENOUGH_EMERALDS
        guild.balance = guild.balance + amount
        save(guild)
        return Result.OK
    }

    @JvmStatic
    fun withdraw(guild: Guild, inventory: Inventory, amount: Int,
                 allow: () -> Boolean = { true }, save: (Guild) -> Unit = {}): Result {
        val check = {
            when {
                amount <= 0 -> Result.INVALID_AMOUNT
                guild.balance < amount -> Result.NOT_ENOUGH_IN_BANK
                ItemCurrency.space(inventory) < amount -> Result.INVENTORY_FULL
                else -> Result.OK
            }
        }

        check().let { if (it != Result.OK) return it }
        if (!allow()) return Result.CANCELLED
        check().let { if (it != Result.OK) return it }

        if (!ItemCurrency.give(inventory, amount)) return Result.INVENTORY_FULL
        guild.balance = guild.balance - amount
        save(guild)
        return Result.OK
    }

    /** The most a withdrawal of "all" can take: the whole emeralds in the bank that fit in the inventory. */
    @JvmStatic
    fun maxWithdrawal(guild: Guild, inventory: Inventory): Int {
        val inBank = if (guild.balance.isNaN() || guild.balance <= 0) 0 else minOf(guild.balance, Int.MAX_VALUE.toDouble()).toInt()
        return minOf(inBank, ItemCurrency.space(inventory))
    }
}
