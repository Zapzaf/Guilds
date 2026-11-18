package me.glaremasters.guilds.utils;

import me.glaremasters.guilds.guild.Guild;
import me.glaremasters.guilds.utils.EmeraldBank.Result;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static me.glaremasters.guilds.utils.ItemCurrencyTest.allEmeralds;
import static me.glaremasters.guilds.utils.ItemCurrencyTest.emeralds;
import static me.glaremasters.guilds.utils.ItemCurrencyTest.inventory;
import static me.glaremasters.guilds.utils.ItemCurrencyTest.specialEmeralds;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Deposits and withdrawals of emeralds. Every test checks both sides: the emeralds in the inventory plus
 * the emeralds in the bank must stay the same, whatever happens, so nothing is duplicated or lost.
 */
class EmeraldBankTest {

    @org.junit.jupiter.api.BeforeAll
    static void server() {
        me.glaremasters.guilds.utils.TestServer.ensure();
    }

    private static final double MAX = 10_000;

    private static Guild guild(double balance) {
        Guild guild = Guild.builder().id(UUID.randomUUID()).name("Test").balance(balance).build();
        guild.setBalance(balance);
        return guild;
    }

    private static double total(Guild guild, PlayerInventory inventory) {
        return guild.getBalance() + allEmeralds(inventory);
    }

    @Test
    @DisplayName("a deposit moves emeralds from the inventory into the bank, and saves the guild")
    void deposit() {
        Guild guild = guild(0);
        PlayerInventory inv = inventory(emeralds(64), emeralds(36));
        List<Guild> saved = new ArrayList<>();

        assertEquals(Result.OK, EmeraldBank.deposit(guild, inv, 80, MAX, () -> true, g -> { saved.add(g); return kotlin.Unit.INSTANCE; }));

        assertEquals(80, guild.getBalance());
        assertEquals(20, ItemCurrency.count(inv));
        assertEquals(List.of(guild), saved, "saved once, right away");
    }

    @Test
    @DisplayName("a withdrawal moves emeralds from the bank into the inventory, and saves the guild")
    void withdraw() {
        Guild guild = guild(500);
        PlayerInventory inv = inventory();
        List<Guild> saved = new ArrayList<>();

        assertEquals(Result.OK, EmeraldBank.withdraw(guild, inv, 150, () -> true, g -> { saved.add(g); return kotlin.Unit.INSTANCE; }));

        assertEquals(350, guild.getBalance());
        assertEquals(150, ItemCurrency.count(inv));
        assertEquals(1, saved.size());
    }

    @Test
    @DisplayName("you can't withdraw more emeralds than the bank has")
    void withdrawMoreThanBank() {
        Guild guild = guild(100);
        PlayerInventory inv = inventory();

        assertEquals(Result.NOT_ENOUGH_IN_BANK, EmeraldBank.withdraw(guild, inv, 101, () -> true, g -> kotlin.Unit.INSTANCE));

        assertEquals(100, guild.getBalance());
        assertEquals(0, allEmeralds(inv));
    }

    @Test
    @DisplayName("you can't deposit emeralds you don't have, and nothing moves")
    void depositMoreThanCarried() {
        Guild guild = guild(0);
        PlayerInventory inv = inventory(emeralds(30));

        assertEquals(Result.NOT_ENOUGH_EMERALDS, EmeraldBank.deposit(guild, inv, 31, MAX, () -> true, g -> kotlin.Unit.INSTANCE));

        assertEquals(0, guild.getBalance());
        assertEquals(30, allEmeralds(inv));
    }

    @Test
    @DisplayName("renamed emeralds and other plugins' emerald items can't be deposited")
    void specialEmeraldsAreNotMoney() {
        Guild guild = guild(0);
        PlayerInventory inv = inventory(specialEmeralds(64));

        assertEquals(Result.NOT_ENOUGH_EMERALDS, EmeraldBank.deposit(guild, inv, 1, MAX, () -> true, g -> kotlin.Unit.INSTANCE));
        assertEquals(0, guild.getBalance());
    }

