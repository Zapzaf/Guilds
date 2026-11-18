package me.glaremasters.guilds.utils;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Emeralds as the guild currency: what counts, and that taking and giving are exact and all-or-nothing. */
class ItemCurrencyTest {

    @org.junit.jupiter.api.BeforeAll
    static void server() {
        me.glaremasters.guilds.utils.TestServer.ensure();
    }

    /** A player inventory: 36 main slots, backed by an array like the real one. */
    static PlayerInventory inventory(ItemStack... items) {
        ItemStack[] slots = Arrays.copyOf(items, 36);
        PlayerInventory inventory = Mockito.mock(PlayerInventory.class);
        Mockito.when(inventory.getStorageContents()).thenAnswer(call -> slots.clone());
        Mockito.doAnswer(call -> {
            slots[call.<Integer>getArgument(0)] = call.getArgument(1);
            return null;
        }).when(inventory).setItem(Mockito.anyInt(), Mockito.any());
        Mockito.when(inventory.getItem(Mockito.anyInt())).thenAnswer(call -> slots[call.<Integer>getArgument(0)]);
        return inventory;
    }

    static ItemStack emeralds(int amount) {
        return new ItemStack(Material.EMERALD, amount);
    }

    /** An emerald with item meta: renamed, enchanted, or another plugin's item made from an emerald. */
    static ItemStack specialEmeralds(int amount) {
        ItemStack item = Mockito.mock(ItemStack.class);
        Mockito.when(item.getType()).thenReturn(Material.EMERALD);
        Mockito.when(item.getAmount()).thenReturn(amount);
        Mockito.when(item.hasItemMeta()).thenReturn(true);
        return item;
    }

    /** Every emerald in the inventory, plain or not, so a test can check none appeared or vanished. */
    static int allEmeralds(PlayerInventory inventory) {
        int total = 0;
        for (ItemStack item : inventory.getStorageContents()) {
            if (item != null && item.getType() == Material.EMERALD) total += item.getAmount();
        }
        return total;
    }

    @Test
    @DisplayName("counts plain emeralds in every slot")
    void countsPlainEmeralds() {
        PlayerInventory inv = inventory(emeralds(64), new ItemStack(Material.DIRT, 10), emeralds(3));
        assertEquals(67, ItemCurrency.count(inv));
    }

    @Test
    @DisplayName("renamed emeralds and items of other plugins made from emeralds are not money")
    void ignoresSpecialEmeralds() {
        ItemStack special = specialEmeralds(20);
        PlayerInventory inv = inventory(special, emeralds(5));

        assertEquals(5, ItemCurrency.count(inv));
        assertFalse(ItemCurrency.take(inv, 6), "the 20 special emeralds can't pay for it");
        assertTrue(ItemCurrency.take(inv, 5));
        assertSame(special, inv.getItem(0), "the special emeralds are never touched");
    }

    @Test
    @DisplayName("taking removes exactly that many emeralds, across stacks")
    void takeIsExact() {
        PlayerInventory inv = inventory(emeralds(10), new ItemStack(Material.STONE), emeralds(64), emeralds(64));

        assertTrue(ItemCurrency.take(inv, 100));

        assertEquals(38, ItemCurrency.count(inv));
        assertNull(inv.getItem(0), "an emptied stack is removed");
        assertEquals(Material.STONE, inv.getItem(1).getType(), "other items stay");
    }

    @Test
    @DisplayName("taking more than the player has takes nothing at all")
    void takeIsAllOrNothing() {
        PlayerInventory inv = inventory(emeralds(30), emeralds(20));

        assertFalse(ItemCurrency.take(inv, 51));

        assertEquals(50, ItemCurrency.count(inv));
        assertEquals(30, inv.getItem(0).getAmount());
        assertEquals(20, inv.getItem(1).getAmount());
    }

    @Test
    @DisplayName("free space counts empty slots and room on emerald stacks, not on other items")
    void space() {
        PlayerInventory inv = inventory(emeralds(60), new ItemStack(Material.DIRT, 1));
        // 34 empty slots of 64, plus 4 on the emerald stack
        assertEquals(34 * 64 + 4, ItemCurrency.space(inv));
    }

    @Test
    @DisplayName("giving tops up emerald stacks first, then fills empty slots")
    void giveIsExact() {
        PlayerInventory inv = inventory(new ItemStack(Material.DIRT), emeralds(60));

        assertTrue(ItemCurrency.give(inv, 70));

        assertEquals(130, ItemCurrency.count(inv));
        assertEquals(64, inv.getItem(1).getAmount());
        assertEquals(64, inv.getItem(2).getAmount());
        assertEquals(2, inv.getItem(3).getAmount());
    }

    @Test
    @DisplayName("giving more than fits gives nothing at all, so no emerald is dropped or lost")
    void giveIsAllOrNothing() {
        ItemStack[] full = new ItemStack[36];
        Arrays.fill(full, new ItemStack(Material.DIRT, 64));
        full[5] = emeralds(60);
        PlayerInventory inv = inventory(full);

        assertFalse(ItemCurrency.give(inv, 5));
        assertEquals(60, ItemCurrency.count(inv));
        assertTrue(ItemCurrency.give(inv, 4));
        assertEquals(64, ItemCurrency.count(inv));
    }

    @Test
    @DisplayName("a negative amount is a bug, not a payment")
    void negativeAmounts() {
        PlayerInventory inv = inventory(emeralds(5));
        assertThrows(IllegalArgumentException.class, () -> ItemCurrency.take(inv, -1));
        assertThrows(IllegalArgumentException.class, () -> ItemCurrency.give(inv, -1));
        assertEquals(5, allEmeralds(inv));
    }

    @Test
    @DisplayName("costs from the config are whole emeralds, rounded up")
    void costsInEmeralds() {
        assertEquals(100, ItemCurrency.emeralds(100.0));
        assertEquals(11, ItemCurrency.emeralds(10.01));
        assertEquals(0, ItemCurrency.emeralds(0.0));
        assertEquals(0, ItemCurrency.emeralds(-5.0));
        assertEquals(0, ItemCurrency.emeralds(Double.NaN));
    }
}
