package fun.zyremc.shop;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.UUID;

final class EconomyBridge {
    private final ZyreShopPlugin plugin;
    private Object provider;
    private Class<?> economyClass;

    EconomyBridge(ZyreShopPlugin plugin) { this.plugin = plugin; }

    @SuppressWarnings({"rawtypes", "unchecked"})
    boolean hook() {
        provider = null;
        try {
            if (Bukkit.getPluginManager().getPlugin("Vault") == null) return false;
            economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider registration = Bukkit.getServicesManager().getRegistration((Class) economyClass);
            if (registration == null) return false;
            provider = registration.getProvider();
            return provider != null;
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not hook Vault economy: " + ex.getMessage());
            return false;
        }
    }

    boolean available() { return provider != null; }
    double balance(Player player) { return balance((OfflinePlayer) player); }
    double balance(OfflinePlayer player) {
        Object result = invoke("getBalance", player, 0.0D);
        return result instanceof Number ? ((Number) result).doubleValue() : 0.0D;
    }
    boolean withdraw(Player player, double amount) { return withdraw((OfflinePlayer) player, amount); }
    boolean withdraw(OfflinePlayer player, double amount) { return responseSuccess(invoke("withdrawPlayer", player, amount)); }
    boolean deposit(Player player, double amount) { return deposit((OfflinePlayer) player, amount); }
    boolean deposit(OfflinePlayer player, double amount) { return responseSuccess(invoke("depositPlayer", player, amount)); }
    boolean deposit(UUID uuid, String lastName, double amount) {
        OfflinePlayer target = Bukkit.getOfflinePlayer(uuid);
        if (deposit(target, amount)) return true;
        return lastName != null && responseSuccess(invokeName("depositPlayer", lastName, amount));
    }

    private Object invoke(String name, OfflinePlayer player, Object... extra) {
        if (provider == null) return null;
        for (Method method : economyClass.getMethods()) {
            if (!method.getName().equals(name)) continue;
            Class<?>[] types = method.getParameterTypes();
            try {
                if (types.length == extra.length + 1 && OfflinePlayer.class.isAssignableFrom(types[0])) {
                    Object[] args = new Object[extra.length + 1];
                    args[0] = player;
                    System.arraycopy(extra, 0, args, 1, extra.length);
                    return method.invoke(provider, args);
                }
                if (types.length == extra.length + 1 && types[0] == String.class && player.getName() != null) {
                    return invokeName(name, player.getName(), extra);
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private Object invokeName(String name, String playerName, Object... extra) {
        if (provider == null) return null;
        for (Method method : economyClass.getMethods()) {
            if (!method.getName().equals(name)) continue;
            Class<?>[] types = method.getParameterTypes();
            if (types.length != extra.length + 1 || types[0] != String.class) continue;
            try {
                Object[] args = new Object[extra.length + 1];
                args[0] = playerName;
                System.arraycopy(extra, 0, args, 1, extra.length);
                return method.invoke(provider, args);
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private boolean responseSuccess(Object response) {
        if (response == null) return false;
        try {
            Object value = response.getClass().getMethod("transactionSuccess").invoke(response);
            return value instanceof Boolean && (Boolean) value;
        } catch (Throwable ignored) { return false; }
    }
}
