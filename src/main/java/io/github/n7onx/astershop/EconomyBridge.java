package io.github.n7onx.astershop;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Talks to the economy through Vault. Looked up every time, because economy plugins can start after this one. */
final class EconomyBridge {
    private Economy economy() {
        RegisteredServiceProvider<Economy> provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        return provider == null ? null : provider.getProvider();
    }

    boolean available() {
        return economy() != null;
    }

    double balance(Player player) {
        Economy economy = economy();
        return economy == null ? 0 : economy.getBalance(player);
    }

    boolean withdraw(Player player, double amount) {
        Economy economy = economy();
        return economy != null && economy.has(player, amount) && economy.withdrawPlayer(player, amount).transactionSuccess();
    }

    boolean deposit(Player player, double amount) {
        Economy economy = economy();
        return economy != null && economy.depositPlayer(player, amount).transactionSuccess();
    }
}
