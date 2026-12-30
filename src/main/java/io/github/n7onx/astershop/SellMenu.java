package io.github.n7onx.astershop;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** The /sellgui chest. Whatever is in it is sold when it closes, and the rest is given back. */
final class SellMenu implements InventoryHolder {
    private final Inventory inventory;

    SellMenu(Component title) {
        inventory = Bukkit.createInventory(this, 54, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
