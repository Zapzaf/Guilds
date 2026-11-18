package me.glaremasters.guilds.commands.bank

import co.aikar.commands.BaseCommand
import co.aikar.commands.annotation.CommandAlias
import co.aikar.commands.annotation.CommandPermission
import co.aikar.commands.annotation.Conditions
import co.aikar.commands.annotation.Dependency
import co.aikar.commands.annotation.Description
import co.aikar.commands.annotation.Subcommand
import co.aikar.commands.annotation.Syntax
import me.glaremasters.guilds.Guilds
import me.glaremasters.guilds.api.events.GuildDepositMoneyEvent
import me.glaremasters.guilds.api.events.GuildWithdrawMoneyEvent
import me.glaremasters.guilds.exceptions.ExpectationNotMet
import me.glaremasters.guilds.guild.Guild
import me.glaremasters.guilds.guild.GuildHandler
import me.glaremasters.guilds.messages.Messages
import me.glaremasters.guilds.utils.Constants
import me.glaremasters.guilds.utils.EconomyUtils
import me.glaremasters.guilds.utils.EmeraldBank
import me.glaremasters.guilds.utils.EmeraldBank.Result
import me.glaremasters.guilds.utils.ItemCurrency
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/**
 * The guild bank, in emeralds: depositing takes plain emeralds out of the player's inventory and
 * withdrawing puts them back in. [EmeraldBank] does the checks and the move; the guild is saved straight
 * after every transaction, so it survives a crash or restart.
 */
@CommandAlias("%guilds")
internal class CommandBank : BaseCommand() {
    @Dependency
    lateinit var guilds: Guilds

    @Dependency
    lateinit var guildHandler: GuildHandler

    @Subcommand("bank balance")
    @Description("{@@descriptions.bank-balance}")
    @Syntax("")
    @CommandPermission(Constants.BANK_PERM + "balance")
    fun balance(player: Player, guild: Guild) {
        currentCommandIssuer.sendInfo(Messages.BANK__BALANCE, "{amount}", EconomyUtils.format(guild.balance))
    }

    @Subcommand("bank deposit")
    @Description("{@@descriptions.bank-deposit}")
    @CommandPermission(Constants.BANK_PERM + "deposit")
    @Syntax("<amount|all>")
    fun deposit(player: Player, @Conditions("perm:perm=DEPOSIT_MONEY") guild: Guild, amount: String) {
        val inventory = player.inventory
        val emeralds = parseAmount(amount, { ItemCurrency.count(inventory) }) { Result.NOT_ENOUGH_EMERALDS }

        val result = EmeraldBank.deposit(guild, inventory, emeralds, guild.tier.maxBankBalance,
                allow = {
                    val event = GuildDepositMoneyEvent(player, guild, emeralds.toDouble())
                    Bukkit.getPluginManager().callEvent(event)
                    !event.isCancelled
                },
                save = guildHandler::saveGuildNow)

        refuse(result, emeralds)
        guild.sendMessage(currentCommandManager, Messages.BANK__DEPOSIT_SUCCESS, "{player}", player.name,
                "{amount}", EconomyUtils.format(emeralds), "{total}", EconomyUtils.format(guild.balance))
    }

    @Subcommand("bank withdraw")
    @Description("{@@descriptions.bank-withdraw}")
    @CommandPermission(Constants.BANK_PERM + "withdraw")
    @Syntax("<amount|all>")
    fun withdraw(player: Player, @Conditions("perm:perm=WITHDRAW_MONEY") guild: Guild, amount: String) {
        val inventory = player.inventory
        val emeralds = parseAmount(amount, { EmeraldBank.maxWithdrawal(guild, inventory) }) {
            if (guild.balance < 1) Result.NOT_ENOUGH_IN_BANK else Result.INVENTORY_FULL
        }

        val result = EmeraldBank.withdraw(guild, inventory, emeralds,
                allow = {
                    val event = GuildWithdrawMoneyEvent(player, guild, emeralds.toDouble())
                    Bukkit.getPluginManager().callEvent(event)
                    !event.isCancelled
                },
                save = guildHandler::saveGuildNow)

        refuse(result, emeralds)
        guild.sendMessage(currentCommandManager, Messages.BANK__WITHDRAWAL_SUCCESS, "{player}", player.name,
                "{amount}", EconomyUtils.format(emeralds), "{total}", EconomyUtils.format(guild.balance))
    }

    /** Ends the command with the right message unless the transaction went through. */
    private fun refuse(result: Result, emeralds: Int) {
        when (result) {
            Result.OK -> return
            Result.CANCELLED -> throw ExpectationNotMet(Messages.BANK__CANCELLED)
            Result.INVALID_AMOUNT -> throw ExpectationNotMet(Messages.BANK__INVALID_AMOUNT)
            Result.NOT_ENOUGH_EMERALDS -> throw ExpectationNotMet(Messages.ERROR__NOT_ENOUGH_MONEY)
            Result.OVER_MAX -> throw ExpectationNotMet(Messages.BANK__OVER_MAX)
            Result.NOT_ENOUGH_IN_BANK -> throw ExpectationNotMet(Messages.BANK__NOT_ENOUGH_BANK)
            Result.INVENTORY_FULL -> throw ExpectationNotMet(Messages.BANK__INVENTORY_FULL, "{amount}", EconomyUtils.format(emeralds))
        }
    }

    /** A whole, positive number of emeralds, or [all] for "all" ([none] says why "all" came to nothing). */
    private inline fun parseAmount(input: String, all: () -> Int, none: () -> Result): Int {
        if (input.equals("all", ignoreCase = true)) {
            val amount = all()
            if (amount <= 0) refuse(none(), 0)
            return amount
        }
        val amount = input.trim().toIntOrNull()
        if (amount == null || amount <= 0) {
            throw ExpectationNotMet(Messages.BANK__INVALID_AMOUNT)
        }
        return amount
    }
}
