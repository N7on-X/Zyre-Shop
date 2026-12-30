package io.github.n7onx.astershop;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Permissions are declared in plugin.yml, so the server checks them before this runs. */
final class ShopCommand implements TabExecutor {
    private final AsterShop plugin;
    private final ShopManager manager;

    ShopCommand(AsterShop plugin, ShopManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("astershop")) {
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                plugin.reloadPlugin();
                manager.message(sender, "reloaded");
            } else manager.message(sender, "admin-help");
            return true;
        }
        if (!(sender instanceof Player player)) {
            manager.message(sender, "players-only");
            return true;
        }
        if (!manager.economyAvailable()) {
            manager.message(player, "economy-missing");
            return true;
        }
        switch (command.getName()) {
            case "sellall" -> manager.sellAll(player, args.length > 0 ? args[0] : null);
            case "sellhand" -> manager.sellHand(player);
            case "sellgui" -> manager.openSellMenu(player);
            case "worth" -> manager.worth(player);
            default -> {
                if (args.length == 0) manager.openCategories(player);
                else if (args[0].equalsIgnoreCase("search") && args.length > 1) {
                    manager.openSearch(player, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                } else if (!manager.openCategory(player, args[0], 0)) manager.message(player, "category-missing");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1 && command.getName().equals("astershop")) options.add("reload");
        if (args.length == 1 && command.getName().equals("shop")) {
            options.addAll(manager.getCategoryIds());
            options.add("search");
        }
        return options.stream().filter(o -> o.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))).toList();
    }
}