    @Test
    @DisplayName("a withdrawal that doesn't fit in the inventory is refused, so no emerald is dropped or lost")
    void withdrawIntoFullInventory() {
        ItemStack[] full = new ItemStack[36];
        Arrays.fill(full, new ItemStack(Material.COBBLESTONE, 64));
        full[0] = emeralds(10);
        Guild guild = guild(1000);
        PlayerInventory inv = inventory(full);

        assertEquals(Result.INVENTORY_FULL, EmeraldBank.withdraw(guild, inv, 60, () -> true, g -> kotlin.Unit.INSTANCE));
        assertEquals(1000, guild.getBalance());
        assertEquals(10, allEmeralds(inv));

        assertEquals(54, EmeraldBank.maxWithdrawal(guild, inv), "'all' takes what fits");
        assertEquals(Result.OK, EmeraldBank.withdraw(guild, inv, 54, () -> true, g -> kotlin.Unit.INSTANCE));
        assertEquals(946, guild.getBalance());
        assertEquals(64, allEmeralds(inv));
    }

    @Test
    @DisplayName("a deposit over the tier's maximum bank balance is refused")
    void depositOverMax() {
        Guild guild = guild(9_990);
        PlayerInventory inv = inventory(emeralds(64));

        assertEquals(Result.OVER_MAX, EmeraldBank.deposit(guild, inv, 11, MAX, () -> true, g -> kotlin.Unit.INSTANCE));
        assertEquals(Result.OK, EmeraldBank.deposit(guild, inv, 10, MAX, () -> true, g -> kotlin.Unit.INSTANCE));
        assertEquals(10_000, guild.getBalance());
        assertEquals(54, allEmeralds(inv));
    }

    @Test
    @DisplayName("zero and negative amounts move nothing")
    void invalidAmounts() {
        Guild guild = guild(100);
        PlayerInventory inv = inventory(emeralds(64));

        for (int amount : new int[] {0, -1, -64}) {
            assertEquals(Result.INVALID_AMOUNT, EmeraldBank.deposit(guild, inv, amount, MAX, () -> true, g -> kotlin.Unit.INSTANCE));
            assertEquals(Result.INVALID_AMOUNT, EmeraldBank.withdraw(guild, inv, amount, () -> true, g -> kotlin.Unit.INSTANCE));
        }
        assertEquals(100, guild.getBalance());
        assertEquals(64, allEmeralds(inv));
    }

    @Test
    @DisplayName("a cancelled event moves nothing and saves nothing")
    void cancelled() {
        Guild guild = guild(100);
        PlayerInventory inv = inventory(emeralds(64));
        List<Guild> saved = new ArrayList<>();

        assertEquals(Result.CANCELLED, EmeraldBank.deposit(guild, inv, 10, MAX, () -> false, g -> { saved.add(g); return kotlin.Unit.INSTANCE; }));
        assertEquals(Result.CANCELLED, EmeraldBank.withdraw(guild, inv, 10, () -> false, g -> { saved.add(g); return kotlin.Unit.INSTANCE; }));

        assertEquals(100, guild.getBalance());
        assertEquals(64, allEmeralds(inv));
        assertTrue(saved.isEmpty());
    }

    @Test
    @DisplayName("an event listener that empties the inventory mid-deposit can't make emeralds out of nothing")
    void listenerChangesInventory() {
        Guild guild = guild(0);
        PlayerInventory inv = inventory(emeralds(64));

        Result result = EmeraldBank.deposit(guild, inv, 64, MAX, () -> {
            inv.setItem(0, null); // e.g. another plugin takes the emeralds
            return true;
        }, g -> kotlin.Unit.INSTANCE);

        assertEquals(Result.NOT_ENOUGH_EMERALDS, result);
        assertEquals(0, guild.getBalance());
    }

    @Test
    @DisplayName("many deposits and withdrawals in a row never create or lose an emerald")
    void manyTransactionsKeepTheTotal() {
        Guild guild = guild(0);
        PlayerInventory inv = inventory(emeralds(64), emeralds(64), emeralds(64));
        double total = total(guild, inv);

        int[] amounts = {1, 64, 37, 200, 5, 128, 63, 999, 2};
        for (int i = 0; i < 200; i++) {
            int amount = amounts[i % amounts.length];
            if (i % 2 == 0) {
                EmeraldBank.deposit(guild, inv, amount, MAX, () -> true, g -> kotlin.Unit.INSTANCE);
            } else {
                EmeraldBank.withdraw(guild, inv, amount, () -> true, g -> kotlin.Unit.INSTANCE);
            }
            assertEquals(total, total(guild, inv), "after transaction " + i);
        }
    }
}
