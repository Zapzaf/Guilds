package me.glaremasters.guilds.utils

import org.bukkit.Material
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory

/**
 * The guild currency: vanilla emeralds, carried in a player's inventory.
 *
 * Only *plain* emeralds count. An emerald with any item meta (renamed, enchanted, or an item of another
 * plugin built on the emerald material, such as a Slimefun item) is never taken or counted, so players
 * can't pay with something worth more, or less, than an emerald.
 *
 * Every method runs on the main thread and checks before it changes anything: [take] removes nothing
 * unless the player has the full amount, and [give] is only called after [space] said it fits. Together
 * with the bank commands that is what prevents duplication and item loss.
 */
object ItemCurrency {
    /** The item used as currency. */
    @JvmField
    val MATERIAL: Material = Material.EMERALD

    /** Whether this stack is currency. */
    @JvmStatic
    fun isCurrency(item: ItemStack?): Boolean =
        item != null && item.type == MATERIAL && item.amount > 0 && !item.hasItemMeta()

    /** The slots currency is taken from and given to: the 36 main inventory slots of a player, all slots otherwise. */
    private fun slots(inventory: Inventory): Array<ItemStack?> =
        if (inventory is PlayerInventory) inventory.storageContents else inventory.contents

    /** How many emeralds the inventory holds. */
    @JvmStatic
    fun count(inventory: Inventory): Int {
        var total = 0L
        for (item in slots(inventory)) {
            if (isCurrency(item)) total += item!!.amount
        }
        return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** How many more emeralds fit in the inventory. */
    @JvmStatic
    fun space(inventory: Inventory): Int {
        val max = MATERIAL.maxStackSize
        var total = 0L
        for (item in slots(inventory)) {
            total += when {
                item == null || item.type.isAir || item.amount <= 0 -> max
                isCurrency(item) -> (max - item.amount).coerceAtLeast(0)
                else -> 0
            }
        }
        return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /**
     * Takes [amount] emeralds from the inventory.
     *
     * @return `true` if they were taken; `false` (and nothing is taken) if the inventory has fewer
     */
    @JvmStatic
    fun take(inventory: Inventory, amount: Int): Boolean {
        require(amount >= 0) { "amount must not be negative: $amount" }
        if (count(inventory) < amount) return false

        val contents = slots(inventory)
        var left = amount
        for (slot in contents.indices) {
            if (left == 0) break
            val item = contents[slot]
            if (!isCurrency(item)) continue

            val taken = minOf(item!!.amount, left)
            left -= taken
            inventory.setItem(slot, if (taken == item.amount) null else item.clone().apply { this.amount = item.amount - taken })
        }
        check(left == 0) { "$left emeralds could not be taken although they were counted" }
        return true
    }

    /**
     * Gives [amount] emeralds, filling existing emerald stacks first.
     *
     * @return `true` if they were given; `false` (and nothing is given) if they don't all fit
     */
    @JvmStatic
    fun give(inventory: Inventory, amount: Int): Boolean {
        require(amount >= 0) { "amount must not be negative: $amount" }
        if (space(inventory) < amount) return false

        val max = MATERIAL.maxStackSize
        val contents = slots(inventory)
        var left = amount

        // Top up the stacks that are already there, then use empty slots
        for (pass in 0..1) {
            for (slot in contents.indices) {
                if (left == 0) break
                val item = contents[slot]
                val empty = item == null || item.type.isAir || item.amount <= 0
                if (pass == 0 && !isCurrency(item)) continue
                if (pass == 1 && !empty) continue

                val current = if (empty) 0 else item!!.amount
                val added = minOf(max - current, left)
                if (added <= 0) continue
                left -= added
                val stack = ItemStack(MATERIAL, current + added)
                inventory.setItem(slot, stack)
                contents[slot] = stack
            }
        }
        check(left == 0) { "$left emeralds did not fit although there was space" }
        return true
    }

    /** The whole number of emeralds a cost needs: costs from the config are rounded up, never down. */
    @JvmStatic
    fun emeralds(cost: Double): Int = when {
        cost.isNaN() || cost <= 0 -> 0
        cost >= Int.MAX_VALUE -> Int.MAX_VALUE
        else -> kotlin.math.ceil(cost - 1e-9).toInt()
    }
}
